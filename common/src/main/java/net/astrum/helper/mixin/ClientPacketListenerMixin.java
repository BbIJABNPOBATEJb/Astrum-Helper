package net.astrum.helper.mixin;

import net.astrum.helper.mc.Live;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.network.protocol.ping.ClientboundPongResponsePacket;
import net.minecraft.util.Util;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {

    @Inject(method = "handleSetTime", at = @At("HEAD"))
    private void astrumhelper$time(ClientboundSetTimePacket p, CallbackInfo ci) {
        if (Minecraft.getInstance().isSameThread()) Live.time();
    }

    @Inject(method = "handlePongResponse", at = @At("HEAD"))
    private void astrumhelper$pong(ClientboundPongResponsePacket p, CallbackInfo ci) {
        Live.pong(p.time(), Util.getMillis());
    }
}
