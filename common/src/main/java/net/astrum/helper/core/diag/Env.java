package net.astrum.helper.core.diag;

import net.astrum.helper.core.log.Sanitizer;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Снимок клиента, который даёт версионная часть мода: версии, моды, настройки, видеокарта, паки. */
public final class Env {

    public String minecraft = "";
    public int protocol;
    public String loader = "";
    public String helper = "";
    public net.astrum.helper.core.sys.Launcher.Info launcher = new net.astrum.helper.core.sys.Launcher.Info("неизвестен", "", "", "");
    public String cpu = "";
    public String gpu = "";
    public String gpuVersion = "";
    public Path gameDir;
    /** id → версия. */
    public final Map<String, String> mods = new LinkedHashMap<>();
    public List<String> modFiles = List.of();
    public java.nio.file.Path modsDir;
    /** Включённые паки сверху вниз. */
    public List<String> packs = List.of();
    public final Map<String, Object> options = new LinkedHashMap<>();
    public PackState pack = new PackState();
    /** Живая связь, если игрок на сервере: пинг, TPS, тишина. */
    public final Map<String, Object> live = new LinkedHashMap<>();
    public Sanitizer.Identity identity;
    public String account = "";
    public boolean test;
    private java.util.function.Supplier<Extras> source = Extras::new;
    private Extras extras;

    public void extras(java.util.function.Supplier<Extras> from) {
        source = from;
    }

    /** Подробности о паках и модах: первый вызов читает их (доли секунды), поэтому звать в фоне. */
    public synchronized Extras extras() {
        if (extras == null) {
            try {
                extras = source.get();
            } catch (Throwable t) {
                System.err.println("[AstrumHelper] паки и моды не прочитались: " + t);
                extras = new Extras();
            }
        }
        return extras;
    }

    /** Если уже прочитаны; иначе {@code null}. */
    public Extras extrasIfReady() {
        return extras;
    }
}
