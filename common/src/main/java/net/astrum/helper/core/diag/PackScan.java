package net.astrum.helper.core.diag;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Что меняют включённые ресурспаки: сколько каких файлов, какие из них важные (шейдеры, шрифты, атласы) и какие файлы
 * пака сервера они перекрывают. По этому видно, чей пак ломает HUD, откаты и предметы.
 */
public final class PackScan {

    public enum Group {
        SHADERS("шейдеры", true), POST("постэффекты", true), FONT("шрифты", true), ATLAS("атласы", true), GUI("интерфейс", false),
        ITEMS("предметы", false), LANG("тексты", false), OTHER("остальное", false);

        public final String title;
        /** Один такой файл может сломать вид всего интерфейса: показываем поимённо. */
        public final boolean important;

        Group(String title, boolean important) {
            this.title = title;
            this.important = important;
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private static final int MAX_FILES = 60;
    private static final int MAX_CONFLICTS = 40;

    /** Один включённый пак. */
    public static final class Pack {

        public final String id;
        public final String title;
        public final String source;
        public final boolean compatible;
        /** Стоит выше пака сервера: его файлы побеждают. */
        public final boolean above;
        public final Map<Group, Integer> files = new EnumMap<>(Group.class);
        public final List<String> important = new ArrayList<>();
        public final Map<Group, Integer> conflicts = new EnumMap<>(Group.class);
        public final List<String> conflictFiles = new ArrayList<>();

        public Pack(String id, String title, String source, boolean compatible, boolean above) {
            this.id = id;
            this.title = title;
            this.source = source;
            this.compatible = compatible;
            this.above = above;
        }

        /** @param inServer есть ли такой файл в паке сервера */
        public void file(String file, Predicate<String> inServer) {
            Group g = group(file);
            files.merge(g, 1, Integer::sum);
            if (g.important && important.size() < MAX_FILES) important.add(file);
            if (above && inServer.test(file)) {
                conflicts.merge(g, 1, Integer::sum);
                if (conflictFiles.size() < MAX_CONFLICTS) conflictFiles.add(file);
            }
        }

        public boolean touches(Group g) {
            return files.getOrDefault(g, 0) > 0;
        }

        public Map<String, Object> describe() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", id);
            if (!title.isBlank() && !title.equals(id)) m.put("title", title);
            m.put("source", source);
            if (!compatible) m.put("compatible", false);
            if (above) m.put("above_server", true);
            if (!files.isEmpty()) m.put("files", counts(files));
            if (!important.isEmpty()) m.put("important", important);
            if (!conflicts.isEmpty()) m.put("conflicts", counts(conflicts));
            if (!conflictFiles.isEmpty()) m.put("conflict_files", conflictFiles);
            return m;
        }
    }

    /** Сверху вниз, как в меню паков. */
    public final List<Pack> packs = new ArrayList<>();

    private static Map<String, Object> counts(Map<Group, Integer> m) {
        Map<String, Object> out = new LinkedHashMap<>();
        m.forEach((g, n) -> out.put(g.key(), n));
        return out;
    }

    public List<Map<String, Object>> describe() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Pack p : packs) out.add(p.describe());
        return out;
    }

    /** Паки игрока выше пака сервера, которые перекрывают его файлы. */
    public List<Pack> conflicting() {
        return packs.stream().filter(p -> !p.conflicts.isEmpty()).toList();
    }

    /** Паки игрока со своими шейдерами: рядом с шейдерами сервера они ломают текст и HUD чаще всего. */
    public List<Pack> shaderPacks() {
        return packs.stream().filter(p -> !p.source.equals("server") && p.touches(Group.SHADERS)).toList();
    }

    /** «шейдеры: 2, шрифты: 1» — словами. */
    public static String words(Map<Group, Integer> m) {
        StringBuilder sb = new StringBuilder();
        m.forEach((g, n) -> sb.append(sb.length() > 0 ? ", " : "").append(g.title).append(": ").append(n));
        return sb.toString();
    }

    /** Вид файла по его имени: {@code minecraft:shaders/core/text.vsh}. */
    public static Group group(String id) {
        int c = id.indexOf(':');
        String path = id.substring(c + 1);
        if (path.startsWith("shaders/")) return Group.SHADERS;
        if (path.startsWith("post_effect/")) return Group.POST;
        if (path.startsWith("font/") || path.startsWith("textures/font/")) return Group.FONT;
        if (path.startsWith("atlases/")) return Group.ATLAS;
        if (path.startsWith("textures/gui/")) return Group.GUI;
        if (path.startsWith("lang/") || path.startsWith("texts/")) return Group.LANG;
        if (path.startsWith("items/") || path.startsWith("models/item/") || path.startsWith("textures/item/") || path.startsWith("equipment/")
                || path.startsWith("textures/entity/equipment/")) return Group.ITEMS;
        return Group.OTHER;
    }
}
