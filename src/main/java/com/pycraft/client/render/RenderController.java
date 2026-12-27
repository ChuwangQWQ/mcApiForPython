package com.pycraft.client.render;

import com.pycraft.PyCraft;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.client.gui.GuiGraphics;

public final class RenderController {
    public static final RenderController INSTANCE = new RenderController();

    private final Map<String, AtomicReference<Scene>> scenes = new ConcurrentHashMap<>();

    private RenderController() {
    }

    public void setScene(String script, Scene scene) {
        if (scene == null) {
            scenes.remove(script);
        } else {
            scenes.computeIfAbsent(script, ignored -> new AtomicReference<>()).set(scene);
        }
    }

    public void handleRenderMessage(String script, JsonObject message) {
        String action = string(message, "action");
        if (action == null || action.isBlank()) {
            PyCraft.LOGGER.warn("Render message from {} is missing action", script);
            return;
        }

        switch (action) {
            case "set_scene" -> {
                JsonElement elementsElement = message.get("elements");
                if (elementsElement == null || !elementsElement.isJsonArray()) {
                    PyCraft.LOGGER.warn("Render set_scene from {} must contain an elements array", script);
                    return;
                }
                JsonArray elements = elementsElement.getAsJsonArray();
                Scene scene = SceneParser.parseElementByElement(
                        elements,
                        (index, exception) -> PyCraft.LOGGER.warn(
                                "Dropping invalid render element {} from {}: {}",
                                index,
                                script,
                                exception.getMessage()));
                setScene(script, scene);
            }
            case "clear" -> clearScene(script);
            default -> PyCraft.LOGGER.warn("Unknown render action '{}' from {}", action, script);
        }
    }

    public void clearScene(String script) {
        scenes.remove(script);
    }

    public void renderAll(GuiGraphics graphics) {
        scenes.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .forEach(entry -> {
                    Scene scene = entry.getValue().get();
                    if (scene == null) {
                        return;
                    }
                    for (SceneElement element : scene.elements()) {
                        element.draw(graphics);
                    }
                });
    }

    private static String string(JsonObject object, String field) {
        JsonElement element = object.get(field);
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            return null;
        }
        return element.getAsString();
    }
}
