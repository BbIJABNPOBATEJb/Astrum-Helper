package net.astrum.helper.compat;

import net.astrum.helper.Helper;
import net.astrum.helper.hud.Hud;
import net.astrum.helper.ui.Notices;
import net.minecraft.client.Minecraft;
//? if >=26.1 {
/*import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
*///?} else {
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.render.state.GuiRenderState;
//?}
import net.minecraft.client.gui.screens.Screen;

/** HUD и уведомления поверх всего: мира, меню, инвентаря, загрузки. */
public final class Overlay {

    private static boolean broken;

    private Overlay() {
    }

    public static void render(Minecraft mc, GuiRenderState state) {
        if (broken || !mc.isGameLoadFinished()) return;
        try {
            double mx = mc.mouseHandler.getScaledXPos(mc.getWindow()), my = mc.mouseHandler.getScaledYPos(mc.getWindow());
            //? if >=26.1 {
            /*GuiGraphicsExtractor g = new GuiGraphicsExtractor(mc, state, (int) mx, (int) my);
            *///?} else {
            GuiGraphics g = new GuiGraphics(mc, state, (int) mx, (int) my);
            //?}
            g.nextStratum();
            GuiCanvas c = new GuiCanvas(g, state);
            Screen screen = Helper.platform().screen();
            // На своих экранах HUD не нужен: он закрыл бы текст (в настройках есть предпросмотр).
            if (!(screen instanceof HelperScreen)) Hud.renderOverlay(c, screen != null || mc.level == null);
            Notices.render(c, screen != null && !mc.mouseHandler.isMouseGrabbed(), mx, my);
        } catch (Throwable t) {
            // Ошибка нашего интерфейса не должна мешать игре.
            broken = true;
            System.err.println("[AstrumHelper] интерфейс выключен из-за ошибки");
            t.printStackTrace();
        }
    }
}
