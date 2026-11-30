package net.astrum.helper.mixin;

import net.astrum.helper.compat.Overlay;
import net.astrum.helper.hud.Metrics;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
//? if <26.1 {
import net.minecraft.client.gui.render.state.GuiRenderState;
//?}
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {

    @Shadow
    @Final
    private Minecraft minecraft;

    //? if <26.1 {
    @Shadow
    @Final
    GuiRenderState guiRenderState;

    @Inject(method = "render", at = @At("HEAD"))
    private void astrumhelper$frame(DeltaTracker delta, boolean tick, CallbackInfo ci) {
        Metrics.frame();
    }

    /** После всего остального интерфейса — поверх экранов, меню и всплывающих подсказок. */
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;renderDeferredSubtitles()V", shift = At.Shift.AFTER))
    private void astrumhelper$overlay(DeltaTracker delta, boolean tick, CallbackInfo ci) {
        Overlay.render(minecraft, guiRenderState);
    }
    //?} else {
    /*@Inject(method = "extract", at = @At("HEAD"))
    private void astrumhelper$frame(DeltaTracker delta, boolean tick, CallbackInfo ci) {
        Metrics.frame();
    }

    *///?}
    //? if >=26.1 && <26.2 {
    /*@Shadow
    @Final
    private net.minecraft.client.renderer.state.GameRenderState gameRenderState;

    @Inject(method = "extractGui", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;extractDeferredSubtitles()V", shift = At.Shift.AFTER))
    private void astrumhelper$overlay(DeltaTracker delta, boolean level, boolean loaded, CallbackInfo ci) {
        Overlay.render(minecraft, gameRenderState.guiRenderState);
    }
    *///?}
}
