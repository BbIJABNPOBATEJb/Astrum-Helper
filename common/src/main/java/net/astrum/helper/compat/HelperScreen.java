package net.astrum.helper.compat;

import net.astrum.helper.Helper;
import net.astrum.helper.ui.Page;
import net.astrum.helper.ui.Sounds;
import net.minecraft.client.gui.screens.Screen;
//? if >=26.1 {
/*import net.minecraft.client.gui.GuiGraphicsExtractor;
*///?} else {
import net.minecraft.client.gui.GuiGraphics;
//?}
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

/** Экран игры, который показывает {@link Page}. */
public class HelperScreen extends Screen {

    private final Screen parent;
    private Page page;
    private boolean opened;

    public HelperScreen(Screen parent) {
        super(Mc.literal("Astrum Helper"));
        this.parent = parent;
    }

    public void page(Page p) {
        page = p;
    }

    public Page page() {
        return page;
    }

    public Screen parent() {
        return parent;
    }

    @Override
    protected void init() {
        page.resize(width, height);
        if (opened) return;
        opened = true;
        Sounds.play("open");
    }

    //? if >=26.1 {
    /*@Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        page.render(new GuiCanvas(g), mouseX, mouseY);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        if (minecraft.level == null) g.fillGradient(0, 0, width, height, 0xFF101218, 0xFF07080B);
    }
    *///?} else {
    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        page.render(new GuiCanvas(g), mouseX, mouseY);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (minecraft.level == null) g.fillGradient(0, 0, width, height, 0xFF101218, 0xFF07080B);
    }
    //?}

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
        return page.mouseDown(e.x(), e.y(), e.button(), e.hasShiftDown());
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        return page.mouseUp(e.x(), e.y(), e.button());
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        return page.mouseDrag(e.x(), e.y());
    }

    @Override
    public boolean mouseScrolled(double x, double y, double h, double v) {
        return page.scroll(x, y, v);
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        return page.key(e.key(), e.hasControlDown(), e.hasShiftDown()) || super.keyPressed(e);
    }

    @Override
    public boolean charTyped(CharacterEvent e) {
        return page.chr(e.codepoint()) || super.charTyped(e);
    }

    @Override
    public void removed() {
        page.closed();
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        Sounds.play("close");
        Helper.platform().setScreen(parent);
    }
}
