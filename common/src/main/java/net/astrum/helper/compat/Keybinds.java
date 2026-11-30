package net.astrum.helper.compat;

import com.mojang.blaze3d.platform.InputConstants;
import net.astrum.helper.Helper;
import net.astrum.helper.hud.Hud;
import net.astrum.helper.ui.Notices;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.input.KeyEvent;

/**
 * Клавиши мода. Срабатывают всегда и везде, как F3: до экранов и чата. Единственное исключение —
 * печатные клавиши, пока открыт экран: они нужны для набора текста.
 */
public final class Keybinds {

    private static KeyMapping hud;
    private static KeyMapping helper;
    private static KeyMapping[] all;

    private Keybinds() {
    }

    public static KeyMapping[] mappings() {
        if (all == null) {
            KeyMapping.Category category = KeyMapping.Category.register(Mc.id(Helper.ID + ":main"));
            hud = new KeyMapping("key.astrumhelper.hud", InputConstants.KEY_F6, category);
            helper = new KeyMapping("key.astrumhelper.helper", InputConstants.KEY_F12, category);
            all = new KeyMapping[]{hud, helper};
        }
        return all;
    }

    public static String hudName() {
        return hud == null ? "F6" : hud.getTranslatedKeyMessage().getString();
    }

    public static String helperName() {
        return helper == null ? "F12" : helper.getTranslatedKeyMessage().getString();
    }

    /** Нажатие клавиши раньше всех остальных; {@code true} — обработано. */
    public static boolean press(KeyEvent e) {
        if (all == null) return false;
        Minecraft mc = Minecraft.getInstance();
        Screen s = Helper.platform().screen();
        if (s instanceof KeyBindsScreen k && k.selectedKey != null) return false;
        // F3 + F6 — экран отладки самой игры.
        //? if >=26.3 {
        /*if (InputConstants.isKeyDown(InputConstants.KEY_F3)) return false;
        *///?} else {
        if (InputConstants.isKeyDown(mc.getWindow(), InputConstants.KEY_F3)) return false;
        //?}
        if (s != null && printable(e.key())) return false;
        if (s instanceof HelperScreen h && h.page().typing()) return false;
        if (hud.matches(e)) {
            Hud.toggle();
            return true;
        }
        if (helper.matches(e)) {
            helperKey();
            return true;
        }
        return false;
    }

    /** Клавиша, которой набирают текст: на открытом экране её не трогаем. */
    private static boolean printable(int key) {
        //? if >=26.3 {
        /*return key >= 4 && key <= 39 || key >= 44 && key <= 56 || key >= 84 && key <= 99;
        *///?} else {
        return key >= 32 && key < 256;
        //?}
    }

    private static void helperKey() {
        if (Notices.accept()) return;
        Screen s = Helper.platform().screen();
        // Эти экраны сами ведут подключение: закрыть их на полпути — значит подвесить вход.
        if (s instanceof net.minecraft.client.gui.screens.ConnectScreen || s instanceof net.minecraft.client.gui.screens.LevelLoadingScreen
                || s instanceof net.minecraft.client.gui.screens.ProgressScreen) return;
        if (s instanceof HelperScreen h) {
            h.onClose();
            return;
        }
        Helper.platform().setScreen(Screens.settings(s));
    }
}
