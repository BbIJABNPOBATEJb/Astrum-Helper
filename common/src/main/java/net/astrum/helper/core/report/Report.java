package net.astrum.helper.core.report;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.astrum.helper.core.diag.Check;
import net.astrum.helper.core.diag.Diagnosis;
import net.astrum.helper.core.diag.Env;
import net.astrum.helper.core.diag.Finding;
import net.astrum.helper.core.diag.PackState;
import net.astrum.helper.core.diag.Problem;
import net.astrum.helper.core.kb.Kb;
import net.astrum.helper.core.log.LogExcerpt;
import net.astrum.helper.core.log.Sanitizer;
import net.astrum.helper.core.log.Stacks;
import net.astrum.helper.core.sys.GameOptions;
import net.astrum.helper.core.sys.ModFiles;
import net.astrum.helper.core.sys.Sys;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Собирает отчёт: обычный — анонимный, полный — только если игрок сам включил. Каждая строка проходит через {@link Sanitizer}. */
public final class Report {

    public static final int SCHEMA = 1;
    /** Случайная метка запуска игры: связывает отчёты одного запуска, после перезапуска меняется. */
    private static final String SESSION = UUID.randomUUID().toString().substring(0, 8);
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final Gson PRETTY = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();

    private Report() {
    }

    public static String pretty(JsonObject o) {
        return PRETTY.toJson(o);
    }

