package com.pycraft.bridge;

import com.pycraft.PyCraft;
import com.pycraft.client.chat.ChatSender;
import com.pycraft.client.data.StateReader;
import com.pycraft.client.input.InputInjector;
import com.pycraft.client.input.KeyNames;
import com.pycraft.client.input.RotationController;
import com.pycraft.client.input.VirtualInput;
import com.pycraft.client.render.RenderController;
import com.pycraft.client.script.ScriptEntry;
import com.pycraft.client.script.ScriptManager;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.Minecraft;
import net.neoforged.fml.loading.FMLPaths;

public final class BridgeCore {
    public static final BridgeCore INSTANCE = new BridgeCore();
    public static final int LISTEN_PORT = 21217;

    private static final int HELLO_TIMEOUT_MS = 5_000;
    private static final int MAX_SCRIPT_NAME_LENGTH = 128;

    private final Map<String, ClientConnection> connections = new ConcurrentHashMap<>();
    private final Gson gson = new Gson();
    private final AtomicBoolean running = new AtomicBoolean();
    private final AtomicBoolean shutdownHookRegistered = new AtomicBoolean();

    private volatile ServerSocket server;
    private volatile ExecutorService ioExecutor;
    private volatile BridgeSettings settings;
    private volatile PythonProcessManager processManager;

    private BridgeCore() {
    }

    public void start() {
        if (!running.compareAndSet(false, true)) {
            return;
        }

        try {
            settings = BridgeConfig.loadSettings(FMLPaths.GAMEDIR.get());

            ServerSocket newServer = bindServer(settings.preferredPort());
            server = newServer;

            ioExecutor = Executors.newThreadPerTaskExecutor(
                    Thread.ofVirtual().name("pycraft-bridge-", 0).factory());
            processManager = new PythonProcessManager(this, settings);
            registerShutdownHook();

            PyCraft.LOGGER.info("Bridge listening on 127.0.0.1:{}", newServer.getLocalPort());
            ioExecutor.execute(() -> acceptLoop(newServer, settings));

            String autoStartScript = settings.autoStartScript();
            if (!autoStartScript.isEmpty()) {
                startScript(autoStartScript);
            }
        } catch (IOException | RuntimeException exception) {
            running.set(false);
            closeServer();
            shutdownExecutor();
            PyCraft.LOGGER.error("Bridge failed to start", exception);
        }
    }

    public void stop() {
        if (!running.compareAndSet(true, false)) {
            return;
        }

        PyCraft.LOGGER.info("Stopping bridge");
        closeServer();

        PythonProcessManager currentProcessManager = processManager;
        processManager = null;
        if (currentProcessManager != null) {
            currentProcessManager.stopAll();
        }

        for (ClientConnection connection : new ArrayList<>(connections.values())) {
            connection.close();
        }
        connections.clear();
        shutdownExecutor();
        PyCraft.LOGGER.info("Bridge stopped");
    }

    public boolean isRunning() {
        return running.get() && server != null && !server.isClosed();
    }

    public boolean hasConnections() {
        return !connections.isEmpty();
    }

    public int port() {
        ServerSocket currentServer = server;
        return currentServer == null ? -1 : currentServer.getLocalPort();
    }

    public Path scriptDirectory() {
        BridgeSettings currentSettings = settings;
        return currentSettings == null ? null : currentSettings.scriptDir();
    }

    public boolean startScript(String script) {
        return startScript(script, Map.of());
    }

    public boolean startScript(String script, Map<String, Object> params) {
        if (script == null || !isValidScriptName(script)) {
            PyCraft.LOGGER.warn("Invalid script name for bridge process: '{}'", script);
            return false;
        }

        PythonProcessManager currentProcessManager = processManager;
        if (!running.get() || currentProcessManager == null) {
            PyCraft.LOGGER.warn("Cannot start script '{}': bridge is not running", script);
            return false;
        }
        return currentProcessManager.startScript(script, params);
    }

    public boolean stopScript(String script) {
        PythonProcessManager currentProcessManager = processManager;
        if (script == null || currentProcessManager == null) {
            return false;
        }
        return currentProcessManager.stopScript(script);
    }

