package com.pycraft.client.script;

import com.pycraft.PyCraft;
import java.io.IOException;
import java.nio.file.ClosedWatchServiceException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

public final class ScriptDirectoryWatcher {
    private static final long DEBOUNCE_MILLIS = 300;

    private final Map<WatchKey, Path> watchedDirectories = new ConcurrentHashMap<>();
    private final Map<Path, ScheduledFuture<?>> pending = new ConcurrentHashMap<>();
    private volatile WatchService watchService;
    private volatile Thread watchThread;
    private volatile ScheduledExecutorService debounceExecutor;
    private volatile Path scriptRoot;
    private volatile boolean running;

    public void start(Path directory) {
        if (running) {
            return;
        }
        scriptRoot = directory.toAbsolutePath().normalize();
        try {
            WatchService service = FileSystems.getDefault().newWatchService();
            watchService = service;
            debounceExecutor = Executors.newSingleThreadScheduledExecutor(runnable -> {
                Thread thread = new Thread(runnable, "pycraft-script-debounce");
                thread.setDaemon(true);
                return thread;
            });
            running = true;
            registerTree(scriptRoot);
            watchThread = new Thread(() -> watchLoop(service), "pycraft-script-watcher");
            watchThread.setDaemon(true);
            watchThread.start();
            PyCraft.LOGGER.info("Watching {} for script changes", scriptRoot);
        } catch (IOException exception) {
            running = false;
            closeWatchService();
            PyCraft.LOGGER.error("Failed to start script directory watcher for {}", scriptRoot, exception);
        }
    }

    public void stop() {
        if (!running && watchService == null) {
            return;
        }
        running = false;
        closeWatchService();
        Thread currentThread = watchThread;
        if (currentThread != null) {
            currentThread.interrupt();
        }
        ScheduledExecutorService executor = debounceExecutor;
        debounceExecutor = null;
        if (executor != null) {
            executor.shutdownNow();
        }
        pending.values().forEach(future -> future.cancel(false));
        pending.clear();
        watchedDirectories.clear();
        watchThread = null;
    }

    private void watchLoop(WatchService service) {
        while (running) {
            final WatchKey key;
            try {
                key = service.take();
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                return;
            } catch (ClosedWatchServiceException exception) {
                return;
            }

            Path watchedDirectory = watchedDirectories.get(key);
            if (watchedDirectory == null) {
                key.reset();
                continue;
            }

            for (WatchEvent<?> event : key.pollEvents()) {
                if (event.kind() == StandardWatchEventKinds.OVERFLOW) {
                    scheduleDirectoryRefresh(scriptRoot);
                    continue;
                }

                Path child = watchedDirectory.resolve((Path) event.context()).normalize();
                if (isIgnoredInfrastructure(child)) {
                    continue;
                }

                if (event.kind() == StandardWatchEventKinds.ENTRY_CREATE
                        && Files.isDirectory(child)) {
                    registerTree(child);
                    scheduleDirectoryRefresh(child);
                } else if (isPythonScript(child)
                        && (event.kind() == StandardWatchEventKinds.ENTRY_CREATE
                                || event.kind() == StandardWatchEventKinds.ENTRY_MODIFY
                                || event.kind() == StandardWatchEventKinds.ENTRY_DELETE)) {
                    scheduleScriptEvent(child);
                } else if (event.kind() == StandardWatchEventKinds.ENTRY_DELETE
                        && !isPythonScript(child)) {
                    scheduleDirectoryRefresh(child);
                }
            }

            if (!key.reset()) {
                watchedDirectories.remove(key);
                scheduleDirectoryRefresh(scriptRoot);
            }
        }
    }

    private void registerTree(Path directory) {
        if (!Files.isDirectory(directory) || isIgnoredInfrastructure(directory)) {
            return;
        }
        try (var paths = Files.walk(directory)) {
            paths.filter(Files::isDirectory)
                    .filter(path -> !isIgnoredInfrastructure(path))
                    .forEach(this::registerDirectory);
        } catch (IOException exception) {
            PyCraft.LOGGER.debug("Failed to scan watch directories under {}: {}", directory, exception.getMessage());
        }
    }

    private void registerDirectory(Path directory) {
        WatchService service = watchService;
        if (!running || service == null) {
            return;
        }
        try {
            WatchKey key = directory.register(
                    service,
                    StandardWatchEventKinds.ENTRY_CREATE,
                    StandardWatchEventKinds.ENTRY_MODIFY,
                    StandardWatchEventKinds.ENTRY_DELETE);
            watchedDirectories.put(key, directory);
        } catch (IOException | ClosedWatchServiceException exception) {
            PyCraft.LOGGER.debug("Unable to watch script directory {}: {}", directory, exception.getMessage());
        }
    }

    private void scheduleScriptEvent(Path path) {
        schedule(path, () -> {
            if (Files.isRegularFile(path)) {
                ScriptManager.INSTANCE.onScriptModifiedOrCreated(path);
            } else {
                ScriptManager.INSTANCE.onScriptDeleted(path);
            }
        });
    }

    private void scheduleDirectoryRefresh(Path path) {
        schedule(path, ScriptManager.INSTANCE::onDirectoryStructureChanged);
    }

    private void schedule(Path path, Runnable task) {
        ScheduledExecutorService executor = debounceExecutor;
        if (!running || executor == null || executor.isShutdown()) {
            return;
        }
        ScheduledFuture<?> previous = pending.remove(path);
        if (previous != null) {
            previous.cancel(false);
        }
        ScheduledFuture<?> future = executor.schedule(() -> {
            pending.remove(path);
            if (!running) {
                return;
            }
            try {
                task.run();
            } catch (RuntimeException exception) {
                PyCraft.LOGGER.error("Failed to handle script change {}", path, exception);
            }
        }, DEBOUNCE_MILLIS, TimeUnit.MILLISECONDS);
        pending.put(path, future);
    }

    private boolean isPythonScript(Path path) {
        return path.getFileName().toString().endsWith(".py");
    }

    private boolean isIgnoredInfrastructure(Path path) {
        Path root = scriptRoot;
        if (root == null) {
            return false;
        }
        Path relative;
        try {
            relative = root.relativize(path.toAbsolutePath().normalize());
        } catch (IllegalArgumentException exception) {
            return true;
        }
        if (relative.getNameCount() == 0) {
            return false;
        }
        String normalized = relative.toString().replace('\\', '/');
        if (normalized.equals("pycraft_runner.py") || normalized.startsWith("mineclient/")) {
            return true;
        }
        for (Path segment : relative) {
            String name = segment.toString();
            if (name.equals("mineclient") || name.equals("__pycache__") || name.startsWith(".")) {
                return true;
            }
        }
        return false;
    }

    private void closeWatchService() {
        WatchService service = watchService;
        watchService = null;
        if (service != null) {
            try {
                service.close();
            } catch (IOException exception) {
                PyCraft.LOGGER.debug("Error closing script watcher: {}", exception.getMessage());
            }
        }
    }
}
