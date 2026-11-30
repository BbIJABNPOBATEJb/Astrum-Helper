package net.astrum.helper.core.log;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Вычищает из текста всё личное: ник, UUID, токены, IP, имя пользователя системы, чужие серверы, почту.
 * Работает до сохранения и отправки отчёта; лучше вычистить лишнее, чем пропустить.
 */
public final class Sanitizer {

    /** Что нельзя показывать никому: данные самого игрока и игроков вокруг. */
    public record Identity(String nick, String uuid, String osUser, String hostName, String gameDir, String homeDir,
                           Collection<String> otherPlayers) {
    }

    private static final Set<String> GENERIC_USERS = Set.of("user", "admin", "administrator", "root", "player", "minecraft",
            "пользователь", "администратор", "home", "pc", "owner");

    private static final Pattern CHAT = Pattern.compile("\\[CHAT]");
    private static final Pattern JWT = Pattern.compile("eyJ[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{4,}(?:\\.[A-Za-z0-9_-]*)?");
    private static final Pattern SECRET = Pattern.compile(
            "(?i)(--?access_?token|access_?token|session ?id(?: is)?|auth_?token|bearer|client_?token|password|passwd|пароль|secret|api_?key|xuid|clientid)"
                    + "([\"']?\\s*(?::|=|\\s)\\s*[\"']?)(?!is\\b)[^\\s\"',;}]+");
    private static final Pattern UUID = Pattern.compile("(?i)(?<![0-9a-f])[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}(?![0-9a-f])");
    private static final Pattern UUID_PLAIN = Pattern.compile("(?i)(?<![0-9a-z])[0-9a-f]{32}(?![0-9a-z])");
    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)+");
    private static final Pattern URL = Pattern.compile("(?i)\\b(https?|ftp|wss?)://([^\\s/\"'<>?#:]+)(:\\d+)?([^\\s\"'<>]*)");
    private static final Pattern IPV4 = Pattern.compile("(?<![\\d.])((?:25[0-5]|2[0-4]\\d|1?\\d?\\d)(?:\\.(?:25[0-5]|2[0-4]\\d|1?\\d?\\d)){3})(?![\\d.]*\\d)");
    private static final Pattern IPV6 = Pattern.compile("(?i)(?<![0-9a-z:.])(?:(?:[0-9a-f]{1,4}:){4,7}[0-9a-f]{1,4}|(?:[0-9a-f]{1,4}:){1,6}(?::[0-9a-f]{1,4}){1,6}|fe80::[0-9a-f:]+)(?:%\\w+)?(?![0-9a-z:])");
    private static final Pattern WIN_USER = Pattern.compile("(?i)([a-z]:[\\\\/]+(?:users|documents and settings)[\\\\/]+)[^\\\\/:*?\"<>|\\r\\n]+");
    private static final Pattern UNIX_USER = Pattern.compile("(/(?:home|Users)/)[^/\\s:]+");
    private static final Pattern HOST = Pattern.compile("(?i)(?<![\\w.$@/\\\\-])((?:[a-z0-9а-я_][a-z0-9а-я_-]{0,62}\\.)+"
            + "(?:ru|su|net|com|org|gg|pro|fun|online|site|xyz|top|io|me|eu|de|club|space|store|host|shop|one|live|info|biz|cloud|dev|ua|by|kz|рф|uk|us|pl|nl|fr|tv|cc|ws|best|pizza|boo|world|games|game|network|lol|wtf|vip|link|click|website|tech|team|rip))"
            + "(?![\\w(-]|\\.[\\w])");
    private static final Pattern TOKEN = Pattern.compile("(?<![\\w$./\\\\-])[A-Za-z0-9_+/=-]{44,}(?![\\w$.])");
    private static final Pattern SHA1 = Pattern.compile("(?i)[0-9a-f]{40}");
    private static final Pattern ENTITY_NAME = Pattern.compile("(\\w+\\[)'[^'\\]]{1,64}'(/)");
    private static final Pattern QUOTED_PLAYER = Pattern.compile("(?i)(player:?\\s+)'([A-Za-z0-9_]{3,16})'");
    /** «имя/адрес» из сообщений Java: имя бывает именем компьютера или чужого сервера. */
    private static final Pattern NAME_IP = Pattern.compile("(?<![\\w./\\\\-])([\\w.-]+)/(<ip>|(?:\\d{1,3}\\.){3}\\d{1,3})(?![\\d.])");
    private static final Set<String> JAVA_HOSTS = Set.of("java.net", "java.io", "sun.net", "javax.net");

    private final List<Replacement> names = new ArrayList<>();
    private final Predicate<String> hostAllowed;
    private final Predicate<String> ipAllowed;

    private record Replacement(Pattern pattern, String with) {
    }

    public Sanitizer(Identity id, Predicate<String> hostAllowed, Predicate<String> ipAllowed) {
        this.hostAllowed = hostAllowed;
        this.ipAllowed = ipAllowed;
        path(id.gameDir(), "<game>");
        path(id.homeDir(), "<home>");
        name(id.nick(), "<nick>", 3);
        if (id.uuid() != null) {
            literal(id.uuid(), "<uuid>");
            literal(id.uuid().replace("-", ""), "<uuid>");
        }
        if (id.osUser() != null && !GENERIC_USERS.contains(id.osUser().toLowerCase(Locale.ROOT))) name(id.osUser(), "<user>", 3);
        name(id.hostName(), "<pc>", 4);
        if (id.otherPlayers() != null) {
            int n = 0;
            for (String p : id.otherPlayers()) {
                if (++n > 600) break;
                name(p, "<player>", 3);
            }
        }
    }

    private void literal(String s, String with) {
        if (s != null && !s.isBlank()) names.add(new Replacement(Pattern.compile(Pattern.quote(s), Pattern.CASE_INSENSITIVE), with));
    }

    /** Путь в логах встречается и с прямыми, и с обратными косыми чертами, и с удвоенными. */
    private void path(String dir, String with) {
        if (dir == null || dir.length() < 4) return;
        StringBuilder sb = new StringBuilder();
        for (String part : dir.split("[\\\\/]+")) {
            if (part.isEmpty()) continue;
            if (sb.length() > 0) sb.append("(?:\\\\{1,2}|/)");
            sb.append(Pattern.quote(part));
        }
        if (sb.length() > 0) {
            names.add(new Replacement(Pattern.compile((dir.startsWith("/") ? "/" : "") + sb, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE), with));
        }
    }

    private void name(String s, String with, int min) {
        if (s == null || s.length() < min) return;
        names.add(new Replacement(Pattern.compile("(?<![\\p{L}\\p{N}_])" + Pattern.quote(s) + "(?![\\p{L}\\p{N}_])",
                Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE), with));
    }

    /** Строка чата — её не отправляем вообще. */
    public static boolean isChat(String line) {
        return line != null && CHAT.matcher(line).find();
    }

    public String clean(String s) {
        if (s == null || s.isEmpty()) return s;
        if (isChat(s)) return "<chat>";
        String r = s;
        // Ссылки — раньше остального: иначе замены внутри них порвут разбор.
        r = URL.matcher(r).replaceAll(m -> Matcher.quoteReplacement(url(m)));
        r = JWT.matcher(r).replaceAll("<token>");
        r = SECRET.matcher(r).replaceAll("$1$2<secret>");
        for (Replacement n : names) r = n.pattern().matcher(r).replaceAll(Matcher.quoteReplacement(n.with()));
        r = UUID.matcher(r).replaceAll("<uuid>");
        r = UUID_PLAIN.matcher(r).replaceAll("<uuid>");
        r = EMAIL.matcher(r).replaceAll("<mail>");
        r = IPV4.matcher(r).replaceAll(m -> ipAllowed.test(m.group(1)) ? m.group(1) : "<ip>");
        r = IPV6.matcher(r).replaceAll("<ip>");
        r = NAME_IP.matcher(r).replaceAll(m -> Matcher.quoteReplacement((keepHost(trimDot(m.group(1))) ? m.group(1) : "<host>") + "/" + m.group(2)));
        r = WIN_USER.matcher(r).replaceAll("$1<user>");
        r = UNIX_USER.matcher(r).replaceAll("$1<user>");
        r = ENTITY_NAME.matcher(r).replaceAll("$1'<name>'$2");
        r = QUOTED_PLAYER.matcher(r).replaceAll("$1<player>");
        if (!r.stripLeading().startsWith("at ")) {
            r = HOST.matcher(r).replaceAll(m -> keepHost(m.group(1)) ? Matcher.quoteReplacement(m.group(1)) : "<host>");
            r = TOKEN.matcher(r).replaceAll(m -> {
                String t = m.group();
                return SHA1.matcher(t).matches() || !hasDigit(t) ? Matcher.quoteReplacement(t) : "<token>";
            });
        }
        return r;
    }

    /** Ссылка: чужую прячем целиком, у своей оставляем сервер и путь без параметров и длинных кусков (в них бывает ник). */
    private String url(MatchResult m) {
        String host = m.group(2);
        if (!keepHost(host) && !ipAllowed.test(host)) return "<url>";
        String path = m.group(4) == null ? "" : m.group(4);
        int cut = path.indexOf('?');
        if (cut >= 0) path = path.substring(0, cut);
        cut = path.indexOf('#');
        if (cut >= 0) path = path.substring(0, cut);
        StringBuilder sb = new StringBuilder(m.group(1)).append("://").append(host);
        if (m.group(3) != null) sb.append(m.group(3));
        for (String part : path.split("/")) {
            if (part.isEmpty()) continue;
            sb.append('/').append(part.length() > 28 && !SHA1.matcher(part).matches() ? "<token>" : part);
        }
        return sb.toString();
    }

    private static String trimDot(String s) {
        return s.endsWith(".") ? s.substring(0, s.length() - 1) : s;
    }

    private boolean keepHost(String host) {
        String h = host.toLowerCase(Locale.ROOT);
        return JAVA_HOSTS.contains(h) || hostAllowed.test(h);
    }

    private static boolean hasDigit(String s) {
        for (int i = 0; i < s.length(); i++) if (Character.isDigit(s.charAt(i))) return true;
        return false;
    }
}