    public void sendTo(String script, JsonObject message) {
        ClientConnection connection = connections.get(script);
        if (connection == null) {
            PyCraft.LOGGER.debug("No active bridge connection for script '{}'", script);
            return;
        }
        if (!connection.send(message)) {
            connections.remove(script, connection);
        }
    }

    public void broadcast(JsonObject message) {
        for (Map.Entry<String, ClientConnection> entry : connections.entrySet()) {
            if (!entry.getValue().send(message)) {
                connections.remove(entry.getKey(), entry.getValue());
            }
        }
    }

    void onScriptProcessExit(String script) {
        ClientConnection connection = connections.get(script);
        if (connection != null) {
            connection.close();
        }
        RenderController.INSTANCE.clearScene(script);
        ScriptManager.INSTANCE.onConnectionClosed(script);
        VirtualInput.clearAll();
        RotationController.INSTANCE.setActive(false);
    }

    private void acceptLoop(ServerSocket listeningSocket, BridgeSettings currentSettings) {
        while (running.get()) {
            try {
                Socket clientSocket = listeningSocket.accept();
                clientSocket.setTcpNoDelay(true);
                ExecutorService currentExecutor = ioExecutor;
                if (currentExecutor == null || currentExecutor.isShutdown()) {
                    clientSocket.close();
                    return;
                }
                currentExecutor.execute(() -> handleSocket(clientSocket, currentSettings));
            } catch (SocketException exception) {
                if (running.get()) {
                    PyCraft.LOGGER.warn("Bridge accept loop stopped unexpectedly: {}", exception.getMessage());
                }
                return;
            } catch (IOException exception) {
                if (running.get()) {
                    PyCraft.LOGGER.warn("Bridge accept failed: {}", exception.getMessage());
                }
            }
        }
    }

    private void handleSocket(Socket socket, BridgeSettings currentSettings) {
        ClientConnection connection = null;
        try {
            connection = new ClientConnection(
                    socket,
                    gson,
                    currentSettings.debugProtocol(),
                    this::removeConnection);
            connection.setReadTimeout(HELLO_TIMEOUT_MS);

            while (running.get() && !connection.isClosed()) {
                String line = connection.readLine();
                if (line == null) {
                    break;
                }
                dispatchLine(connection, line);
                if (!connection.isHandshaken()) {
                    break;
                }
            }
        } catch (SocketTimeoutException exception) {
            if (connection != null && !connection.isHandshaken()) {
                PyCraft.LOGGER.warn(
                        "Bridge connection from {} did not send hello within {} ms",
                        connection.remoteAddress(),
                        HELLO_TIMEOUT_MS);
            }
        } catch (IOException exception) {
            if (running.get()) {
                String script = connection == null ? "<unknown>" : connection.scriptForLog();
                PyCraft.LOGGER.debug("Bridge connection closed for '{}': {}", script, exception.getMessage());
            }
        } catch (RuntimeException exception) {
            String script = connection == null ? "<unknown>" : connection.scriptForLog();
            PyCraft.LOGGER.warn("Bridge connection failed for '{}'", script, exception);
        } finally {
            if (connection != null) {
                connection.close();
            } else {
                try {
                    socket.close();
                } catch (IOException ignored) {
                    // Socket was never handed to a ClientConnection.
                }
            }
        }
    }