    /** @param full игрок включил «полную информацию»: добавляются ник, UUID, лаунчер, файлы модов и подробный лог */
    public static JsonObject build(Diagnosis d, String code, boolean manual, String note, boolean full) {
        Env env = d.env;
        Problem p = d.problem;
        Kb kb = Kb.get();
        Sanitizer.Identity id = env.identity;
        // В полном отчёте свой ник в логе не прячем; чужие ники, пути, пароли и чужие адреса прячем всегда.
        Sanitizer s = new Sanitizer(full ? new Sanitizer.Identity(null, null, id.osUser(), id.hostName(), id.gameDir(), id.homeDir(), id.otherPlayers()) : id,
                kb::hostAllowed, kb::ipAllowed);
        JsonObject o = new JsonObject();
        o.addProperty("schema", SCHEMA);
        o.addProperty("code", code);
        o.addProperty("session", SESSION);
        // Время с точностью до минуты: точнее для разбора не нужно.
        o.addProperty("time", p.time / 60_000 * 60_000);
        o.addProperty("trigger", manual ? "manual" : "auto");
        if (env.test) o.addProperty("test", true);
        if (full) {
            o.addProperty("full", true);
            JsonObject who = new JsonObject();
            who.addProperty("nick", id.nick());
            who.addProperty("uuid", id.uuid());
            who.addProperty("account", env.account);
            who.addProperty("ip", "добавит приёмник: адрес, с которого придёт отчёт");
            o.add("identity", who);
        }

        JsonObject pr = new JsonObject();
        pr.addProperty("kind", p.kind.id());
        pr.addProperty("category", p.kind.category.name().toLowerCase(Locale.ROOT));
        pr.addProperty("phase", p.phase);
        pr.addProperty("reason", s.clean(cut(p.reason, 600)));
        if (!p.reasonKey.isEmpty()) pr.addProperty("reason_key", p.reasonKey);
        if (p.host != null && kb.astrum(p.host)) pr.addProperty("host", kb.hostAllowed(p.host) || kb.ipAllowed(Kb.normalize(p.host)) ? Kb.normalize(p.host) : "<стенд>");
        pr.addProperty("port", p.port);
        if (p.onlineMs > 0) pr.addProperty("online_s", p.onlineMs / 1000);
        if (p.issueId != null) pr.addProperty("issue", p.issueId);
        if (p.error != null) pr.add("error", lines(s, Stacks.lines(p.error, 18)));
        if (!p.details.isEmpty()) pr.add("details", tree(s, p.details, 0));
        o.add("problem", pr);

        JsonArray fs = new JsonArray();
        for (Finding f : d.findings()) {
            JsonObject x = new JsonObject();
            x.addProperty("id", f.id);
            x.addProperty("weight", f.weight);
            fs.add(x);
        }
        o.add("findings", fs);
        if (note != null && !note.isBlank()) o.addProperty("note", s.clean(cut(note, 500)));

        JsonObject cs = new JsonObject();
        for (Check c : d.checks()) {
            JsonObject x = new JsonObject();
            x.addProperty("status", c.status().name().toLowerCase(Locale.ROOT));
            x.addProperty("ms", c.ms());
            x.addProperty("text", s.clean(c.summary()));
            Map<String, Object> data = c.data();
            if (!data.isEmpty()) x.add("data", tree(s, data, 0));
            cs.add(c.id, x);
        }
        o.add("checks", cs);

        JsonObject e = new JsonObject();
        e.addProperty("minecraft", env.minecraft);
        e.addProperty("loader", env.loader);
        e.addProperty("helper", env.helper);
        e.addProperty("kb", kb.revision());
        e.addProperty("launcher", s.clean(env.launcher.name()));
        e.addProperty("java", version(s, Sys.java()));
        e.add("jvm", lines(s, Sys.jvmFlags()));
        e.addProperty("os", s.clean(Sys.os()));
        e.addProperty("cpu", s.clean(env.cpu));
        e.addProperty("threads", Runtime.getRuntime().availableProcessors());
        long ram = Sys.memory().physTotal();
        if (ram > 0) e.addProperty("ram_gb", Math.round(ram / 1073741824.0));
        e.addProperty("gpu", s.clean(env.gpu));
        e.addProperty("gpu_version", s.clean(env.gpuVersion));
        Map<String, Object> textures = net.astrum.helper.core.diag.Atlases.describe();
        if (!textures.isEmpty()) e.add("textures", tree(s, textures, 0));
        e.add("options", tree(s, env.options, 0));
        Map<String, Object> settings = GameOptions.settings(env.gameDir);
        settings.putAll(GameOptions.modGraphics(env.gameDir));
        e.add("settings", tree(s, settings, 0));
        o.add("env", e);

        if (!env.live.isEmpty()) o.add("live", tree(s, env.live, 0));
        o.add("pack", pack(s, env.pack));
        o.add("resource_packs", lines(s, env.packs));

        JsonObject mods = new JsonObject();
        env.mods.forEach((k, v) -> mods.addProperty(cut(k, 64), version(s, cut(v, 48))));
        o.add("mods", mods);
        // Что меняют паки, какие моды вмешиваются в ту же часть игры и кого видно в ошибке: без этого не понять, что сломало.
        net.astrum.helper.core.diag.Extras extras = env.extras();
        o.add("packs", tree(s, extras.packs.describe(), 0));
        o.add("mixins", tree(s, extras.mixins, 0));
        o.add("blame", tree(s, net.astrum.helper.core.diag.Blame.describe(d.details()), 0));
        JsonArray flagged = flagged(env);
        if (!full) {
            o.add("log", lines(s, LogExcerpt.build(s, p.time - 10 * 60_000, 120)));
            return o;
        }
        o.add("launcher", tree(s, env.launcher.map(), 0));
        // Имя компьютера и пользователя здесь нужны как есть — чистильщик их бы спрятал.
        o.add("pc", GSON.toJsonTree(Sys.pc(env.cpu, env.gpu)));
        if (!flagged.isEmpty()) o.add("cheats", flagged);
        o.add("keybinds", keys(s, GameOptions.binds(env.gameDir)));
        o.add("mod_files", tree(s, ModFiles.list(env.modsDir == null ? env.gameDir.resolve("mods") : env.modsDir), 0));
        o.add("pack_files", tree(s, ModFiles.packs(env.gameDir.resolve("resourcepacks")), 0));
        o.add("crashes", tree(s, crashes(env.gameDir), 0));
        o.add("client_log", lines(s, LogExcerpt.build(s, p.time - 30 * 60_000, 400, true)));
        return o;
    }

    /** Версии из четырёх чисел (21.0.13.1) чистильщик принял бы за IP — известный вид не отдаём. */
    static String version(Sanitizer s, String v) {
        return v.matches("[0-9][\\w.+-]{0,40}( \\([\\w .,&-]{0,60}\\))?") && !v.matches("(\\d{2,3}\\.){3}\\d{1,3}") ? v : s.clean(v);
    }

    /** Моды из списка запрещённых на сервере: по id загруженного мода или имени файла. */
    private static JsonArray flagged(Env env) {
        JsonArray a = new JsonArray();
        for (Kb.Flagged f : Kb.get().flagged()) {
            String by = null;
            for (String m : f.mods()) if (env.mods.containsKey(m)) by = "мод " + m;
            if (by == null) for (String file : env.modFiles) for (java.util.regex.Pattern g : f.files()) if (g.matcher(file).matches()) by = "файл " + file;
            if (by == null) continue;
            JsonObject o = new JsonObject();
            o.addProperty("id", f.id());
            o.addProperty("by", by);
            a.add(o);
        }
        return a;
    }

