package net.astrum.helper.mixin;

import net.astrum.helper.Helper;
import net.astrum.helper.ui.Notices;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {

    @Shadow
    @Final
    private Minecraft minecraft;

    @Unique
    private boolean astrumhelper$ate;

    @Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
    private void astrumhelper$button(long window, MouseButtonInfo info, int action, CallbackInfo ci) {
        if (window != minecraft.getWindow().handle() || info.button() != 0) return;
        MouseHandler self = (MouseHandler) (Object) this;
        if (action == 1 && !self.isMouseGrabbed() && Helper.platform().screen() != null
                && Notices.click(self.getScaledXPos(minecraft.getWindow()), self.getScaledYPos(minecraft.getWindow()))) {
            astrumhelper$ate = true;
            ci.cancel();
        } else if (action == 0 && astrumhelper$ate) {
            astrumhelper$ate = false;
            ci.cancel();
        }
    }
}
