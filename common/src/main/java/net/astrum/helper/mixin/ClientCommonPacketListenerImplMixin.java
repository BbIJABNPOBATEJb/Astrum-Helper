package net.astrum.helper.mixin;

import net.astrum.helper.mc.PackWatch;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.protocol.common.ClientboundResourcePackPopPacket;
import net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientCommonPacketListenerImpl.class)
public abstract class ClientCommonPacketListenerImplMixin {

    @Shadow
    @Final
    protected Minecraft minecraft;

    @Shadow
    @Final
    protected ServerData serverData;

    @Inject(method = "handleResourcePackPush", at = @At("HEAD"))
    private void astrumhelper$push(ClientboundResourcePackPushPacket p, CallbackInfo ci) {
        // Пакет приходит дважды: сначала в сетевом потоке, потом в потоке игры.
        if (!minecraft.isSameThread()) return;
        String setting = serverData == null ? "prompt" : switch (serverData.getResourcePackStatus()) {
            case ENABLED -> "enabled";
            case DISABLED -> "disabled";
            case PROMPT -> "prompt";
        };
        PackWatch.pushed(p.id(), p.url(), p.hash(), p.required(), setting);
    }

    @Inject(method = "handleResourcePackPop", at = @At("HEAD"))
    private void astrumhelper$pop(ClientboundResourcePackPopPacket p, CallbackInfo ci) {
        if (minecraft.isSameThread()) PackWatch.popped(p.id().orElse(null));
    }
}