    /** Названия клавиш похожи на адреса сайтов (key.keyboard.space), поэтому известный вид чистильщику не отдаём. */
    private static JsonObject keys(Sanitizer s, Map<String, Object> binds) {
        JsonObject o = new JsonObject();
        binds.forEach((k, v) -> {
            String value = String.valueOf(v);
            o.addProperty(s.clean(cut(k, 80)), value.matches("key\\.(keyboard|mouse)\\.[a-z0-9._]{1,30}(:[A-Z]+)?|scancode\\.[0-9]+") ? value : s.clean(cut(value, 60)));
        });
        return o;
    }

    /** Последние вылеты: дата и первая строка ошибки. */
    private static List<Map<String, Object>> crashes(java.nio.file.Path game) {
        List<Map<String, Object>> out = new java.util.ArrayList<>();
        java.nio.file.Path dir = game.resolve("crash-reports");
        if (!java.nio.file.Files.isDirectory(dir)) return out;
        try (java.util.stream.Stream<java.nio.file.Path> st = java.nio.file.Files.list(dir)) {
            List<java.nio.file.Path> all = st.filter(x -> x.getFileName().toString().endsWith(".txt")).sorted(java.util.Comparator.reverseOrder()).limit(5).toList();
            for (java.nio.file.Path f : all) {
                Map<String, Object> m = new java.util.LinkedHashMap<>();
                m.put("file", f.getFileName().toString());
                List<String> lines = new String(java.nio.file.Files.readAllBytes(f), java.nio.charset.StandardCharsets.UTF_8).lines().limit(14).toList();
                m.put("head", lines.stream().filter(x -> x.startsWith("Description:") || x.matches("^[\\w.$]+(Exception|Error)\\b.*") || x.startsWith("\tat ")).limit(6).toList());
                out.add(m);
            }
        } catch (java.io.IOException | RuntimeException ignored) {
        }
        return out;
    }

    private static JsonObject pack(Sanitizer s, PackState p) {
        JsonObject o = new JsonObject();
        o.addProperty("status", p.status.name().toLowerCase(Locale.ROOT));
        o.addProperty("setting", p.serverSetting);
        o.addProperty("url", s.clean(p.url));
        o.addProperty("hash", p.hash);
        o.addProperty("required", p.required);
        o.addProperty("attempts", p.attempts);
        o.addProperty("selected", p.selected);
        o.addProperty("download_ms", p.downloadMs());
        o.addProperty("bytes", p.bytes);
        o.addProperty("total", p.totalBytes);
        o.add("above", lines(s, p.above));
        o.addProperty("sentinels", p.sentinelTotal);
        o.add("sentinel_problems", lines(s, p.sentinelProblems()));
        if (!p.reloadError.isEmpty()) o.addProperty("reload_error", s.clean(cut(p.reloadError, 1200)));
        o.add("history", lines(s, p.history()));
        return o;
    }

    private static JsonArray lines(Sanitizer s, Collection<String> list) {
        JsonArray a = new JsonArray();
        for (String x : list) a.add(s.clean(cut(x, 900)));
        return a;
    }

    private static JsonElement tree(Sanitizer s, Object v, int depth) {
        if (v == null || depth > 4) return new JsonPrimitive("");
        if (v instanceof Boolean b) return new JsonPrimitive(b);
        if (v instanceof Number n) return new JsonPrimitive(n);
        if (v instanceof Map<?, ?> m) {
            JsonObject o = new JsonObject();
            m.forEach((k, x) -> o.add(String.valueOf(k), tree(s, x, depth + 1)));
            return o;
        }
        if (v instanceof List<?> l) {
            JsonArray a = new JsonArray();
            int n = 0;
            for (Object x : l) if (n++ < 500) a.add(tree(s, x, depth + 1));
            return a;
        }
        return new JsonPrimitive(s.clean(cut(String.valueOf(v), 6000)));
    }

    private static String cut(String s, int n) {
        if (s == null) return "";
        return s.length() <= n ? s : s.substring(0, n) + "…";
    }

    public static String compact(JsonObject o) {
        return GSON.toJson(o);
    }
}
