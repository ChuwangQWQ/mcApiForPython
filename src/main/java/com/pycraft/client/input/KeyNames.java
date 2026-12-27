package com.pycraft.client.input;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.lwjgl.glfw.GLFW;

public final class KeyNames {
    private static final Map<String, Integer> NAME_TO_CODE = new HashMap<>();
    private static final Map<Integer, String> CODE_TO_NAME = new HashMap<>();
    private static final Map<String, String> ALIASES = Map.ofEntries(
            Map.entry("LSHIFT", "LEFT_SHIFT"),
            Map.entry("RSHIFT", "RIGHT_SHIFT"),
            Map.entry("LCTRL", "LEFT_CONTROL"),
            Map.entry("RCTRL", "RIGHT_CONTROL"),
            Map.entry("LALT", "LEFT_ALT"),
            Map.entry("RALT", "RIGHT_ALT"),
            Map.entry("ESC", "ESCAPE"),
            Map.entry("RETURN", "ENTER"),
            Map.entry("DEL", "DELETE"),
            Map.entry("INS", "INSERT"),
            Map.entry("PGUP", "PAGE_UP"),
            Map.entry("PGDN", "PAGE_DOWN"),
            Map.entry("↑", "UP"),
            Map.entry("↓", "DOWN"),
            Map.entry("←", "LEFT"),
            Map.entry("→", "RIGHT"),
            Map.entry("MOUSE4", "后侧键"),
            Map.entry("MOUSE5", "前侧键"),
            Map.entry("侧键 1", "后侧键"),
            Map.entry("侧键 2", "前侧键"),
            Map.entry("侧键_1", "后侧键"),
            Map.entry("侧键_2", "前侧键"));
    private static final Set<String> MOUSE_BINDINGS = Set.of(
            "左键",
            "右键",
            "中键",
            "后侧键",
            "前侧键",
            "鼠标 6",
            "鼠标 7",
            "鼠标 8");