    private void dispatchLine(ClientConnection connection, String line) {
        BridgeSettings currentSettings = settings;
        if (currentSettings != null && currentSettings.debugProtocol()) {
            PyCraft.LOGGER.info(
                    "Bridge RX [{}] {}",
                    connection.scriptForLog(),
                    Protocol.truncate(line, 512));
        }

        final JsonObject message;
        try {
            JsonElement parsed = JsonParser.parseString(line);
            if (!parsed.isJsonObject()) {
                throw new IllegalArgumentException("message is not a JSON object");
            }
            message = parsed.getAsJsonObject();
        } catch (RuntimeException exception) {
            PyCraft.LOGGER.warn(
                    "Malformed JSON from {}: {} ({})",
                    connection.scriptForLog(),
                    Protocol.truncate(line, 512),
                    exception.getMessage());
            PyCraft.LOGGER.debug("Malformed JSON exception details", exception);
            return;
        }

        String type = Protocol.string(message, "type").orElse("");
        if (!connection.isHandshaken()) {
            if (!Protocol.TYPE_HELLO.equals(type)) {
                PyCraft.LOGGER.warn("Connection sent '{}' before hello, closing", type);
                connection.close();
                return;
            }
            handleHello(connection, message);
            return;
        }

        try {
            switch (type) {
                case Protocol.TYPE_PING -> handlePing(connection, message);
                case Protocol.TYPE_REQUEST -> handleRequest(connection, message);
                case Protocol.TYPE_INJECT -> handleInject(connection, message);
                case Protocol.TYPE_RENDER -> handleRender(connection, message);
                case Protocol.TYPE_HELLO -> {
                    // Repeated handshakes are harmless.
                }
                default -> {
                    PyCraft.LOGGER.warn("Unknown message type '{}' from {}", type, connection.scriptForLog());
                    Protocol.integer(message, "id")
                            .ifPresent(id -> sendError(connection, id, "unknown type: " + type));
                }
            }
        } catch (RuntimeException exception) {
            PyCraft.LOGGER.warn(
                    "Error handling bridge message type '{}' from {}",
                    type,
                    connection.scriptForLog(),
                    exception);
        }
    }

    private void handleHello(ClientConnection connection, JsonObject message) {
        String script = Protocol.string(message, "script").orElse("");
        if (!isValidScriptName(script)) {
            PyCraft.LOGGER.warn(
                    "Bridge connection from {} sent invalid script name '{}', closing",
                    connection.remoteAddress(),
                    script);
            connection.close();
            return;
        }

        try {
            connection.completeHandshake(script);
        } catch (IOException exception) {
            PyCraft.LOGGER.debug("Failed to finalize bridge handshake for '{}': {}", script, exception.getMessage());
            connection.close();
            return;
        }

        ClientConnection previous = connections.put(script, connection);
        if (previous != null && previous != connection) {
            PyCraft.LOGGER.info("Replacing existing bridge connection for script '{}'", script);
            previous.close();
        }

        JsonObject helloOk = Protocol.helloOk(script);
        ScriptEntry scriptEntry = ScriptManager.INSTANCE.get(script);
        if (scriptEntry != null && !scriptEntry.params.asMap().isEmpty()) {
            helloOk.add("params", gson.toJsonTree(scriptEntry.params.asMap()));
        }
        if (!connection.send(helloOk)) {
            connection.close();
        }
    }

    private void handlePing(ClientConnection connection, JsonObject message) {
        int id = Protocol.integer(message, "id").orElse(-1);
        JsonObject result = new JsonObject();
        result.addProperty("ok", true);
        result.addProperty("pong", System.currentTimeMillis());
        sendResponse(connection, id, result);
    }

    private void handleRequest(ClientConnection connection, JsonObject message) {
        OptionalInt idValue = Protocol.integer(message, "id");
        if (idValue.isEmpty()) {
            PyCraft.LOGGER.warn("Bridge request from {} is missing an integer id", connection.scriptForLog());
            return;
        }
        int id = idValue.getAsInt();

        Optional<String> methodValue = Protocol.string(message, "method");
        if (methodValue.isEmpty() || methodValue.get().isBlank()) {
            sendError(connection, id, "request is missing method");
            return;
        }
        String method = methodValue.get();

        JsonObject args = new JsonObject();
        if (message.has("args")) {
            JsonElement argsElement = message.get("args");
            if (!argsElement.isJsonObject()) {
                sendError(connection, id, "request args must be an object");
                return;
            }
            args = argsElement.getAsJsonObject();
        }

        if (!"get_state".equals(method)) {
            sendError(connection, id, "unknown method: " + method);
            return;
        }

        final JsonObject requestArgs = args;
        Minecraft.getInstance().execute(() -> {
            if (connection.isClosed()) {
                return;
            }
            try {
                JsonObject result = StateReader.read(requestArgs);
                sendResponse(connection, id, result);
            } catch (RuntimeException exception) {
                PyCraft.LOGGER.warn(
                        "Bridge request '{}' failed for {}",
                        method,
                        connection.scriptForLog(),
                        exception);
                sendError(connection, id, exception.getMessage());
            }
        });
    }

