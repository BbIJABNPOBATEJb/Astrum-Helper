package net.astrum.helper.core.diag;

import net.astrum.helper.core.net.NetError;

import java.util.Locale;
import java.util.regex.Pattern;

/** Вид проблемы. */
public enum Kind {

    DNS(Category.CONNECTION, true),
    CONNECT_TIMEOUT(Category.CONNECTION, true),
    CONNECT_REFUSED(Category.CONNECTION, true),
    CONNECT_UNREACHABLE(Category.CONNECTION, true),
    CONNECT_BLOCKED(Category.CONNECTION, true),
    CONNECT_RESET(Category.CONNECTION, true),
    CONNECT_OTHER(Category.CONNECTION, true),
    RESET(Category.CONNECTION, true),
    TIMEOUT(Category.CONNECTION, true),
    CLOSED(Category.CONNECTION, true),
    DECODE(Category.CONNECTION, true),
    VERSION(Category.CONNECTION, true),
    AUTH(Category.CONNECTION, true),
    MOD_BLOCKED(Category.CONNECTION, false),
    RESTART(Category.CONNECTION, false),
    BANNED(Category.CONNECTION, false),
    KICKED(Category.CONNECTION, false),
    LAG(Category.LAG, true),
    PACK_REQUIRED(Category.PACK, true),
    PACK_DECLINED(Category.PACK, true),
    PACK_DOWNLOAD(Category.PACK, true),
    PACK_URL(Category.PACK, true),
    PACK_RELOAD(Category.PACK, true),
    PACK_REMOVED(Category.PACK, true),
    PACK_OVERRIDDEN(Category.PACK, true),
    PACK_SLOW(Category.PACK, true),
    PACK_STUCK(Category.PACK, true),
    CRASH(Category.CRASH, true),
    KNOWN(Category.MODS, true),
    MANUAL(Category.MANUAL, true);

    public enum Category { CONNECTION, PACK, CRASH, MODS, LAG, MANUAL }

    public final Category category;
    /** Есть ли смысл присылать отчёт разработчикам. */
    public final boolean reportable;

