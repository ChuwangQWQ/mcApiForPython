package com.pycraft.mixin;

import com.pycraft.PyCraft;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public class MinecraftSmokeMixin {
    @Inject(method = "run", at = @At("HEAD"))
    private void pycraft$smoke(CallbackInfo ci) {
        PyCraft.LOGGER.info("Mixin pipeline OK");
    }
}