    private void handleInject(ClientConnection connection, JsonObject message) {
        String action = Protocol.string(message, "action").orElse("");
        if (action.isBlank()) {
            PyCraft.LOGGER.warn("Bridge inject from {} is missing action", connection.scriptForLog());
            return;
        }

        try {
            switch (action) {
                case "key" -> {
                    int keyCode = parseKey(message.get("key"));
                    int state = requireInt(message, "state");
                    scheduleInjection(
                            connection,
                            action,
                            () -> InputInjector.injectKey(keyCode, state));
                }
                case "mouse_button" -> {
                    int button = requireInt(message, "button");
                    int state = requireInt(message, "state");
                    scheduleInjection(
                            connection,
                            action,
                            () -> InputInjector.injectMouseButton(button, state));
                }
                case "chat" -> {
                    String text = requireString(message, "text");
                    scheduleInjection(
                            connection,
                            action,
                            () -> ChatSender.sendMessage(text));
                }
                case "command" -> {
                    String command = requireString(message, "command");
                    scheduleInjection(
                            connection,
                            action,
                            () -> ChatSender.sendCommand(command));
                }
                case "set_rotation" -> {
                    float yaw = requireFloat(message, "yaw");
                    float pitch = requireFloat(message, "pitch");
                    scheduleInjection(
                            connection,
                            action,
                            () -> InputInjector.setRotation(yaw, pitch));
                }
                case "turn_by" -> {
                    float deltaYaw = requireFloat(message, "delta_yaw");
                    float deltaPitch = requireFloat(message, "delta_pitch");
                    scheduleInjection(
                            connection,
                            action,
                            () -> InputInjector.turnBy(deltaYaw, deltaPitch));
                }
                case "unlock_rotation" -> scheduleInjection(
                        connection,
                        action,
                        InputInjector::unlockRotation);
                default -> PyCraft.LOGGER.warn(
                        "Unknown inject action '{}' from {}",
                        action,
                        connection.scriptForLog());
            }
        } catch (IllegalArgumentException exception) {
            PyCraft.LOGGER.warn(
                    "Invalid inject action '{}' from {}: {}",
                    action,
                    connection.scriptForLog(),
                    exception.getMessage());
        }
    }

    private void scheduleInjection(ClientConnection connection, String action, Runnable task) {
        Minecraft.getInstance().execute(() -> {
            if (connection.isClosed()) {
                return;
            }
            try {
                task.run();
            } catch (RuntimeException exception) {
                PyCraft.LOGGER.warn(
                        "Failed to execute inject action '{}' from {}",
                        action,
                        connection.scriptForLog(),
                        exception);
            }
        });
    }

    private static int parseKey(JsonElement element) {
        if (element == null || !element.isJsonPrimitive()) {
            throw new IllegalArgumentException("key must be an integer or key name");
        }
        JsonPrimitive primitive = element.getAsJsonPrimitive();
        if (primitive.isNumber()) {
            try {
                return primitive.getAsBigDecimal().intValueExact();
            } catch (ArithmeticException | NumberFormatException exception) {
                throw new IllegalArgumentException("key code must be an integer");
            }
        }
        if (primitive.isString()) {
            String name = primitive.getAsString();
            int keyCode = KeyNames.toGlfwCode(name);
            if (keyCode < 0) {
                throw new IllegalArgumentException("unknown key name: " + name);
            }
            return keyCode;
        }
        throw new IllegalArgumentException("key must be an integer or key name");
    }

    private static int requireInt(JsonObject message, String field) {
        return Protocol.integer(message, field)
                .orElseThrow(() -> new IllegalArgumentException(field + " must be an integer"));
    }

