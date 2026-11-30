package net.astrum.helper.mixin;

import net.astrum.helper.Helper;
import net.astrum.helper.compat.ReloadTasks;
import net.astrum.helper.mc.CrashWatch;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {

    @Inject(method = "tick", at = @At("TAIL"))
    private void astrumhelper$tick(CallbackInfo ci) {
        ReloadTasks.tick((Minecraft) (Object) this);
        Helper.tick(((Minecraft) (Object) this).isPaused());
    }

    //? if <26.2 {
    @Inject(method = "setScreen", at = @At("HEAD"))
    private void astrumhelper$screen(net.minecraft.client.gui.screens.Screen screen, CallbackInfo ci) {
        net.astrum.helper.compat.Disconnects.screen(screen);
    }
    //?}

    @Inject(method = "stop", at = @At("HEAD"))
    private void astrumhelper$stop(CallbackInfo ci) {
        CrashWatch.closed();
    }
}