    Kind(Category category, boolean reportable) {
        this.category = category;
        this.reportable = reportable;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    private static final Pattern RESTART_TEXT = Pattern.compile("перезапуска|перезагруж|перезагрузк|restart|reboot|server closed|сервер закры|server is stopping|выключается|выключился|нет доступных (хабов|лобби)|no hub server|технические работы|тех\\.? ?работы", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern BAN_TEXT = Pattern.compile("заблокирован|забанен|вы в бане|banned|твинк", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern MOD_TEXT = Pattern.compile("запрещ[её]нн\\S* мод|запрещ[её]нн\\S* модификац|запрещ[её]нн\\S* ресурс|modifications you have installed|blacklisted|forbidden mod|установлен\\S* запрещ", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern AUTH_TEXT = Pattern.compile("invalid session|failed to verify|not authenticated|недействительн\\S* сесси|неверн\\S* сесси|не удалось проверить", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern VERSION_TEXT = Pattern.compile("outdated (client|server)|incompatible|версия клиента|устаревш\\S* (клиент|верси)|неподдерживаем\\S* верси|please use", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern SERVER_TIMEOUT_TEXT = Pattern.compile("^(§.)*timed out\\.?$|keep ?alive", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    /**
     * Что случилось при отключении.
     *
     * @param key       ключ перевода причины (или вложенной причины), если она из самой игры
     * @param text      текст причины, как его видит игрок
     * @param error     исключение, если оно поймано
     * @param connected соединение уже было установлено (вход прошёл дальше TCP)
     * @param inPlay    игрок уже был в мире
     * @return {@code null} — отключение обычное, беспокоить игрока не о чем
     */
    public static Kind ofDisconnect(String key, String text, Throwable error, boolean connected, boolean inPlay) {
        String k = key == null ? "" : key;
        String t = text == null ? "" : text.replaceAll("§.", "");
        switch (k) {
            case "connect.aborted", "disconnect.transfer", "disconnect.quitting", "multiplayer.disconnect.duplicate_login",
                 "multiplayer.disconnect.kicked", "multiplayer.disconnect.idling", "menu.disconnect", "multiplayer.status.quitting" -> {
                return null;
            }
            case "disconnect.timeout" -> {
                return inPlay || connected ? TIMEOUT : CONNECT_TIMEOUT;
            }
            case "multiplayer.disconnect.slow_login" -> {
                return TIMEOUT;
            }
            case "disconnect.unknownHost" -> {
                return DNS;
            }
            case "disconnect.packetError", "disconnect.overflow", "multiplayer.disconnect.invalid_packet" -> {
                return DECODE;
            }
            case "multiplayer.disconnect.outdated_client", "multiplayer.disconnect.outdated_server", "multiplayer.disconnect.incompatible" -> {
                return VERSION;
            }
            case "multiplayer.disconnect.unverified_username", "multiplayer.disconnect.authservers_down", "disconnect.loginFailedInfo.invalidSession",
                 "disconnect.loginFailedInfo.serversUnavailable", "multiplayer.disconnect.expired_public_key", "multiplayer.disconnect.invalid_public_key_signature", "disconnect.loginFailedInfo.insufficientPrivileges", "disconnect.loginFailedInfo" -> {
                return AUTH;
            }
            case "multiplayer.requiredTexturePrompt.disconnect" -> {
                return PACK_REQUIRED;
            }
            case "multiplayer.disconnect.server_shutdown" -> {
                return RESTART;
            }
            case "multiplayer.disconnect.banned", "multiplayer.disconnect.banned_ip.reason", "multiplayer.disconnect.banned.reason" -> {
                return BANNED;
            }
            case "disconnect.endOfStream", "disconnect.closed", "multiplayer.disconnect.generic", "multiplayer.disconnect.disconnected" -> {
                return inPlay || connected ? CLOSED : CONNECT_RESET;
            }
            default -> {
            }
        }
        String low = t.toLowerCase(Locale.ROOT);
        if (low.contains("decoderexception") || low.contains("failed to decode") || low.contains("failed to encode") || low.contains("badly compressed")
                || low.contains("indexoutofbounds") || low.contains("larger than i expected") || low.contains("ошибка сетевого протокола") || low.contains("payload too large")) {
            return DECODE;
        }
        // Текст самой игры или Java: «Connection refused: getsockopt», «Internal Exception: … Connection reset».
        boolean client = k.startsWith("disconnect.") || k.startsWith("connect.") || low.startsWith("internal exception") || error != null;
        NetError e = NetError.of(error);
        if (e == NetError.OTHER || e == NetError.NONE) e = client ? NetError.text(t) : NetError.OTHER;
        if (client && e != NetError.OTHER) {
            if (inPlay || connected) {
                return switch (e) {
                    case TIMEOUT -> TIMEOUT;
                    case RESET -> RESET;
                    case CLOSED -> CLOSED;
                    case UNREACHABLE -> CONNECT_UNREACHABLE;
                    case UNKNOWN_HOST -> DNS;
                    default -> RESET;
                };
            }
            return switch (e) {
                case UNKNOWN_HOST -> DNS;
                case TIMEOUT -> CONNECT_TIMEOUT;
                case REFUSED -> CONNECT_REFUSED;
                case UNREACHABLE -> CONNECT_UNREACHABLE;
                case BLOCKED -> CONNECT_BLOCKED;
                case RESET, CLOSED -> CONNECT_RESET;
                default -> CONNECT_OTHER;
            };
        }
        // Текст от сервера.
        if (MOD_TEXT.matcher(t).find()) return MOD_BLOCKED;
        if (BAN_TEXT.matcher(t).find()) return BANNED;
        if (RESTART_TEXT.matcher(t).find()) return RESTART;
        if (AUTH_TEXT.matcher(t).find()) return AUTH;
        if (VERSION_TEXT.matcher(t).find()) return VERSION;
        if (SERVER_TIMEOUT_TEXT.matcher(t.trim()).find()) return TIMEOUT;
        if (t.toLowerCase(Locale.ROOT).contains("reset")) return RESET;
        if (k.equals("disconnect.genericReason") || k.equals("disconnect.lost")) return inPlay || connected ? CLOSED : CONNECT_OTHER;
        return KICKED;
    }
}