    private static String requireString(JsonObject message, String field) {
        return Protocol.string(message, field)
                .orElseThrow(() -> new IllegalArgumentException(field + " must be a string"));
    }

    private static float requireFloat(JsonObject message, String field) {
        JsonElement element = message.get(field);
        if (element == null
                || !element.isJsonPrimitive()
                || !element.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException(field + " must be a number");
        }
        double value = element.getAsDouble();
        if (!Double.isFinite(value)) {
            throw new IllegalArgumentException(field + " must be finite");
        }
        float floatValue = (float) value;
        if (!Float.isFinite(floatValue)) {
            throw new IllegalArgumentException(field + " is outside the supported float range");
        }
        return floatValue;
    }

    private void handleRender(ClientConnection connection, JsonObject message) {
        RenderController.INSTANCE.handleRenderMessage(connection.scriptForLog(), message);
    }

    private static ServerSocket bindServer(int preferredPort) throws IOException {
        if (preferredPort > 0) {
            try {
                return createBoundServer(preferredPort);
            } catch (IOException exception) {
                PyCraft.LOGGER.warn(
                        "Preferred Bridge port {} is unavailable; selecting an available port: {}",
                        preferredPort,
                        exception.getMessage());
            }
        }
        return createBoundServer(0);
    }

    private static ServerSocket createBoundServer(int port) throws IOException {
        ServerSocket socket = new ServerSocket();
        String operatingSystem = System.getProperty("os.name", "");
        socket.setReuseAddress(!operatingSystem.toLowerCase(java.util.Locale.ROOT).contains("win"));
        try {
            socket.bind(
                    new InetSocketAddress(InetAddress.getByName("127.0.0.1"), port),
                    50);
            return socket;
        } catch (IOException exception) {
            try {
                socket.close();
            } catch (IOException ignored) {
                // Preserve the bind failure.
            }
            throw exception;
        }
    }

    private void sendResponse(ClientConnection connection, int id, Object result) {
        connection.send(Protocol.response(id, gson.toJsonTree(result)));
    }

    private void sendError(ClientConnection connection, int id, String message) {
        connection.send(Protocol.error(id, message));
    }

    private void removeConnection(ClientConnection connection) {
        String script = connection.scriptOrNull();
        if (script != null) {
            boolean activeConnection = connections.remove(script, connection);
            RenderController.INSTANCE.clearScene(script);
            if (activeConnection) {
                ScriptManager.INSTANCE.onConnectionClosed(script);
            }
        }
    }

    private void closeServer() {
        ServerSocket currentServer = server;
        server = null;
        if (currentServer != null) {
            try {
                currentServer.close();
            } catch (IOException exception) {
                PyCraft.LOGGER.debug("Error closing bridge server: {}", exception.getMessage());
            }
        }
    }

    private void shutdownExecutor() {
        ExecutorService currentExecutor = ioExecutor;
        ioExecutor = null;
        if (currentExecutor == null) {
            return;
        }
        currentExecutor.shutdownNow();
        try {
            currentExecutor.awaitTermination(2, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private void registerShutdownHook() {
        if (!shutdownHookRegistered.compareAndSet(false, true)) {
            return;
        }
        try {
            Runtime.getRuntime().addShutdownHook(new Thread(this::stop, "pycraft-bridge-shutdown"));
        } catch (IllegalStateException exception) {
            PyCraft.LOGGER.debug("JVM shutdown already in progress; bridge shutdown hook was not registered");
        }
    }

    private static boolean isValidScriptName(String script) {
        if (script == null
                || script.isBlank()
                || script.length() > MAX_SCRIPT_NAME_LENGTH
                || script.startsWith("/")
                || script.endsWith("/")
                || script.contains("\\")
                || script.contains("..")
                || script.chars().anyMatch(Character::isISOControl)) {
            return false;
        }
        for (String segment : script.split("/", -1)) {
            if (segment.isBlank() || segment.equals(".")) {
                return false;
            }
        }
        return true;
    }
}