    static {
        for (int index = 0; index < 26; index++) {
            register(String.valueOf((char) ('A' + index)), GLFW.GLFW_KEY_A + index);
        }
        for (int digit = 0; digit <= 9; digit++) {
            register(String.valueOf(digit), GLFW.GLFW_KEY_0 + digit);
        }
        for (int index = 1; index <= 24; index++) {
            register("F" + index, GLFW.GLFW_KEY_F1 + index - 1);
        }
        register("SPACE", GLFW.GLFW_KEY_SPACE);
        register("APOSTROPHE", GLFW.GLFW_KEY_APOSTROPHE);
        register("COMMA", GLFW.GLFW_KEY_COMMA);
        register("MINUS", GLFW.GLFW_KEY_MINUS);
        register("PERIOD", GLFW.GLFW_KEY_PERIOD);
        register("SLASH", GLFW.GLFW_KEY_SLASH);
        register("SEMICOLON", GLFW.GLFW_KEY_SEMICOLON);
        register("EQUAL", GLFW.GLFW_KEY_EQUAL);
        register("LEFT_BRACKET", GLFW.GLFW_KEY_LEFT_BRACKET);
        register("BACKSLASH", GLFW.GLFW_KEY_BACKSLASH);
        register("RIGHT_BRACKET", GLFW.GLFW_KEY_RIGHT_BRACKET);
        register("GRAVE_ACCENT", GLFW.GLFW_KEY_GRAVE_ACCENT);
        register("ENTER", GLFW.GLFW_KEY_ENTER);
        register("ESCAPE", GLFW.GLFW_KEY_ESCAPE);
        register("TAB", GLFW.GLFW_KEY_TAB);
        register("BACKSPACE", GLFW.GLFW_KEY_BACKSPACE);
        register("INSERT", GLFW.GLFW_KEY_INSERT);
        register("DELETE", GLFW.GLFW_KEY_DELETE);
        register("HOME", GLFW.GLFW_KEY_HOME);
        register("END", GLFW.GLFW_KEY_END);
        register("PAGE_UP", GLFW.GLFW_KEY_PAGE_UP);
        register("PAGE_DOWN", GLFW.GLFW_KEY_PAGE_DOWN);
        register("UP", GLFW.GLFW_KEY_UP);
        register("DOWN", GLFW.GLFW_KEY_DOWN);
        register("LEFT", GLFW.GLFW_KEY_LEFT);
        register("RIGHT", GLFW.GLFW_KEY_RIGHT);
        register("LEFT_SHIFT", GLFW.GLFW_KEY_LEFT_SHIFT);
        register("RIGHT_SHIFT", GLFW.GLFW_KEY_RIGHT_SHIFT);
        register("LEFT_CONTROL", GLFW.GLFW_KEY_LEFT_CONTROL);
        register("RIGHT_CONTROL", GLFW.GLFW_KEY_RIGHT_CONTROL);
        register("LEFT_ALT", GLFW.GLFW_KEY_LEFT_ALT);
        register("RIGHT_ALT", GLFW.GLFW_KEY_RIGHT_ALT);
        register("CAPS_LOCK", GLFW.GLFW_KEY_CAPS_LOCK);
        register("NUM_LOCK", GLFW.GLFW_KEY_NUM_LOCK);
        register("PRINT_SCREEN", GLFW.GLFW_KEY_PRINT_SCREEN);
        register("PAUSE", GLFW.GLFW_KEY_PAUSE);
        register("SCROLL_LOCK", GLFW.GLFW_KEY_SCROLL_LOCK);
        register("MENU", GLFW.GLFW_KEY_MENU);

        for (int digit = 0; digit <= 9; digit++) {
            register("KP_" + digit, GLFW.GLFW_KEY_KP_0 + digit);
        }
        register("KP_DECIMAL", GLFW.GLFW_KEY_KP_DECIMAL);
        register("KP_DIVIDE", GLFW.GLFW_KEY_KP_DIVIDE);
        register("KP_MULTIPLY", GLFW.GLFW_KEY_KP_MULTIPLY);
        register("KP_SUBTRACT", GLFW.GLFW_KEY_KP_SUBTRACT);
        register("KP_ADD", GLFW.GLFW_KEY_KP_ADD);
        register("KP_ENTER", GLFW.GLFW_KEY_KP_ENTER);
        register("KP_EQUAL", GLFW.GLFW_KEY_KP_EQUAL);
    }

    private static void register(String name, int code) {
        NAME_TO_CODE.put(name, code);
        CODE_TO_NAME.put(code, name);
    }

    public static String normalize(String raw) {
        if (raw == null) {
            return null;
        }
        String text = raw.trim();
        if (text.isEmpty()) {
            return null;
        }
        if (MOUSE_BINDINGS.contains(text)) {
            return text;
        }

        String candidate = text.toUpperCase(Locale.ROOT)
                .replace('.', '_')
                .replace('-', '_')
                .replace(' ', '_');
        if (candidate.startsWith("KEY_KEYBOARD_")) {
            candidate = candidate.substring("KEY_KEYBOARD_".length());
        }
        candidate = ALIASES.getOrDefault(candidate, candidate);
        return NAME_TO_CODE.containsKey(candidate) || MOUSE_BINDINGS.contains(candidate)
                ? candidate
                : null;
    }

    public static int toGlfwCode(String name) {
        String normalized = normalize(name);
        return normalized == null ? -1 : NAME_TO_CODE.getOrDefault(normalized, -1);
    }

    public static String fromGlfwCode(int code) {
        return CODE_TO_NAME.get(code);
    }

    public static String fromMouseButton(int button) {
        String name = switch (button) {
            case 0 -> "左键";
            case 1 -> "右键";
            case 2 -> "中键";
            case 3 -> "后侧键";
            case 4 -> "前侧键";
            case 5 -> "鼠标 6";
            case 6 -> "鼠标 7";
            case 7 -> "鼠标 8";
            default -> null;
        };
        return name;
    }

    public static boolean isMouseBinding(String name) {
        String normalized = normalize(name);
        return normalized != null && MOUSE_BINDINGS.contains(normalized);
    }

    public static boolean isValid(String name) {
        return normalize(name) != null;
    }

    private KeyNames() {
    }
}
