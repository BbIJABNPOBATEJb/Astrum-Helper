package net.astrum.helper.mixin;

import net.astrum.helper.compat.BasePlatform;
import net.astrum.helper.mc.ConnectionWatch;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.TransferState;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ConnectScreen.class)
public abstract class ConnectScreenMixin {

    @Inject(method = "startConnecting", at = @At("HEAD"))
    private static void astrumhelper$connecting(Screen parent, Minecraft mc, ServerAddress address, ServerData data, boolean quick, TransferState transfer, CallbackInfo ci) {
        BasePlatform.lastServer = data;
        ConnectionWatch.connecting(address.getHost(), address.getPort());
    }
}
