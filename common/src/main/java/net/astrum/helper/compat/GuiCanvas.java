package net.astrum.helper.compat;

import net.astrum.helper.render.Canvas;
import net.minecraft.client.gui.Font;
//? if <26.1 {
import net.minecraft.client.gui.GuiGraphics;
//?} else {
/*import net.minecraft.client.gui.GuiGraphicsExtractor;
*///?}
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import org.joml.Matrix3x2f;

public final class GuiCanvas implements Canvas {

    //? if <26.1 {
    private final GuiGraphics g;

    public GuiCanvas(GuiGraphics g) {
        this(g, ((net.astrum.helper.mixin.GuiGraphicsAccessor) g).astrumhelper$state());
    }

    public GuiCanvas(GuiGraphics g, net.minecraft.client.gui.render.state.GuiRenderState state) {
        this.g = g;
        this.state = state;
    }

    private final net.minecraft.client.gui.render.state.GuiRenderState state;
    //?} else {
    /*private final GuiGraphicsExtractor g;

    public GuiCanvas(GuiGraphicsExtractor g) {
        this(g, ((net.astrum.helper.mixin.GuiGraphicsAccessor) g).astrumhelper$state());
    }

    public GuiCanvas(GuiGraphicsExtractor g, net.minecraft.client.renderer.state.gui.GuiRenderState state) {
        this.g = g;
        this.state = state;
    }

    private final net.minecraft.client.renderer.state.gui.GuiRenderState state;
    *///?}

    /** Свои области обрезки: стопка самой игры закрыта, а нашему составному элементу она нужна. */
    private final java.util.ArrayDeque<net.minecraft.client.gui.navigation.ScreenRectangle> scissors = new java.util.ArrayDeque<>();

    @Override
    public int width() {
        return g.guiWidth();
    }

    @Override
    public int height() {
        return g.guiHeight();
    }

    @Override
    public void front() {
        g.nextStratum();
    }

    @Override
    public void push() {
        g.pose().pushMatrix();
    }

    @Override
    public void pop() {
        g.pose().popMatrix();
    }

    @Override
    public void translate(float x, float y) {
        g.pose().translate(x, y);
    }

    @Override
    public void scale(float x, float y) {
        g.pose().scale(x, y);
    }

    @Override
    public void identity() {
        g.pose().identity();
    }

    @Override
    public void rotate(float radians) {
        g.pose().rotate(radians);
    }

    @Override
    public void shear(float x) {
        g.pose().mul(new Matrix3x2f(1, 0, x, 1, 0, 0));
    }

    @Override
    public void fill(int x1, int y1, int x2, int y2, int argb) {
        if (x2 <= x1 || y2 <= y1 || (argb >>> 24) == 0) return;
        boolean pushed = pixelSnap();
        g.fill(x1, y1, x2, y2, argb);
        if (pushed) g.pose().popMatrix();
    }

    @Override
    public void gradient(int x1, int y1, int x2, int y2, int top, int bottom) {
        if (x2 > x1 && y2 > y1) g.fillGradient(x1, y1, x2, y2, top, bottom);
    }

    @Override
    public void text(Font font, Component text, int x, int y, int argb, boolean shadow) {
        org.joml.Matrix3x2f m = g.pose();
        float ps = (float) Math.sqrt(Math.abs(m.determinant()));
        double gs = net.astrum.helper.render.Crisp.guiScale();
        float ox = (m.m00() * x + m.m10() * y + m.m20()), oy = (m.m01() * x + m.m11() * y + m.m21());
        float dx = (float) ((Math.round(ox * gs) - ox * gs) / gs), dy = (float) ((Math.round(oy * gs) - oy * gs) / gs);
        g.pose().pushMatrix();
        m.translateLocal(dx, dy);
        //? if <26.1 {
        g.drawString(font, net.astrum.helper.render.Crisp.sequence(text, ps), x, y, argb, shadow);
        //?} else {
        /*g.text(font, net.astrum.helper.render.Crisp.sequence(text, ps), x, y, argb, shadow);
        *///?}
        g.pose().popMatrix();
    }

    @Override
    public void sprite(String texture, int x, int y, int w, int h, int u, int v, int texW, int texH, int argb) {
        boolean pushed = pixelSnap();
        g.blit(RenderPipelines.GUI_TEXTURED, Mc.id(texture), x, y, u, v, w, h, texW, texH, argb);
        if (pushed) g.pose().popMatrix();
    }

    @Override
    public void guiSprite(String id, int x, int y, int w, int h, int argb) {
        boolean pushed = pixelSnap();
        g.blitSprite(RenderPipelines.GUI_TEXTURED, Mc.id(id), x, y, w, h, argb);
        if (pushed) g.pose().popMatrix();
    }

