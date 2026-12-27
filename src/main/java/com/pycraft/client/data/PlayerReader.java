package com.pycraft.client.data;

import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.server.permissions.Permissions;

public final class PlayerReader {
    private PlayerReader() {
    }

    public static JsonObject read() {
        JsonObject result = new JsonObject();
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            result.addProperty("available", false);
            return result;
        }

        result.addProperty("available", true);
        result.add("position", StateReader.vec3(player.getX(), player.getY(), player.getZ()));
        result.addProperty("yaw", StateReader.round(player.getYRot(), 2));
        result.addProperty("pitch", StateReader.round(player.getXRot(), 2));
        result.add(
                "velocity",
                StateReader.vec3(
                        player.getDeltaMovement().x,
                        player.getDeltaMovement().y,
                        player.getDeltaMovement().z));
        result.addProperty("on_ground", player.onGround());
        result.addProperty("in_water", player.isInWater());
        result.addProperty("fall_flying", player.isFallFlying());
        result.addProperty("sprinting", player.isSprinting());
        result.addProperty("sneaking", player.isShiftKeyDown());

        result.addProperty("health", StateReader.round(player.getHealth(), 2));
        result.addProperty("max_health", StateReader.round(player.getMaxHealth(), 2));
        result.addProperty("food", player.getFoodData().getFoodLevel());
        result.addProperty("saturation", StateReader.round(player.getFoodData().getSaturationLevel(), 2));
        result.addProperty("air_supply", player.getAirSupply());
        result.addProperty("armor", player.getArmorValue());

        result.addProperty("experience_level", player.experienceLevel);
        result.addProperty("experience_progress", StateReader.round(player.experienceProgress, 4));
        result.addProperty("total_experience", player.totalExperience);

        result.addProperty("uuid", player.getUUID().toString());
        result.addProperty("name", player.getScoreboardName());
        result.addProperty("permission_level", permissionLevel(player.permissions()));

        JsonObject mainHand = StateReader.itemStack(player.getMainHandItem());
        JsonObject offHand = StateReader.itemStack(player.getOffhandItem());
        StateReader.addNullable(result, "main_hand", mainHand);
        StateReader.addNullable(result, "off_hand", offHand);
        result.add("inventory", StateReader.inventoryArray(player.getInventory()));
        return result;
    }

    private static int permissionLevel(PermissionSet permissions) {
        if (permissions == null) {
            return 0;
        }
        if (permissions instanceof LevelBasedPermissionSet levelBased) {
            return levelBased.level().id();
        }
        if (permissions.hasPermission(Permissions.COMMANDS_OWNER)) {
            return 4;
        }
        if (permissions.hasPermission(Permissions.COMMANDS_ADMIN)) {
            return 3;
        }
        if (permissions.hasPermission(Permissions.COMMANDS_GAMEMASTER)) {
            return 2;
        }
        if (permissions.hasPermission(Permissions.COMMANDS_MODERATOR)) {
            return 1;
        }
        return 0;
    }
}
