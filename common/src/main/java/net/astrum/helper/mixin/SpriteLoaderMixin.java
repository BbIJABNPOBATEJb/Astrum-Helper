package net.astrum.helper.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.astrum.helper.compat.AtlasFit;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import java.util.List;
import java.util.concurrent.Executor;

/** Сборка атласа: если не влезло в видеокарту — уменьшить крупные картинки и собрать ещё раз. */
@Mixin(SpriteLoader.class)
public abstract class SpriteLoaderMixin {

    @Shadow
    @Final
    private Identifier location;

    @Shadow
    @Final
    private int maxSupportedTextureSize;

    @WrapMethod(method = "stitch", require = 0)
    private SpriteLoader.Preparations astrumhelper$fit(List<SpriteContents> sprites, int mip, Executor executor,
                                                      Operation<SpriteLoader.Preparations> original) {
        net.astrum.helper.core.diag.Atlases.limit(maxSupportedTextureSize);
        if (Boolean.getBoolean("astrumhelper.noatlasfit")) return original.call(sprites, mip, executor);
        return AtlasFit.stitch(location, maxSupportedTextureSize, sprites, mip, executor, original);
    }
}
