package com.pycraft.client.chat;

import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;

public final class ChatSender {
    public static void sendMessage(String message) {
        ClientPacketListener connection = requireConnection();
        connection.sendChat(validateMessage(message));
    }

    public static void sendCommand(String command) {
        ClientPacketListener connection = requireConnection();
        connection.sendCommand(normalizeCommand(command));
    }

    static String validateMessage(String message) {
        validateText(message, "message");
        if (message.stripLeading().startsWith("/")) {
            throw new IllegalArgumentException(
                    "chat messages cannot start with '/'; use send_command() for commands");
        }
        if (message.length() > SharedConstants.MAX_CHAT_LENGTH) {
            throw new IllegalArgumentException(
                    "chat message exceeds " + SharedConstants.MAX_CHAT_LENGTH + " characters");
        }
        return message;
    }

    static String normalizeCommand(String command) {
        validateText(command, "command");
        String normalized = command.strip();
        if (normalized.startsWith("/")) {
            normalized = normalized.substring(1).stripLeading();
        }
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("command must not be empty");
        }
        if (normalized.length() > SharedConstants.MAX_USER_INPUT_COMMAND_LENGTH) {
            throw new IllegalArgumentException(
                    "command exceeds "
                            + SharedConstants.MAX_USER_INPUT_COMMAND_LENGTH
                            + " characters");
        }
        return normalized;
    }

    private static void validateText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        if (value.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException(field + " must not contain control characters");
        }
    }

    private static ClientPacketListener requireConnection() {
        Minecraft minecraft = Minecraft.getInstance();
        ClientPacketListener connection = minecraft.getConnection();
        if (minecraft.player == null || minecraft.level == null || connection == null) {
            throw new IllegalStateException("player is not connected to a world");
        }
        return connection;
    }

    private ChatSender() {
    }
}
