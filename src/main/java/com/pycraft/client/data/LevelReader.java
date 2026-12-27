package com.pycraft.client.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

public final class LevelReader {
    private static final int DEFAULT_ENTITY_LIMIT = 200;
    private static final int MAX_BLOCKS = 4096;

    private LevelReader() {
    }

    public static JsonObject read(JsonObject args) {
        JsonObject result = new JsonObject();
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null) {
            result.addProperty("available", false);
            return result;
        }

        result.addProperty("available", true);
        result.addProperty("dimension", level.dimension().identifier().toString());
        result.addProperty("day_time", level.getDayTime());
        result.addProperty("rain_level", StateReader.round(level.getRainLevel(1.0F), 3));
        result.addProperty("thunder_level", StateReader.round(level.getThunderLevel(1.0F), 3));
        result.addProperty("sea_level", level.getSeaLevel());
        result.addProperty("min_build_height", level.getMinY());
        result.addProperty("max_build_height", level.getMaxY() + 1);

        JsonArray entities = new JsonArray();
        int limit = entityLimit(args);
        if (args != null && args.has("box")) {
            JsonElement boxElement = args.get("box");
            if (!boxElement.isJsonObject()) {
                throw new IllegalArgumentException("level.args.box must be an object");
            }
            AABB box = parseBox(boxElement.getAsJsonObject());
            List<Entity> found = level.getEntitiesOfClass(Entity.class, box, entity -> true);
            found.stream().limit(limit).forEach(entity -> entities.add(entityBrief(entity)));
        } else {
            LocalPlayer player = minecraft.player;
            if (player != null) {
                AABB around = player.getBoundingBox().inflate(64.0);
                List<Entity> found = level.getEntitiesOfClass(Entity.class, around, entity -> entity != player);
                found.stream().limit(limit).forEach(entity -> entities.add(entityBrief(entity)));
            }
        }
        result.add("entities", entities);

        if (args != null && args.has("blocks")) {
            JsonElement blocksElement = args.get("blocks");
            if (!blocksElement.isJsonArray()) {
                throw new IllegalArgumentException("level.args.blocks must be an array");
            }
            JsonArray positions = blocksElement.getAsJsonArray();
            if (positions.size() > MAX_BLOCKS) {
                throw new IllegalArgumentException(
                        "blocks query too large: " + positions.size() + " (max " + MAX_BLOCKS + ")");
            }

            JsonArray blocks = new JsonArray();
            for (int index = 0; index < positions.size(); index++) {
                BlockPos position = parseBlockPos(positions.get(index), "level.args.blocks[" + index + "]");
                BlockState state = level.getBlockState(position);
                JsonObject block = new JsonObject();
                block.addProperty("x", position.getX());
                block.addProperty("y", position.getY());
                block.addProperty("z", position.getZ());
                block.addProperty(
                        "block",
                        StateReader.registryName(BuiltInRegistries.BLOCK, state.getBlock()));
                block.addProperty("brightness", level.getBrightness(LightLayer.BLOCK, position));
                blocks.add(block);
            }
            result.add("blocks", blocks);
        }
        return result;
    }

    private static int entityLimit(JsonObject args) {
        if (args == null || !args.has("limit")) {
            return DEFAULT_ENTITY_LIMIT;
        }
        int requested = StateReader.getExactInt(args.get("limit"), "level.args.limit");
        if (requested < 1) {
            throw new IllegalArgumentException("level.args.limit must be positive");
        }
        return Math.min(requested, DEFAULT_ENTITY_LIMIT);
    }

    private static AABB parseBox(JsonObject box) {
        return new AABB(
                StateReader.getFiniteDouble(box, "x1", "level.args.box"),
                StateReader.getFiniteDouble(box, "y1", "level.args.box"),
                StateReader.getFiniteDouble(box, "z1", "level.args.box"),
                StateReader.getFiniteDouble(box, "x2", "level.args.box"),
                StateReader.getFiniteDouble(box, "y2", "level.args.box"),
                StateReader.getFiniteDouble(box, "z2", "level.args.box"));
    }

    private static BlockPos parseBlockPos(JsonElement element, String context) {
        if (element == null) {
            throw new IllegalArgumentException(context + " must be [x,y,z] or {x,y,z}");
        }
        if (element.isJsonArray()) {
            JsonArray array = element.getAsJsonArray();
            if (array.size() != 3) {
                throw new IllegalArgumentException(context + " array must contain exactly three integers");
            }
            return new BlockPos(
                    StateReader.getExactInt(array.get(0), context + "[0]"),
                    StateReader.getExactInt(array.get(1), context + "[1]"),
                    StateReader.getExactInt(array.get(2), context + "[2]"));
        }
        if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            return new BlockPos(
                    StateReader.getExactInt(object.get("x"), context + ".x"),
                    StateReader.getExactInt(object.get("y"), context + ".y"),
                    StateReader.getExactInt(object.get("z"), context + ".z"));
        }
        throw new IllegalArgumentException(context + " must be [x,y,z] or {x,y,z}");
    }

    private static JsonObject entityBrief(Entity entity) {
        JsonObject result = new JsonObject();
        result.addProperty("id", entity.getId());
        result.addProperty("uuid", entity.getUUID().toString());
        result.addProperty(
                "type",
                StateReader.registryName(BuiltInRegistries.ENTITY_TYPE, entity.getType()));
        result.add("position", StateReader.vec3(entity.getX(), entity.getY(), entity.getZ()));
        result.addProperty("yaw", StateReader.round(entity.getYRot(), 2));
        result.addProperty("pitch", StateReader.round(entity.getXRot(), 2));

        if (entity instanceof LivingEntity living) {
            result.addProperty("health", StateReader.round(living.getHealth(), 2));
            result.addProperty("max_health", StateReader.round(living.getMaxHealth(), 2));
        }
        if (entity instanceof Player player) {
            result.addProperty("player_name", player.getScoreboardName());
        }
        return result;
    }
}
