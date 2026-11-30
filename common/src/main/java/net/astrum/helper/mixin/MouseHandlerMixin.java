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
        if (astrumhelper$eat(window, info, action)) ci.cancel();
    }

    /** На шаг раньше: Lunar в своём меню забирает нажатие в самом начале onButton. */
    //? if <26.1 {
    @Inject(method = "method_22686", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void astrumhelper$event(long window, MouseButtonInfo info, int action, CallbackInfo ci) {
        if (astrumhelper$eat(window, info, action)) ci.cancel();
    }
    //?} else if <26.3 {
    /*@Inject(method = "lambda$setup$3", at = @At("HEAD"), cancellable = true, require = 0)
    private void astrumhelper$event(long window, MouseButtonInfo info, int action, CallbackInfo ci) {
        if (astrumhelper$eat(window, info, action)) ci.cancel();
    }
    *///?}

    @Unique
    private boolean astrumhelper$eat(long window, MouseButtonInfo info, int action) {
        if (window != minecraft.getWindow().handle() || info.button() != 0) return false;
        MouseHandler self = (MouseHandler) (Object) this;
        if (action == 1 && !self.isMouseGrabbed() && Helper.platform().screen() != null
                && Notices.click(self.getScaledXPos(minecraft.getWindow()), self.getScaledYPos(minecraft.getWindow()))) {
            astrumhelper$ate = true;
            return true;
        }
        if (action == 0 && astrumhelper$ate) {
            astrumhelper$ate = false;
            return true;
        }
        return false;
    }
}
