package net.astrum.helper.render;

import net.astrum.helper.compat.Mc;
import lombok.experimental.UtilityClass;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;


@UtilityClass
public class Crisp {

    public final String[] FAMILIES = {"ui", "ui_bold"};
    public final float[] STEPS = steps();

    private float[] steps() {
        float[] out = new float[33 + 20 + 4];
        int n = 0;
        for (int i = 0; i <= 32; i++) out[n++] = 1f + i * 0.0625f;
        for (int i = 1; i <= 20; i++) out[n++] = 3f + i * 0.125f;
        for (int i = 1; i <= 4; i++) out[n++] = 5.5f + i * 0.5f;
        return out;
    }

    public String suffix(float step) {
        return "_x" + Math.round(step * 1000);
    }

    public int stepIndex(float deviceScale) {
        int best = 0;
        float bestErr = Float.MAX_VALUE;
        for (int i = 0; i < STEPS.length; i++) {
            float err = Math.abs(STEPS[i] - deviceScale);
            if (err < bestErr) {
                bestErr = err;
                best = i;
            }
        }
        return best;
    }

    public double guiScale() {
        return Minecraft.getInstance().getWindow().getGuiScale();
    }

    private Style variant(Style style, int step) {
        String font = Mc.fontId(style);
        if (font == null || !font.startsWith("astrumhelper:")) return null;
        String path = font.substring("astrumhelper:".length());
        boolean known = false;
        for (String f : FAMILIES) if (f.equals(path)) known = true;
        return known ? Mc.withFont(style, "astrumhelper:crisp/" + path + suffix(STEPS[step])) : null;
    }

    public FormattedCharSequence sequence(Component text, float poseScale) {
        FormattedCharSequence base = text.getVisualOrderText();
        int step = stepIndex((float) (poseScale * guiScale()));
        return sink -> {
            Style[] cache = new Style[2];
            return base.accept((i, style, cp) -> {
                if (style != cache[0]) {
                    cache[0] = style;
                    Style v = variant(style, step);
                    cache[1] = v == null ? style : v;
                }
                return sink.accept(i, cache[1], cp);
            });
        };
    }
}
