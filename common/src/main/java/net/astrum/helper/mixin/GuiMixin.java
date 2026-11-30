//? if >=26.2
package net.astrum.helper.mixin;

import net.astrum.helper.compat.Disconnects;
import net.astrum.helper.compat.Overlay;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public abstract class GuiMixin {

    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    @Final
    private GuiRenderState guiRenderState;

    /** После всего остального интерфейса — поверх экранов, меню и всплывающих подсказок. */
    @Inject(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Hud;extractDeferredSubtitles()V", shift = At.Shift.AFTER))
    private void astrumhelper$overlay(DeltaTracker delta, boolean level, boolean loaded, CallbackInfo ci) {
        Overlay.render(minecraft, guiRenderState);
    }

    @Inject(method = "setScreen", at = @At("HEAD"))
    private void astrumhelper$screen(Screen screen, CallbackInfo ci) {
        Disconnects.screen(screen);
    }
}
