package net.astrum.helper.core.sys;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Каким лаунчером запущена игра и какой у игрока аккаунт. Токены входа не читаются вообще. */
public final class Launcher {

    /** @param name понятное имя, @param version версия лаунчера, если он её сообщает, @param parent программа, которая запустила игру */
    public record Info(String name, String version, String brand, String parent) {

        public Map<String, Object> map() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", name);
            m.put("version", version);
            m.put("brand", brand);
            m.put("parent", parent);
            return m;
        }
    }

    private static final String[][] MARKS = {
            // признак, имя
            {"prismlauncher", "Prism Launcher"}, {"polymc", "PolyMC"}, {"multimc", "MultiMC"},
            {"modrinth", "Modrinth App"}, {"theseus", "Modrinth App"}, {"curseforge", "CurseForge"}, {"lunar", "Lunar Client"},
            {"feather", "Feather"}, {"badlion", "Badlion"}, {"atlauncher", "ATLauncher"}, {"gdlauncher", "GDLauncher"}, {"sklauncher", "SKLauncher"},
            {"hmcl", "HMCL"}, {"pcl", "PCL2"}, {"xmcl", "X Minecraft Launcher"}, {"llauncher", "LLauncher"}, {"klauncher", "KLauncher"},
            {"tlauncher\\legacy", "Legacy Launcher"}, {"tlauncher/legacy", "Legacy Launcher"}, {"legacy launcher", "Legacy Launcher"}, {"legacylauncher", "Legacy Launcher"},
            {"tlauncher", "TLauncher"}, {"minecraft-launcher", "Официальный"}, {"minecraftlauncher", "Официальный"}, {"minecraft launcher", "Официальный"}};

    private Launcher() {
    }

    public static Info detect(Path gameDir) {
        String brand = System.getProperty("minecraft.launcher.brand", "");
        String version = System.getProperty("minecraft.launcher.version", "");
        String parent = parents();
        String dir = gameDir == null ? "" : gameDir.toAbsolutePath().toString();
        String name = "";
        // Лаунчеры семейства MultiMC подкладывают свой запускающий класс.
        if (has("org/prismlauncher/EntryPoint.class")) name = "Prism Launcher";
        else if (has("org/polymc/EntryPoint.class")) name = "PolyMC";
        else if (has("org/multimc/EntryPoint.class")) name = "MultiMC";
        if (name.isEmpty()) name = mark(parent);
        if (name.isEmpty() || name.equals("Официальный")) {
            String byDir = mark(dir);
            if (!byDir.isEmpty()) name = byDir;
        }
        if (name.isEmpty()) name = mark(brand);
        return new Info(name.isEmpty() ? "неизвестен" : name, cut(version), cut(brand), cut(parent));
    }

    private static boolean has(String resource) {
        return ClassLoader.getSystemResource(resource) != null;
    }

    private static String mark(String s) {
        String l = s.toLowerCase(Locale.ROOT);
        for (String[] m : MARKS) if (l.contains(m[0])) return m[1];
        return "";
    }

    /** Имена двух программ выше игры (без путей): у лаунчеров между ними бывает служебная java. */
    private static String parents() {
        StringBuilder sb = new StringBuilder();
        ProcessHandle p = ProcessHandle.current();
        for (int i = 0; i < 2; i++) {
            p = p.parent().orElse(null);
            if (p == null) break;
            String c = p.info().command().map(Software::base).orElse("");
            if (c.isEmpty()) continue;
            if (sb.length() > 0) sb.append(" < ");
            sb.append(c);
        }
        return sb.toString();
    }

    private static String cut(String s) {
        return s.length() > 60 ? s.substring(0, 60) : s;
    }

    /** license — лицензия, offline — без лицензии, other — сторонний вход (Ely.by и подобные). */
    public static String account(String nick, UUID uuid) {
        if (uuid == null || nick == null) return "unknown";
        UUID offline = UUID.nameUUIDFromBytes(("OfflinePlayer:" + nick).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        if (uuid.equals(offline)) return "offline";
        return uuid.version() == 4 ? "license" : "other";
    }
}