    @Override
    public void scissor(int x1, int y1, int x2, int y2) {
        g.enableScissor(x1, y1, x2, y2);
        net.minecraft.client.gui.navigation.ScreenRectangle r = new net.minecraft.client.gui.navigation.ScreenRectangle(x1, y1, x2 - x1, y2 - y1).transformAxisAligned(g.pose());
        if (!scissors.isEmpty()) {
            net.minecraft.client.gui.navigation.ScreenRectangle both = scissors.peek().intersection(r);
            r = both == null ? net.minecraft.client.gui.navigation.ScreenRectangle.empty() : both;
        }
        scissors.push(r);
    }

    @Override
    public void endScissor() {
        g.disableScissor();
        scissors.poll();
    }

    @Override
    public void quads(int[] data, int n, int w, int h) {
        if (n == 0) return;
        Quads q = new Quads(java.util.Arrays.copyOf(data, n * 5), new Matrix3x2f(g.pose()), scissors.peek(), w, h);
        //? if <26.1 {
        state.submitGuiElement(q);
        //?} else {
        /*state.addGuiElement(q);
        *///?}
    }

    @Override
    public float poseScale() {
        return (float) Math.sqrt(Math.abs(g.pose().determinant()));
    }

    private boolean pixelSnap() {
        org.joml.Matrix3x2f m = g.pose();
        if (Math.abs(m.m01()) > 1e-5f || Math.abs(m.m10()) > 1e-5f) return false;
        double gs = net.astrum.helper.render.Crisp.guiScale();
        double sx = m.m00() * gs, sy = m.m11() * gs;
        if (Math.abs(sx - Math.rint(sx)) > 1e-3 || Math.abs(sy - Math.rint(sy)) > 1e-3 || Math.rint(sx) < 1 || Math.rint(sy) < 1) return false;
        double tx = m.m20() * gs, ty = m.m21() * gs;
        float dx = (float) ((Math.rint(tx) - tx) / gs), dy = (float) ((Math.rint(ty) - ty) / gs);
        if (Math.abs(dx) < 1e-6f && Math.abs(dy) < 1e-6f) return false;
        g.pose().pushMatrix();
        m.translateLocal(dx, dy);
        return true;
    }

    /** Весь график — один элемент интерфейса: сотни отдельных прямоугольников игра раскладывает по слоям слишком долго. */
    private record Quads(int[] data, Matrix3x2f pose, net.minecraft.client.gui.navigation.ScreenRectangle scissorArea,
                         net.minecraft.client.gui.navigation.ScreenRectangle bounds)
            //? if <26.1 {
            implements net.minecraft.client.gui.render.state.GuiElementRenderState {
            //?} else {
            /*implements net.minecraft.client.renderer.state.gui.GuiElementRenderState {
            *///?}

        Quads(int[] data, Matrix3x2f pose, net.minecraft.client.gui.navigation.ScreenRectangle scissor, int w, int h) {
            this(data, pose, scissor, area(pose, scissor, w, h));
        }

        private static net.minecraft.client.gui.navigation.ScreenRectangle area(Matrix3x2f pose, net.minecraft.client.gui.navigation.ScreenRectangle scissor, int w, int h) {
            net.minecraft.client.gui.navigation.ScreenRectangle r = new net.minecraft.client.gui.navigation.ScreenRectangle(0, 0, w, h).transformMaxBounds(pose);
            return scissor == null ? r : scissor.intersection(r);
        }

        //? if >=26.3 {
        /*@Override
        public com.mojang.renderpearl.api.pipeline.RenderPipeline pipeline() {
            return RenderPipelines.GUI;
        }
        *///?} else {
        @Override
        public com.mojang.blaze3d.pipeline.RenderPipeline pipeline() {
            return RenderPipelines.GUI;
        }
        //?}

        @Override
        public net.minecraft.client.gui.render.TextureSetup textureSetup() {
            return net.minecraft.client.gui.render.TextureSetup.noTexture();
        }

        @Override
        public void buildVertices(com.mojang.blaze3d.vertex.VertexConsumer v) {
            for (int i = 0; i < data.length; i += 5) {
                int x0 = data[i], y0 = data[i + 1], x1 = data[i + 2], y1 = data[i + 3], c = data[i + 4];
                v.addVertexWith2DPose(pose, x0, y0).setColor(c);
                v.addVertexWith2DPose(pose, x0, y1).setColor(c);
                v.addVertexWith2DPose(pose, x1, y1).setColor(c);
                v.addVertexWith2DPose(pose, x1, y0).setColor(c);
            }
        }
    }
}
