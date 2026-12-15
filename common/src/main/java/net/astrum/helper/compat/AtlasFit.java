package net.astrum.helper.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.platform.NativeImage;
import net.astrum.helper.core.diag.Atlases;
import net.astrum.helper.core.diag.Shrink;
import net.astrum.helper.mixin.SpriteContentsAccessor;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.StitcherException;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;

/**
 * Атлас не влез в предел видеокарты — уменьшаем крупные картинки и собираем ещё раз, вместо того чтобы терять пак целиком.
 * <p>
 * Игра без этого бросает «Unable to fit … Maybe try a lower resolution resourcepack?», и серверный пак не включается
 * (так бывает на встроенной графике Intel: она принимает текстуры не больше 4096). Уменьшаем только неподвижные
 * картинки без особых настроек (у элементов интерфейса бывают рамки в пикселях): сначала самые крупные, потом мельче,
 * пока атлас не соберётся. Модели и интерфейс берут картинку по долям атласа, поэтому уменьшенная рисуется на том же
 * месте, только менее чётко.
 */
public final class AtlasFit {

    private static final int MIN_CAP = 16;

    private AtlasFit() {
    }

    public static SpriteLoader.Preparations stitch(Identifier atlas, int maxSize, List<SpriteContents> sprites, int mip, Executor executor,
                                                   Operation<SpriteLoader.Preparations> original) {
        RuntimeException last;
        try {
            SpriteLoader.Preparations p = original.call(sprites, mip, executor);
            Atlases.stitched(atlas.toString(), p.width(), p.height(), sprites.size(), maxSize, 0, 0);
            return p;
        } catch (RuntimeException e) {
            if (!tooBig(e)) throw e;
            last = e;
        }
        int largest = 0;
        for (SpriteContents s : sprites) if (shrinkable(s)) largest = Math.max(largest, Math.max(s.width(), s.height()));
        System.out.println("[AstrumHelper] атлас " + atlas + " не влез в " + maxSize + "×" + maxSize + ", уменьшаю картинки (самая большая " + largest + ")");
        for (int cap = Integer.highestOneBit(Math.max(largest - 1, 1)); cap >= MIN_CAP; cap >>= 1) {
            List<SpriteContents> list = new ArrayList<>(sprites.size());
            List<SpriteContents> made = new ArrayList<>();
            List<SpriteContents> replaced = new ArrayList<>();
            try {
                for (SpriteContents s : sprites) {
                    SpriteContents small = shrinkable(s) && Math.max(s.width(), s.height()) > cap ? shrink(s, cap) : null;
                    if (small == null) {
                        list.add(s);
                    } else {
                        list.add(small);
                        made.add(small);
                        replaced.add(s);
                    }
                }
                SpriteLoader.Preparations p = original.call(list, mip, executor);
                // Исходные картинки больше никому не нужны: в атласе стоят уменьшенные.
                replaced.forEach(SpriteContents::close);
                Atlases.stitched(atlas.toString(), p.width(), p.height(), list.size(), maxSize, cap, made.size());
                System.out.println("[AstrumHelper] атлас " + atlas + " собран: " + p.width() + "×" + p.height() + ", уменьшено " + made.size() + " картинок до " + cap);
                return p;
            } catch (RuntimeException e) {
                made.forEach(SpriteContents::close);
                if (!tooBig(e)) throw e;
                last = e;
            }
        }
        Atlases.failed(atlas.toString(), maxSize);
        throw last;
    }

    /** Ошибка — «не влезло в атлас» (игра заворачивает её в отчёт о сбое). */
    static boolean tooBig(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (t instanceof StitcherException) return true;
        }
        return false;
    }

    private static boolean shrinkable(SpriteContents s) {
        SpriteContentsAccessor a = (SpriteContentsAccessor) s;
        return !s.isAnimated() && a.astrumhelper$additionalMetadata().isEmpty() && a.astrumhelper$originalImage() != null
                && a.astrumhelper$originalImage().format() == NativeImage.Format.RGBA && !s.name().equals(MissingTextureAtlasSprite.getLocation());
    }

    private static SpriteContents shrink(SpriteContents s, int cap) {
        SpriteContentsAccessor a = (SpriteContentsAccessor) s;
        NativeImage src = a.astrumhelper$originalImage();
        int f = Shrink.factor(s.width(), s.height(), cap);
        if (f == 1) return null;
        int w = Math.max(1, s.width() / f), h = Math.max(1, s.height() / f);
        NativeImage out = new NativeImage(w, h, false);
        Shrink.Pixels px = src::getPixel;
        int sw = Math.min(s.width(), src.getWidth()), sh = Math.min(s.height(), src.getHeight());
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) out.setPixel(x, y, Shrink.pixel(px, sw, sh, x, y, f));
        }
        TextureMetadataSection meta = new TextureMetadataSection(false, false, a.astrumhelper$mipmapStrategy(), a.astrumhelper$alphaCutoffBias());
        return new SpriteContents(s.name(), new FrameSize(w, h), out, Optional.empty(), List.of(), Optional.of(meta));
    }
}
