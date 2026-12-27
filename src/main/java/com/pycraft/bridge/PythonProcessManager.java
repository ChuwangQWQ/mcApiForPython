package com.pycraft.bridge;

import com.pycraft.PyCraft;
import com.google.gson.Gson;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class PythonProcessManager {
    private static final Pattern PYTHON_VERSION = Pattern.compile("Python\\s+(\\d+)\\.(\\d+)(?:\\.(\\d+))?");
    private static final long FORCE_KILL_GRACE_NANOS = TimeUnit.MILLISECONDS.toNanos(300);
    private static final int MAX_ENV_PARAMS_LENGTH = 30_000;

    private final BridgeCore bridge;
    private final BridgeSettings settings;
    private final Gson gson = new Gson();
    private final Map<String, ManagedProcess> processes = new ConcurrentHashMap<>();
    private final Object resolverLock = new Object();

    private volatile ResolvedPython cachedPython;

    PythonProcessManager(BridgeCore bridge, BridgeSettings settings) {
        this.bridge = bridge;
        this.settings = settings;
    }

    boolean startScript(String script) {
        return startScript(script, Map.of());
    }

    boolean startScript(String script, Map<String, Object> params) {
        Path scriptDir = settings.scriptDir();
        if (!Files.isDirectory(scriptDir)) {
            PyCraft.LOGGER.error(
                    "Cannot start Python script '{}': script directory does not exist: {}",
                    script,
                    scriptDir);
            return false;
        }

        Path runner = scriptDir.resolve("mineclient").resolve("runner.py");
        boolean bundledRuntime = BundledPythonRuntime.bundledExecutable(settings.gameDir()) != null;
        if (!Files.isRegularFile(runner) && !bundledRuntime) {
            PyCraft.LOGGER.error(
                    "Cannot start Python script '{}': mineclient runner not found: {}",
                    script,
                    runner);
            return false;
        }

        ResolvedPython python = resolvePython();
        if (python == null) {
            PyCraft.LOGGER.error(
                    "No usable Python interpreter was found. Set python.executable in "
                            + "config/pycraft-client.toml or PYCRAFT_PYTHON.");
            return false;
        }

        ManagedProcess previous = processes.remove(script);
        if (previous != null) {
            stopScriptImmediately(previous);
        }

        Path bundledPython = BundledPythonRuntime.bundledExecutable(settings.gameDir());
        boolean usingBundledPython = bundledPython != null
                && python.executable().toAbsolutePath().normalize()
                        .equals(bundledPython.toAbsolutePath().normalize());
        List<String> command = new ArrayList<>();
        command.add(python.executable().toString());
        command.add("-u");
        command.add("-X");
        command.add("utf8");
        if (usingBundledPython) {
            // Isolated mode prevents an old pyscript/mineclient copy from
            // shadowing the library bundled into the Python runtime.
            command.add("-I");
        }
        command.add("-m");
        command.add("mineclient.runner");
        command.add("--port");
        command.add(String.valueOf(bridge.port()));
        command.add("--script");
        command.add(script);
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(scriptDir.toFile());
        builder.redirectErrorStream(false);
        builder.environment().put("PYCRAFT_PORT", String.valueOf(bridge.port()));
        builder.environment().put("PYCRAFT_SCRIPT", script);
        builder.environment().put("PYCRAFT_CONNECT_TIMEOUT_MS", String.valueOf(settings.connectTimeoutMs()));
        builder.environment().put("PYTHONIOENCODING", "utf-8");
        builder.environment().put("PYTHONUTF8", "1");
        if (params == null || params.isEmpty()) {
            builder.environment().remove("PYCRAFT_PARAMS");
        } else {
            String paramsJson = gson.toJson(params);
            if (paramsJson.length() > MAX_ENV_PARAMS_LENGTH) {
                PyCraft.LOGGER.warn(
                        "PYCRAFT_PARAMS for script '{}' is {} characters and may exceed the Windows environment limit",
                        script,
                        paramsJson.length());
            }
            builder.environment().put("PYCRAFT_PARAMS", paramsJson);
        }

        final Process process;
        try {
            process = builder.start();
        } catch (IOException exception) {
            PyCraft.LOGGER.error(
                    "Failed to start Python script '{}' with {}: {}",
                    script,
                    python.executable(),
                    exception.getMessage(),
                    exception);
            return false;
        }

        ManagedProcess managed = new ManagedProcess(script, process);
        processes.put(script, managed);
        startOutputPump(script, "stdout", process.getInputStream(), false);
        startOutputPump(script, "stderr", process.getErrorStream(), true);
        process.onExit().thenAccept(exited -> handleExit(managed));

        PyCraft.LOGGER.info(
                "Started Python script '{}' with PID {} using {}",
                script,
                process.pid(),
                python.executable());
        return true;
    }

    boolean stopScript(String script) {
        ManagedProcess process = processes.remove(script);
        if (process == null) {
            return false;
        }
        stopScriptImmediately(process);
        return true;
    }

    void stopAll() {
        List<ManagedProcess> snapshot = new ArrayList<>();
        for (ManagedProcess managed : processes.values()) {
            if (processes.remove(managed.script(), managed)) {
                snapshot.add(managed);
            }
        }
        if (snapshot.isEmpty()) {
            return;
        }

        for (ManagedProcess managed : snapshot) {
            bridge.onScriptProcessExit(managed.script());
            destroyProcessTree(managed.process(), false);
        }
        waitForExit(snapshot, FORCE_KILL_GRACE_NANOS);

        for (ManagedProcess managed : snapshot) {
            if (managed.process().isAlive()) {
                PyCraft.LOGGER.warn(
                        "Force-killing Python script '{}' with PID {} during bridge shutdown",
                        managed.script(),
                        managed.process().pid());
                destroyProcessTree(managed.process(), true);
            }
        }
    }

    private void stopScriptImmediately(ManagedProcess managed) {
        // Remove all observable state before doing any process I/O. This keeps the
        // render thread responsive even when the script ignores disconnect/shutdown.
        bridge.onScriptProcessExit(managed.script());

        if (!managed.process().isAlive()) {
            return;
        }

        Thread.ofVirtual()
                .name("pycraft-stop-" + managed.script())
                .start(() -> terminateProcess(managed));
    }

    private void terminateProcess(ManagedProcess managed) {
        PyCraft.LOGGER.info(
                "Stopping Python script '{}' immediately (PID {})",
                managed.script(),
                managed.process().pid());
        destroyProcessTree(managed.process(), false);
        waitForExit(List.of(managed), FORCE_KILL_GRACE_NANOS);

        if (managed.process().isAlive()) {
            PyCraft.LOGGER.warn(
                    "Force-killing unresponsive Python script '{}' with PID {}",
                    managed.script(),
                    managed.process().pid());
            destroyProcessTree(managed.process(), true);
        }
    }

    private static void destroyProcessTree(Process process, boolean forcibly) {
        try {
            process.toHandle().descendants().forEach(handle -> {
                try {
                    if (handle.isAlive()) {
                        if (forcibly) {
                            handle.destroyForcibly();
                        } else {
                            handle.destroy();
                        }
                    }
                } catch (RuntimeException exception) {
                    PyCraft.LOGGER.debug(
                            "Failed to stop descendant process {}: {}",
                            handle.pid(),
                            exception.getMessage());
                }
            });
        } catch (RuntimeException exception) {
            PyCraft.LOGGER.debug(
                    "Failed to enumerate descendant processes for PID {}: {}",
                    process.pid(),
                    exception.getMessage());
        }

        try {
            if (process.isAlive()) {
                if (forcibly) {
                    process.destroyForcibly();
                } else {
                    process.destroy();
                }
            }
        } catch (RuntimeException exception) {
            PyCraft.LOGGER.warn("Failed to stop Python process PID {}: {}", process.pid(), exception.getMessage());
            if (!forcibly && process.isAlive()) {
                process.destroyForcibly();
            }
        }
    }

    private void waitForExit(List<ManagedProcess> managedProcesses, long timeoutNanos) {
        long deadline = System.nanoTime() + timeoutNanos;
        for (ManagedProcess managed : managedProcesses) {
            if (!managed.process().isAlive()) {
                continue;
            }
            long remaining = deadline - System.nanoTime();
            if (remaining <= 0) {
                return;
            }
            try {
                managed.process().waitFor(remaining, TimeUnit.NANOSECONDS);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private void handleExit(ManagedProcess managed) {
        if (!processes.remove(managed.script(), managed)) {
            return;
        }
        int exitCode = managed.process().exitValue();
        PyCraft.LOGGER.info("Python script '{}' exited with code {}", managed.script(), exitCode);
        bridge.onScriptProcessExit(managed.script());
    }

    private void startOutputPump(String script, String streamName, InputStream stream, boolean stderr) {
        Thread.ofVirtual()
                .name("pycraft-py-" + script + "-" + streamName)
                .start(() -> {
                    try (BufferedReader reader = new BufferedReader(
                            new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = reader.readLine()) != null) {
                            if (stderr) {
                                PyCraft.LOGGER.warn("[py:{}] {}", script, line);
                            } else {
                                PyCraft.LOGGER.info("[py:{}] {}", script, line);
                            }
                        }
                    } catch (IOException exception) {
                        if (processes.containsKey(script)) {
                            PyCraft.LOGGER.debug(
                                    "Python {} pump stopped for '{}': {}",
                                    streamName,
                                    script,
                                    exception.getMessage());
                        }
                    }
                });
    }

    private ResolvedPython resolvePython() {
        ResolvedPython cached = cachedPython;
        if (cached != null) {
            return cached;
        }

        synchronized (resolverLock) {
            if (cachedPython != null) {
                return cachedPython;
            }

            List<PythonCandidate> candidates = buildCandidates();
            for (PythonCandidate candidate : candidates) {
                Optional<ResolvedPython> resolved = validatePython(candidate.executable(), candidate.source());
                if (resolved.isPresent()) {
                    cachedPython = resolved.get();
                    return cachedPython;
                }
            }
            return null;
        }
    }

    private List<PythonCandidate> buildCandidates() {
        List<PythonCandidate> candidates = new ArrayList<>();
        Set<Path> seen = new LinkedHashSet<>();

        if (!settings.configuredPython().isEmpty()) {
            Path configured = Path.of(settings.configuredPython());
            if (!configured.isAbsolute()) {
                configured = settings.gameDir().resolve(configured);
            }
            addCandidate(candidates, seen, configured, "config");
        }

        String environmentPython = System.getenv("PYCRAFT_PYTHON");
        if (environmentPython != null && !environmentPython.isBlank()) {
            Path environmentPath = Path.of(environmentPython.trim());
            if (!environmentPath.isAbsolute()) {
                environmentPath = settings.gameDir().resolve(environmentPath);
            }
            addCandidate(candidates, seen, environmentPath, "PYCRAFT_PYTHON");
        }

        Path bundledPython = BundledPythonRuntime.bundledExecutable(settings.gameDir());
        if (bundledPython != null) {
            addCandidate(candidates, seen, bundledPython, "bundled runtime");
        }

        if (isWindows()) {
            addCandidate(
                    candidates,
                    seen,
                    settings.gameDir().resolve(".python/Scripts/python.exe"),
                    "game venv");
        } else {
            addCandidate(
                    candidates,
                    seen,
                    settings.gameDir().resolve(".python/bin/python"),
                    "game venv (python)");
            addCandidate(
                    candidates,
                    seen,
                    settings.gameDir().resolve(".python/bin/python3"),
                    "game venv (python3)");
        }

        String path = System.getenv("PATH");
        if (path != null && !path.isBlank()) {
            String[] executableNames = isWindows()
                    ? new String[] {"python.exe", "python"}
                    : new String[] {"python3", "python"};
            for (String directory : path.split(Pattern.quote(System.getProperty("path.separator")))) {
                if (directory.isBlank()) {
                    continue;
                }
                for (String executableName : executableNames) {
                    Path candidate = Path.of(directory).resolve(executableName);
                    addCandidate(candidates, seen, candidate, "PATH (" + executableName + ")");
                }
            }
        }
        return candidates;
    }

    private static void addCandidate(
            List<PythonCandidate> candidates,
            Set<Path> seen,
            Path candidate,
            String source) {
        Path normalized = candidate.toAbsolutePath().normalize();
        if (seen.add(normalized)) {
            candidates.add(new PythonCandidate(normalized, source));
        }
    }

    private Optional<ResolvedPython> validatePython(Path executable, String source) {
        if (!Files.isRegularFile(executable)) {
            return Optional.empty();
        }

        Process process = null;
        try {
            process = new ProcessBuilder(executable.toString(), "--version")
                    .redirectErrorStream(true)
                    .start();
            if (!process.waitFor(3, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                process.waitFor(1, TimeUnit.SECONDS);
                return Optional.empty();
            }

            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
            Matcher matcher = PYTHON_VERSION.matcher(output);
            if (!matcher.find()) {
                PyCraft.LOGGER.warn("Python candidate from {} did not report a version: {}", source, output);
                return Optional.empty();
            }

            int major = Integer.parseInt(matcher.group(1));
            int minor = Integer.parseInt(matcher.group(2));
            String version = matcher.group();
            if (major != 3 || minor != 14) {
                PyCraft.LOGGER.warn(
                        "Resolved Python from {} is {}; Python 3.14 is recommended",
                        source,
                        version);
            }
            PyCraft.LOGGER.info("Resolved Python interpreter from {}: {} ({})", source, executable, version);
            return Optional.of(new ResolvedPython(executable, version));
        } catch (IOException exception) {
            PyCraft.LOGGER.debug(
                    "Python candidate {} from {} could not be executed: {}",
                    executable,
                    source,
                    exception.getMessage());
            return Optional.empty();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        } finally {
            if (process != null && process.isAlive()) {
                process.destroyForcibly();
            }
        }
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }

    private record PythonCandidate(Path executable, String source) {
    }

    private record ResolvedPython(Path executable, String version) {
    }

    private record ManagedProcess(String script, Process process) {
    }
}
