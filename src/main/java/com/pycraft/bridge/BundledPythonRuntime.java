package com.pycraft.bridge;

import com.pycraft.PyCraft;
import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public final class BundledPythonRuntime {
    private static final String PYTHON_BUNDLE = "/bundled/python/pycraft-python-win64.zip";
    private static final String VERSION_ENTRY = "bundle-version.txt";
    private static final String VERSION_MARKER = ".pycraft-bundle-version";
    private static final String RUNTIME_PATH = "pycraft/runtime/python-win64";
    private static final String DOCS_PATH = "pycraft/docs";

    public static synchronized Path install(Path gameDirectory) {
        Path normalizedGameDirectory = gameDirectory.toAbsolutePath().normalize();
        installDocumentation(normalizedGameDirectory);
        if (!isWindows()) {
            return null;
        }

        Path runtimeDirectory = runtimeDirectory(normalizedGameDirectory);
        Path executable = runtimeDirectory.resolve("python.exe");
        Path marker = runtimeDirectory.resolve(VERSION_MARKER);
        InputStream bundle = BundledPythonRuntime.class.getResourceAsStream(PYTHON_BUNDLE);
        if (bundle == null) {
            PyCraft.LOGGER.warn("Bundled Python runtime resource is missing: {}", PYTHON_BUNDLE);
            return null;
        }

        String expectedVersion;
        try (bundle) {
            expectedVersion = readBundleVersion(bundle);
        } catch (IOException exception) {
            PyCraft.LOGGER.error("Failed to read bundled Python runtime version", exception);
            return null;
        }
        if (expectedVersion == null) {
            PyCraft.LOGGER.error("Bundled Python runtime has no {}", VERSION_ENTRY);
            return null;
        }

        if (Files.isRegularFile(executable)
                && installedVersionMatches(marker, expectedVersion)) {
            return executable;
        }

        try {
            Files.createDirectories(runtimeDirectory);
            Path lockFile = runtimeDirectory.getParent().resolve("python-win64.install.lock");
            try (FileChannel channel = FileChannel.open(
                    lockFile,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.WRITE);
                    FileLock ignored = channel.lock()) {
                if (Files.isRegularFile(executable)
                        && installedVersionMatches(marker, expectedVersion)) {
                    return executable;
                }
                try (InputStream archive = BundledPythonRuntime.class.getResourceAsStream(PYTHON_BUNDLE)) {
                    if (archive == null) {
                        throw new IOException("Missing resource " + PYTHON_BUNDLE);
                    }
                    extractZip(archive, runtimeDirectory);
                }
                Files.writeString(marker, expectedVersion + System.lineSeparator(), StandardCharsets.UTF_8);
                if (!Files.isRegularFile(executable)) {
                    throw new IOException("Bundled archive did not contain python.exe");
                }
                PyCraft.LOGGER.info(
                        "Installed bundled Python runtime {} at {}",
                        expectedVersion,
                        runtimeDirectory);
                return executable;
            }
        } catch (IOException exception) {
            PyCraft.LOGGER.error(
                    "Failed to install bundled Python runtime at {}",
                    runtimeDirectory,
                    exception);
            return null;
        }
    }

    public static Path bundledExecutable(Path gameDirectory) {
        if (!isWindows()) {
            return null;
        }
        Path executable = runtimeDirectory(gameDirectory).resolve("python.exe");
        return Files.isRegularFile(executable) ? executable : null;
    }

    public static Path runtimeDirectory(Path gameDirectory) {
        return gameDirectory.toAbsolutePath().normalize().resolve(RUNTIME_PATH);
    }

    private static void installDocumentation(Path gameDirectory) {
        Path docsDirectory = gameDirectory.resolve(DOCS_PATH);
        try {
            Files.createDirectories(docsDirectory);
            copyResource("/assets/pycraft/docs/USAGE.md", docsDirectory.resolve("USAGE.md"));
            copyResource("/assets/pycraft/docs/USAGE_EN.md", docsDirectory.resolve("USAGE_EN.md"));
            copyResource("/assets/pycraft/docs/helper.md", docsDirectory.resolve("helper.md"));
            copyResource("/assets/pycraft/docs/helper_EN.md", docsDirectory.resolve("helper_EN.md"));
        } catch (IOException exception) {
            PyCraft.LOGGER.warn("Failed to install bundled documentation at {}", docsDirectory, exception);
        }
    }

    private static void copyResource(String resource, Path destination) throws IOException {
        try (InputStream input = BundledPythonRuntime.class.getResourceAsStream(resource)) {
            if (input == null) {
                throw new IOException("Missing resource " + resource);
            }
            Files.copy(input, destination, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static boolean installedVersionMatches(Path marker, String expectedVersion) {
        if (!Files.isRegularFile(marker)) {
            return false;
        }
        try {
            return expectedVersion.equals(Files.readString(marker, StandardCharsets.UTF_8).trim());
        } catch (IOException exception) {
            return false;
        }
    }

    private static String readBundleVersion(InputStream archiveStream) throws IOException {
        try (ZipInputStream zip = new ZipInputStream(archiveStream, StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.getName().equals(VERSION_ENTRY)) {
                    String version = new String(zip.readAllBytes(), StandardCharsets.UTF_8)
                            .lines()
                            .findFirst()
                            .orElse("")
                            .trim();
                    return version.isEmpty() ? null : version;
                }
            }
        }
        return null;
    }

    private static void extractZip(InputStream archiveStream, Path destination) throws IOException {
        Path normalizedDestination = destination.toAbsolutePath().normalize();
        try (ZipInputStream zip = new ZipInputStream(archiveStream, StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                Path target = normalizedDestination.resolve(entry.getName()).normalize();
                if (!target.startsWith(normalizedDestination)) {
                    throw new IOException("Bundled runtime entry escapes target directory: " + entry.getName());
                }
                if (entry.isDirectory()) {
                    Files.createDirectories(target);
                } else {
                    Path parent = target.getParent();
                    if (parent != null) {
                        Files.createDirectories(parent);
                    }
                    Files.copy(zip, target, StandardCopyOption.REPLACE_EXISTING);
                }
                zip.closeEntry();
            }
        }
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }

    private BundledPythonRuntime() {
    }
}
