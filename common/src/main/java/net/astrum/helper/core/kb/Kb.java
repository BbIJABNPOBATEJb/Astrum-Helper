package net.astrum.helper.core.kb;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.astrum.helper.core.sys.Software;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * База проблем и готовых решений. Встроенная копия лежит в jar, свежая приходит с сервера Astrum
 * (подписанная) — так можно предупредить игроков о сломанном моде, не выпуская новую версию.
 */
public final class Kb {

    public static final int SCHEMA = 1;

    private static volatile Kb current = new Kb(new JsonObject());

    private final JsonObject root;
    private final List<Issue> issues = new ArrayList<>();
    private final List<Software.Known> software = new ArrayList<>();
    private final List<Flagged> flagged = new ArrayList<>();
    private final List<String> hosts;
    private final List<String> addresses;
    private final List<String> linkHosts;
    private final List<Sentinel> sentinels;

    private Kb(JsonObject root) {
        this.root = root;
        JsonObject net = obj(root, "network");
        hosts = strings(net, "hosts", List.of("astrummc.net"));
        addresses = strings(net, "addresses", List.of());
        linkHosts = strings(net, "linkHosts", List.of("astrummc.net"));
        sentinels = new ArrayList<>();
        JsonObject pk = obj(root, "pack");
        if (pk != null && pk.has("sentinels") && pk.get("sentinels").isJsonArray()) {
            for (JsonElement e : pk.getAsJsonArray("sentinels")) {
                if (e.isJsonPrimitive()) sentinels.add(new Sentinel(e.getAsString(), "*"));
                else if (e.isJsonObject()) sentinels.add(new Sentinel(str(e.getAsJsonObject(), "file", ""), str(e.getAsJsonObject(), "mc", "*")));
            }
        }
        JsonElement list = root.get("issues");
        if (list != null && list.isJsonArray()) {
            for (JsonElement e : list.getAsJsonArray()) {
                try {
                    Issue i = Issue.read(e.getAsJsonObject());
                    if (i != null) issues.add(i);
                } catch (RuntimeException ex) {
                    System.err.println("[AstrumHelper] пропущено правило базы: " + ex);
                }
            }
        }
        JsonElement sw = root.get("software");
        if (sw != null && sw.isJsonArray()) {
            for (JsonElement e : sw.getAsJsonArray()) {
                try {
                    JsonObject o = e.getAsJsonObject();
                    software.add(new Software.Known(o.get("id").getAsString(), o.get("name").getAsString(),
                            Software.Type.valueOf(o.get("type").getAsString().toUpperCase(Locale.ROOT)),
                            strings(o, "processes", List.of()), strings(o, "adapters", List.of())));
                } catch (RuntimeException ignored) {
                }
            }
        }
        JsonElement fl = root.get("flagged");
        if (fl != null && fl.isJsonArray()) {
            for (JsonElement e : fl.getAsJsonArray()) {
                try {
                    JsonObject o = e.getAsJsonObject();
                    List<Pattern> files = new ArrayList<>();
                    for (String g : strings(o, "files", List.of())) files.add(Rule.glob(g));
                    flagged.add(new Flagged(o.get("id").getAsString(), strings(o, "mods", List.of()), files));
                } catch (RuntimeException ignored) {
                }
            }
        }
    }

    /** Мод, запрещённый на сервере: по id или имени файла. */
    public record Flagged(String id, List<String> mods, List<java.util.regex.Pattern> files) {
    }

    public static Kb get() {
        return current;
    }

    public List<Flagged> flagged() {
        return flagged;
    }

    public static void set(JsonObject root) {
        current = new Kb(root);
    }

    public static Kb parse(String json) {
        return new Kb(JsonParser.parseString(json).getAsJsonObject());
    }

    public static void loadBuiltin() {
        try (InputStream in = Kb.class.getResourceAsStream("/astrumhelper/kb.json")) {
            if (in != null) set(JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject());
        } catch (IOException | RuntimeException e) {
            System.err.println("[AstrumHelper] встроенная база решений не читается: " + e);
        }
    }

    public int revision() {
        return root.has("revision") ? root.get("revision").getAsInt() : 0;
    }

    public List<Issue> issues() {
        return issues;
    }

    public List<Software.Known> software() {
        return software;
    }

    public List<String> hosts() {
        return hosts;
    }

    /** Контрольный файл пака и версии игры, для которых он есть в паке. */
    private record Sentinel(String file, String mc) {
    }

