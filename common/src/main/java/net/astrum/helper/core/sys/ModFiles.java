package net.astrum.helper.core.sys;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Файлы из папки mods: имя, id и версия мода, размер и дата установки. Только для полного отчёта. */
public final class ModFiles {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());

    private ModFiles() {
    }

    public static List<Map<String, Object>> list(Path mods) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Path p : files(mods)) {
            String n = p.getFileName().toString();
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("file", n);
            boolean enabled = n.endsWith(".jar");
            if (!enabled) m.put("enabled", false);
            stamp(p, m);
            meta(p, m);
            out.add(m);
        }
        return out;
    }

    /** Паки из папки resourcepacks: имя, размер, дата. */
    public static List<Map<String, Object>> packs(Path dir) {
        List<Map<String, Object>> out = new ArrayList<>();
        if (!Files.isDirectory(dir)) return out;
        try (Stream<Path> s = Files.list(dir)) {
            for (Path p : s.sorted().limit(120).toList()) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("file", p.getFileName().toString() + (Files.isDirectory(p) ? "/" : ""));
                stamp(p, m);
                out.add(m);
            }
        } catch (IOException ignored) {
        }
        return out;
    }

    private static List<Path> files(Path mods) {
        if (!Files.isDirectory(mods)) return List.of();
        try (Stream<Path> s = Files.list(mods)) {
            return s.filter(p -> {
                String n = p.getFileName().toString();
                return n.endsWith(".jar") || n.endsWith(".jar.disabled") || n.endsWith(".zip");
            }).sorted().limit(500).toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    private static void stamp(Path p, Map<String, Object> m) {
        try {
            BasicFileAttributes a = Files.readAttributes(p, BasicFileAttributes.class);
            if (!a.isDirectory()) m.put("size", a.size());
            m.put("installed", DATE.format(a.creationTime().toInstant()));
            if (Math.abs(a.lastModifiedTime().toMillis() - a.creationTime().toMillis()) > 60_000) m.put("modified", DATE.format(a.lastModifiedTime().toInstant()));
        } catch (IOException ignored) {
        }
    }

    private static void meta(Path p, Map<String, Object> m) {
        try (ZipFile z = new ZipFile(p.toFile())) {
            ZipEntry e = z.getEntry("fabric.mod.json");
            if (e == null) {
                m.put("loader", z.getEntry("META-INF/neoforge.mods.toml") != null ? "neoforge" : z.getEntry("META-INF/mods.toml") != null ? "forge" : "нет fabric.mod.json");
                return;
            }
            JsonObject o;
            try (InputStream in = z.getInputStream(e)) {
                o = JsonParser.parseString(new String(in.readNBytes(1 << 18), StandardCharsets.UTF_8)).getAsJsonObject();
            }
            text(o, "id", m);
            text(o, "name", m);
            text(o, "version", m);
            JsonElement d = o.get("depends");
            if (d != null && d.isJsonObject() && d.getAsJsonObject().has("minecraft")) m.put("for", cut(plain(d.getAsJsonObject().get("minecraft"))));
        } catch (Exception ex) {
            m.put("broken", ex.getClass().getSimpleName());
        }
    }

    private static void text(JsonObject o, String k, Map<String, Object> m) {
        if (o.has(k) && o.get(k).isJsonPrimitive()) m.put(k, cut(o.get(k).getAsString()));
    }

    private static String plain(JsonElement e) {
        if (e.isJsonArray()) {
            JsonArray a = e.getAsJsonArray();
            StringBuilder sb = new StringBuilder();
            for (JsonElement x : a) sb.append(sb.length() > 0 ? " | " : "").append(x.getAsString());
            return sb.toString();
        }
        return e.isJsonPrimitive() ? e.getAsString() : "";
    }

    private static String cut(String s) {
        return s.length() > 80 ? s.substring(0, 80) : s;
    }
}
