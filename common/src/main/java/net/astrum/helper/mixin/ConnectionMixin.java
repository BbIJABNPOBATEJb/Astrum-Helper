package net.astrum.helper.mixin;

import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import net.astrum.helper.mc.ConnectionWatch;
import net.astrum.helper.mc.PackWatch;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ServerboundResourcePackPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Connection.class)
public abstract class ConnectionMixin {

    @Shadow
    private volatile PacketListener packetListener;

    @Shadow
    public abstract PacketFlow getReceiving();

    @Shadow
    public abstract boolean isMemoryConnection();

    @Inject(method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"))
    private void astrumhelper$packet(ChannelHandlerContext ctx, Packet<?> packet, CallbackInfo ci) {
        PacketListener l = packetListener;
        if (l == null || getReceiving() != PacketFlow.CLIENTBOUND || isMemoryConnection()) return;
        ConnectionWatch.packet(this, l.protocol().id());
    }

    @Inject(method = "exceptionCaught", at = @At("HEAD"))
    private void astrumhelper$error(ChannelHandlerContext ctx, Throwable t, CallbackInfo ci) {
        PacketListener l = packetListener;
        if (getReceiving() != PacketFlow.CLIENTBOUND || isMemoryConnection()) return;
        ConnectionWatch.failure(l == null ? "login" : l.protocol().id(), t);
    }

    @Inject(method = "send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;Z)V", at = @At("HEAD"))
    private void astrumhelper$send(Packet<?> packet, ChannelFutureListener listener, boolean flush, CallbackInfo ci) {
        if (packet instanceof ServerboundResourcePackPacket p) PackWatch.action(p.id(), p.action().name());
    }
}
