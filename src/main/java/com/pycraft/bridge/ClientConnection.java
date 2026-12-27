package com.pycraft.bridge;

import com.pycraft.PyCraft;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

final class ClientConnection implements AutoCloseable {
    private final Socket socket;
    private final BufferedReader reader;
    private final BufferedWriter writer;
    private final Gson gson;
    private final boolean debugProtocol;
    private final Consumer<ClientConnection> onClosed;
    private final AtomicBoolean closed = new AtomicBoolean();

    private volatile boolean handshaken;
    private volatile String script;

    ClientConnection(
            Socket socket,
            Gson gson,
            boolean debugProtocol,
            Consumer<ClientConnection> onClosed) throws IOException {
        this.socket = socket;
        this.gson = gson;
        this.debugProtocol = debugProtocol;
        this.onClosed = onClosed;
        this.reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        this.writer = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
    }

    String readLine() throws IOException {
        return reader.readLine();
    }

    void setReadTimeout(int timeoutMs) throws IOException {
        socket.setSoTimeout(timeoutMs);
    }

    boolean send(JsonObject message) {
        if (closed.get()) {
            return false;
        }

        final String json;
        try {
            // Serialize before acquiring the output lock.
            json = gson.toJson(message);
        } catch (RuntimeException exception) {
            PyCraft.LOGGER.warn("Failed to serialize bridge message for '{}': {}", scriptForLog(), exception.getMessage());
            return false;
        }

        if (debugProtocol) {
            PyCraft.LOGGER.info("Bridge TX [{}] {}", scriptForLog(), Protocol.describeForLog(message, gson));
        }

        synchronized (writer) {
            if (closed.get()) {
                return false;
            }
            try {
                writer.write(json);
                writer.write('\n');
                writer.flush();
                return true;
            } catch (IOException exception) {
                PyCraft.LOGGER.warn("Bridge send failed for '{}': {}", scriptForLog(), exception.getMessage());
                close();
                return false;
            }
        }
    }

    void completeHandshake(String scriptName) throws IOException {
        this.script = scriptName;
        this.handshaken = true;
        socket.setSoTimeout(0);
    }

    boolean isHandshaken() {
        return handshaken;
    }

    boolean isClosed() {
        return closed.get();
    }

    String scriptOrNull() {
        return handshaken ? script : null;
    }

    String scriptForLog() {
        String currentScript = script;
        return currentScript == null ? "<unhandshaken>" : currentScript;
    }

    String remoteAddress() {
        return String.valueOf(socket.getRemoteSocketAddress());
    }

    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        try {
            socket.close();
        } catch (IOException exception) {
            PyCraft.LOGGER.debug("Error closing bridge socket for '{}': {}", scriptForLog(), exception.getMessage());
        } finally {
            onClosed.accept(this);
        }
    }
}
