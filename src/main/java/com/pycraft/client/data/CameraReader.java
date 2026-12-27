package com.pycraft.client.data;

import com.google.gson.JsonObject;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

public final class CameraReader {
    private CameraReader() {
    }

    public static JsonObject read() {
        JsonObject result = new JsonObject();
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.gameRenderer == null) {
            result.addProperty("available", false);
            return result;
        }

        Camera camera = minecraft.gameRenderer.getMainCamera();
        Vec3 position = camera == null ? null : camera.position();
        if (camera == null || !camera.isInitialized() || position == null) {
            result.addProperty("available", false);
            return result;
        }

        result.addProperty("available", true);
        result.add("position", StateReader.vec3(position.x, position.y, position.z));
        result.addProperty("yaw", StateReader.round(camera.yRot(), 2));
        result.addProperty("pitch", StateReader.round(camera.xRot(), 2));
        result.addProperty("detached", camera.isDetached());
        result.addProperty("fov", minecraft.options == null ? 0 : minecraft.options.fov().get());
        return result;
    }
}