    public List<String> sentinels(String minecraft) {
        List<String> out = new ArrayList<>();
        for (Sentinel s : sentinels) if (!s.file().isEmpty() && Versions.inRange(minecraft, s.mc())) out.add(s.file());
        return out;
    }

    public String mainHost() {
        return hosts.isEmpty() ? "astrummc.net" : hosts.get(0);
    }

    /** Адреса, у которых игровой сервер виден только через SRV-запись DNS (сам домен — сайт). */
    public List<String> srvHosts() {
        return strings(obj(root, "network"), "srvHosts", List.of());
    }

    /** Игровой адрес без SRV-записи. */
    public String directHost() {
        return str(obj(root, "network"), "directHost", mainHost());
    }

    public String packUrl() {
        return str(obj(root, "pack"), "url", "https://static.astrummc.net/files/rp/resourcepack.zip");
    }

    public String manualPackUrl() {
        return str(obj(root, "pack"), "manualUrl", "http://static.astrummc.net/files/rp/resourcepack.zip");
    }

    public String supportUrl() {
        return str(obj(root, "network"), "support", "https://ds.astrummc.net");
    }

    /** Адреса приёмника: сначала свежие из базы, затем встроенные. */
    public List<String> endpoints() {
        return strings(obj(root, "reports"), "endpoints", List.of());
    }

    public boolean reportsEnabled() {
        JsonObject r = obj(root, "reports");
        return r == null || !r.has("enabled") || r.get("enabled").getAsBoolean();
    }

    /** Выключено для всех из базы (например, {@code "off": ["hello"]}), пока не вышло исправление. */
    public boolean off(String feature) {
        return strings(root, "off", List.of()).contains(feature);
    }

    /** Сервер Astrum? Только для них работают уведомления и отчёты. */
    public boolean astrum(String host) {
        if (host == null) return false;
        String h = normalize(host);
        for (String a : hosts) if (h.equals(a) || h.endsWith("." + a)) return true;
        return addresses.contains(h) || extraHosts.contains(h);
    }

    public boolean hostAllowed(String host) {
        String h = normalize(host);
        for (String a : hosts) if (h.equals(a) || h.endsWith("." + a)) return true;
        for (String a : linkHosts) if (h.equals(a) || h.endsWith("." + a)) return true;
        for (String a : SAFE_HOSTS) if (h.equals(a) || h.endsWith("." + a)) return true;
        return false;
    }

    public boolean ipAllowed(String ip) {
        return addresses.contains(ip);
    }

    /** Ссылку из базы открываем, только если она ведёт на наши сайты. */
    public boolean linkAllowed(String url) {
        try {
            java.net.URI u = java.net.URI.create(url);
            return ("https".equals(u.getScheme()) || "http".equals(u.getScheme())) && u.getHost() != null && hostAllowed(u.getHost());
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static final List<String> SAFE_HOSTS = List.of("mojang.com", "minecraft.net", "minecraftservices.com", "microsoft.com",
            "fabricmc.net", "modrinth.com", "curseforge.com", "xboxlive.com", "live.com");

    /** Адреса для проверок на стенде (не попадают в обычный jar игрока — берутся из свойства JVM). */
    private static final List<String> extraHosts = extra();

    private static List<String> extra() {
        String p = System.getProperty("astrumhelper.hosts", "");
        List<String> out = new ArrayList<>();
        for (String s : p.split(",")) if (!s.isBlank()) out.add(normalize(s.trim()));
        return out;
    }

    public static String normalize(String host) {
        String h = host.toLowerCase(Locale.ROOT).trim();
        int colon = h.indexOf(':');
        if (colon > 0 && h.indexOf(':', colon + 1) < 0) h = h.substring(0, colon);
        while (h.endsWith(".")) h = h.substring(0, h.length() - 1);
        return h;
    }

    static JsonObject obj(JsonObject o, String k) {
        if (o == null) return null;
        JsonElement e = o.get(k);
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
    }

    static String str(JsonObject o, String k, String def) {
        if (o == null) return def;
        JsonElement e = o.get(k);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : def;
    }

    static List<String> strings(JsonObject o, String k, List<String> def) {
        if (o == null || !o.has(k)) return def;
        JsonElement e = o.get(k);
        List<String> out = new ArrayList<>();
        if (e.isJsonArray()) {
            JsonArray a = e.getAsJsonArray();
            for (JsonElement x : a) out.add(x.getAsString());
        } else if (e.isJsonPrimitive()) {
            out.add(e.getAsString());
        }
        return out;
    }

    static Pattern regex(String s) {
        return Pattern.compile(s, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.DOTALL);
    }
}
