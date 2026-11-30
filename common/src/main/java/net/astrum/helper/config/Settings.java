package net.astrum.helper.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashSet;
import java.util.Set;

/** Настройки мода: {@code config/astrumhelper/settings.json}. */
public class Settings {

    /** Когда отправлять отчёт: спросить, сразу, никогда. */
    public enum ReportMode implements Labeled {
        ASK("Спрашивать"), AUTO("Сразу"), OFF("Никогда");

        private final String label;

        ReportMode(String label) {
            this.label = label;
        }

        @Override
        public String label() {
            return label;
        }
    }

    public static class Helper {
        public boolean notices = true;
        public boolean connection = true;
        public boolean pack = true;
        public boolean crash = true;
        public boolean mods = true;
        public boolean lag = true;
        /** Правила базы, про которые игрок просил больше не напоминать. */
        public Set<String> hiddenIssues = new LinkedHashSet<>();
        public boolean sounds = true;
        public float volume = 0.5f;
    }

    public static class Reports {
        public ReportMode mode = ReportMode.ASK;
        /** Полный (не анонимный) отчёт: игрок включает сам, выбор запоминается. */
        public boolean full;
        /** Сообщать серверу Astrum, что мод установлен (версия мода и вид отчётов). */
        public boolean hello = true;
        /** Версия мода, чьё приветствие в этой сборке не отправилось: не пробуем снова, пока мод не обновят. */
        public String helloBroken = "";
        /** Игрок уже видел, что такое отчёты и что в них. */
        public boolean explained;
    }

    public Helper helper = new Helper();
    public Reports reports = new Reports();
    public HudConfig hud = HudPresets.create("card");
    public int version = 1;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Settings current = new Settings();
    private static Path dir;

    public static Settings get() {
        return current;
    }

    public static Path dir() {
        return dir;
    }

    public static void init(Path configDir) {
        dir = configDir.resolve("astrumhelper");
        load();
    }

    private static Path file() {
        return dir.resolve("settings.json");
    }

    public static void load() {
        Path f = file();
        if (!Files.exists(f)) return;
        try {
            Settings s = GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8), Settings.class);
            if (s != null) current = s.fix();
        } catch (Exception e) {
            System.err.println("[AstrumHelper] настройки не читаются, беру обычные: " + e);
        }
    }

    public static synchronized void save() {
        try {
            Files.createDirectories(dir);
            Path tmp = dir.resolve("settings.json.tmp");
            Files.writeString(tmp, GSON.toJson(current), StandardCharsets.UTF_8);
            Files.move(tmp, file(), StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            System.err.println("[AstrumHelper] настройки не сохранились: " + e);
        }
    }

    private Settings fix() {
        Settings d = new Settings();
        if (helper == null) helper = d.helper;
        if (helper.hiddenIssues == null) helper.hiddenIssues = new LinkedHashSet<>();
        if (reports == null) reports = d.reports;
        if (reports.mode == null) reports.mode = ReportMode.ASK;
        if (hud == null) hud = d.hud;
        hud.fix();
        return this;
    }

    public static String toJson(Object o) {
        return GSON.toJson(o);
    }

    public static HudConfig hudFromJson(String json) {
        HudConfig h = GSON.fromJson(json, HudConfig.class);
        h.fix();
        return h;
    }
}
