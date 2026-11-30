package net.astrum.helper.render;

import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

public interface Canvas {

    int width();

    int height();

    void push();

    void pop();

    void translate(float x, float y);

    void scale(float x, float y);

    void rotate(float radians);

    void shear(float x);

    void fill(int x1, int y1, int x2, int y2, int argb);

    void gradient(int x1, int y1, int x2, int y2, int top, int bottom);

    void text(Font font, Component text, int x, int y, int argb, boolean shadow);

    void sprite(String texture, int x, int y, int w, int h, int u, int v, int texW, int texH, int argb);

    void scissor(int x1, int y1, int x2, int y2);

    void endScissor();

    /** Много прямоугольников одним элементом: по пять чисел x0, y0, x1, y1, цвет; {@code n} — сколько прямоугольников. */
    void quads(int[] data, int n, int w, int h);

    /** Текущее увеличение рисунка. */
    float poseScale();

    void identity();

    void front();

    void guiSprite(String id, int x, int y, int w, int h, int argb);

    default void scale(float s) {
        scale(s, s);
    }
}
