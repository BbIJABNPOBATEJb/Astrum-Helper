package net.astrum.helper.compat;

import net.astrum.helper.core.diag.Diagnosis;
import net.astrum.helper.ui.DiagPage;
import net.astrum.helper.ui.ReportPage;
import net.astrum.helper.ui.SettingsPage;
import net.minecraft.client.gui.screens.Screen;

/** Создание экранов мода. */
public final class Screens {

    private Screens() {
    }

    private static Screen parent(Screen s) {
        // «Проверить снова» не должно складывать окна стопкой.
        Screen p = s;
        while (p instanceof HelperScreen h && h.page() instanceof DiagPage) p = h.parent();
        return p;
    }

    public static Screen diagnosis(Screen parent, Diagnosis d) {
        Screen p = parent(parent != null ? parent : net.astrum.helper.Helper.platform().screen());
        HelperScreen s = new HelperScreen(p);
        s.page(new DiagPage(d, s::onClose));
        return s;
    }

    public static Screen report(Screen parent, Diagnosis d) {
        HelperScreen s = new HelperScreen(parent);
        s.page(new ReportPage(d, s::onClose));
        return s;
    }

    public static Screen settings(Screen parent) {
        HelperScreen s = new HelperScreen(parent);
        s.page(new SettingsPage(s::onClose));
        return s;
    }
}
