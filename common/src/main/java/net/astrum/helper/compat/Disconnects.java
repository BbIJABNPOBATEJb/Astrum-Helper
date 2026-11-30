package net.astrum.helper.compat;

import net.astrum.helper.Helper;
import net.astrum.helper.mc.ConnectionWatch;
import net.astrum.helper.mixin.DisconnectedScreenAccessor;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

/** Достаёт из экрана отключения причину: текст и ключ перевода (он не зависит от языка игры). */
public final class Disconnects {

    private Disconnects() {
    }

    /** Открывается новый экран: отключение — разбираем, главное меню или список серверов — игрок вышел сам. */
    public static void screen(Screen screen) {
        if (screen instanceof DisconnectedScreen d) {
            handle(d);
        } else if (screen instanceof TitleScreen || screen instanceof JoinMultiplayerScreen) {
            ConnectionWatch.left();
            Helper.onLeft();
        }
    }

    private static void handle(DisconnectedScreen screen) {
        Component reason = ((DisconnectedScreenAccessor) screen).astrumhelper$details().reason();
        ConnectionWatch.disconnected(screen, key(screen.getTitle()), key(reason), reason.getString());
    }

    private static String key(Component c) {
        if (!(c.getContents() instanceof TranslatableContents t)) return null;
        // «disconnect.genericReason» — обёртка; сама причина лежит внутри.
        if (t.getKey().equals("disconnect.genericReason")) {
            for (Object a : t.getArgs()) if (a instanceof Component x && x.getContents() instanceof TranslatableContents y) return y.getKey();
        }
        return t.getKey();
    }
}
