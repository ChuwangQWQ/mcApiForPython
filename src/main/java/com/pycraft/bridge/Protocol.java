package com.pycraft.bridge;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.OptionalInt;

public final class Protocol {
    public static final String TYPE_HELLO = "hello";
    public static final String TYPE_HELLO_OK = "hello_ok";
    public static final String TYPE_PING = "ping";
    public static final String TYPE_REQUEST = "request";
    public static final String TYPE_RESPONSE = "response";
    public static final String TYPE_INJECT = "inject";
    public static final String TYPE_RENDER = "render";
    public static final String TYPE_EVENT = "event";
    public static final String TYPE_SET_PARAM = "set_param";
    public static final String TYPE_SHUTDOWN = "shutdown";
    public static final String TYPE_RELOAD = "reload";

    private static final int MAX_LOG_MESSAGE_LENGTH = 512;

    private Protocol() {
    }

    public static JsonObject helloOk(String script) {
        JsonObject message = new JsonObject();
        message.addProperty("type", TYPE_HELLO_OK);
        message.addProperty("script", script);
        return message;
    }

    public static JsonObject response(int id, JsonElement result) {
        JsonObject message = new JsonObject();
        message.addProperty("type", TYPE_RESPONSE);
        message.addProperty("id", id);
        message.add("result", result == null ? JsonNull.INSTANCE : result);
        return message;
    }

    public static JsonObject error(int id, String error) {
        JsonObject message = new JsonObject();
        message.addProperty("type", TYPE_RESPONSE);
        message.addProperty("id", id);
        message.addProperty("error", error == null ? "unknown error" : error);
        return message;
    }

    public static JsonObject shutdown(String script) {
        JsonObject message = new JsonObject();
        message.addProperty("type", TYPE_SHUTDOWN);
        message.addProperty("script", script);
        return message;
    }

    public static JsonObject event(String name, JsonObject payload) {
        JsonObject message = payload == null ? new JsonObject() : payload.deepCopy();
        message.addProperty("type", TYPE_EVENT);
        message.addProperty("name", name);
        return message;
    }

    public static JsonObject setParam(String script, String name, JsonElement value) {
        JsonObject message = new JsonObject();
        message.addProperty("type", TYPE_SET_PARAM);
        message.addProperty("script", script);
        message.addProperty("name", name);
        message.add("value", value == null ? JsonNull.INSTANCE : value);
        return message;
    }

    public static JsonObject reload(String script) {
        JsonObject message = new JsonObject();
        message.addProperty("type", TYPE_RELOAD);
        message.addProperty("script", script);
        return message;
    }

    public static Optional<String> string(JsonObject message, String field) {
        JsonElement element = message.get(field);
        if (element == null || !element.isJsonPrimitive()) {
            return Optional.empty();
        }
        JsonPrimitive primitive = element.getAsJsonPrimitive();
        if (!primitive.isString()) {
            return Optional.empty();
        }
        return Optional.of(primitive.getAsString());
    }

    public static OptionalInt integer(JsonObject message, String field) {
        JsonElement element = message.get(field);
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            return OptionalInt.empty();
        }

        try {
            BigDecimal value = element.getAsBigDecimal();
            return OptionalInt.of(value.intValueExact());
        } catch (ArithmeticException | NumberFormatException exception) {
            return OptionalInt.empty();
        }
    }

    public static String describeForLog(JsonObject message, Gson gson) {
        JsonObject summary = message.deepCopy();
        if (TYPE_RENDER.equals(string(summary, "type").orElse(""))) {
            JsonElement elements = summary.get("elements");
            if (elements != null && elements.isJsonArray()) {
                JsonArray array = elements.getAsJsonArray();
                summary.remove("elements");
                summary.addProperty("elements_count", array.size());
            }
        }
        return truncate(gson.toJson(summary), MAX_LOG_MESSAGE_LENGTH);
    }

    static String truncate(String text, int maxLength) {
        if (text == null || text.length() <= maxLength) {
            return text;
        }
        return text.substring(0, maxLength) + "...<truncated>";
    }
}
