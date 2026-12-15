package net.astrum.helper.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.MipmapStrategy;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/** Картинка спрайта и её настройки — чтобы собрать уменьшенную копию ({@link net.astrum.helper.compat.AtlasFit}). */
@Mixin(SpriteContents.class)
public interface SpriteContentsAccessor {

    @Accessor("originalImage")
    NativeImage astrumhelper$originalImage();

    @Accessor("additionalMetadata")
    List<MetadataSectionType.WithValue<?>> astrumhelper$additionalMetadata();

    @Accessor("mipmapStrategy")
    MipmapStrategy astrumhelper$mipmapStrategy();

    @Accessor("alphaCutoffBias")
    float astrumhelper$alphaCutoffBias();
}
