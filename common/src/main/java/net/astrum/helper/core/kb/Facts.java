package net.astrum.helper.core.kb;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Всё, что известно о клиенте и сбое, — по этим фактам срабатывают правила базы. */
public final class Facts {

    /** id мода → версия. */
    public final Map<String, String> mods = new LinkedHashMap<>();
    /** Имена файлов из папки mods (включая выключенные — с хвостом .disabled). */
    public final List<String> files = new ArrayList<>();
    /** Простые факты: mc, os, java, gpu, kind, reason, pack, launcher, option.* … */
    public final Map<String, String> values = new HashMap<>();
    /** Найденные программы (zapret, vpn…). */
    public final List<String> software = new ArrayList<>();
    /** Включённые наборы ресурсов. */
    public final List<String> packs = new ArrayList<>();
    /** Результаты проверок: id → статус. */
    public final Map<String, String> checks = new HashMap<>();
    /** Последние строки лога. */
    public final List<String> log = new ArrayList<>();

    public Facts put(String key, Object value) {
        if (value != null) values.put(key, String.valueOf(value));
        return this;
    }

    public String value(String key) {
        return values.getOrDefault(key, "");
    }

    public boolean mod(String id) {
        return mods.containsKey(id.toLowerCase(Locale.ROOT));
    }
}
