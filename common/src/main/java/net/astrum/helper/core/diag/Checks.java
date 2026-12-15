package net.astrum.helper.core.diag;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.astrum.helper.core.diag.Check.Status;
import net.astrum.helper.core.kb.Kb;
import net.astrum.helper.core.net.Dns;
import net.astrum.helper.core.net.Http;
import net.astrum.helper.core.net.NetError;
import net.astrum.helper.core.net.StatusPing;
import net.astrum.helper.core.net.Tcp;
import net.astrum.helper.core.report.Endpoint;
import net.astrum.helper.core.sys.Software;
import net.astrum.helper.core.sys.Sys;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Набор проверок под проблему. Каждая отвечает на один понятный вопрос. */
final class Checks {

    private final Diagnosis d;
    private final String host;
    private final int port;
    private final CountDownLatch resolved = new CountDownLatch(1);
    private volatile String address;
    private volatile int realPort;
    private StatusPing.Result answer;

    Checks(Diagnosis d) {
        this.d = d;
        this.host = d.problem.host == null || d.problem.host.isBlank() ? Kb.get().mainHost() : d.problem.host;
        this.port = d.problem.port <= 0 ? 25565 : d.problem.port;
        this.realPort = this.port;
    }

    List<Check> list() {
        List<Check> out = new ArrayList<>();
        Kind.Category c = d.problem.kind.category;
        boolean net = c == Kind.Category.CONNECTION || c == Kind.Category.LAG || c == Kind.Category.MANUAL;
        boolean pack = c == Kind.Category.PACK || c == Kind.Category.MANUAL;
        if (net || pack) out.add(new Check("internet", "Интернет", this::internet));
        if (net) {
            out.add(new Check("dns", "Адрес сервера", this::dns));
            out.add(new Check("port", "Вход на сервер", this::port));
            out.add(new Check("status", "Ответ сервера", this::status));
            out.add(new Check("quality", "Пинг и потери", this::quality));
            out.add(new Check("outside", "Сервер снаружи", this::outside));
        }
        if (net || pack) out.add(new Check("software", "VPN и zapret", this::software));
        if (pack) {
            out.add(new Check("pack", "Ресурспак в игре", this::pack));
            out.add(new Check("pack_host", "Скачивание ресурспака", this::packHost));
        }
        if (net || pack) out.add(new Check("clock", "Часы компьютера", this::clock));
        out.add(new Check("memory", "Память", this::memory));
        out.add(new Check("disk", "Место на диске", this::disk));
        out.add(new Check("mods", "Моды", this::mods));
        return out;
    }

    private void internet(Check c) throws InterruptedException {
        String[][] targets = {{"77.88.8.8", "53", "Яндекс"}, {"1.1.1.1", "443", "Cloudflare"}, {"8.8.8.8", "53", "Google"}};
        int ok = 0;
        double best = 1e9;
        for (String[] t : targets) {
            Tcp.Result r = Tcp.connect(t[0], Integer.parseInt(t[1]), 3500);
            c.put(t[2].equals("Яндекс") ? "yandex" : t[2].toLowerCase(Locale.ROOT), r.ok() ? Math.round(r.ms()) : r.error().id());
            if (r.ok()) {
                ok++;
                best = Math.min(best, r.ms());
            }
        }
        c.put("ok", ok);
        if (ok == 0) c.set(Status.FAIL, "Интернета нет: не отвечает ни один сайт");
        else if (ok < targets.length) c.set(Status.OK, "Есть (часть зарубежных адресов недоступна)");
        else c.set(Status.OK, "Есть, " + Math.round(best) + " мс до ближайшего узла");
    }

    private void dns(Check c) {
        try {
            if (host.matches("\\d{1,3}(\\.\\d{1,3}){3}") || host.equals("localhost")) {
                address = host;
                c.set(Status.INFO, "Подключение по прямому адресу");
                return;
            }
            Dns.Srv srv = Dns.srv(host);
            String target = host;
            boolean srvMissing = false;
            if (srv == null && Kb.get().srvHosts().contains(host)) {
                // Игра нашла бы сервер только по SRV-записи. Без неё она идёт на IP сайта и ждёт таймаута.
                srvMissing = true;
                c.put("srv_missing", true);
                for (String server : new String[]{"77.88.8.8", "1.1.1.1"}) {
                    try {
                        Dns.Srv s = Dns.directSrv(host, server, 2500);
                        c.put("srv_public", s == null ? "нет" : s.host());
                        break;
                    } catch (Exception e) {
                        c.put("srv_public", "dns недоступен");
                    }
                }
                srv = new Dns.Srv(Kb.get().directHost(), 25565);
            }
            if (srv != null) {
                target = srv.host();
                realPort = srv.port();
                c.put("srv", Kb.get().hostAllowed(srv.host()) ? srv.host() + ":" + srv.port() : "<чужой>:" + srv.port());
            }
            long start = System.nanoTime();
            List<String> sys;
            try {
                sys = Dns.system(target);
            } catch (Exception e) {
                sys = List.of();
                c.put("system_error", e.getClass().getSimpleName());
            }
            long ms = (System.nanoTime() - start) / 1_000_000;
            c.put("system_ms", ms);
            c.put("system", sys);
            List<String> pub = new ArrayList<>();
            for (String server : new String[]{"77.88.8.8", "1.1.1.1", "8.8.8.8"}) {
                try {
                    for (String a : Dns.direct(target, server, 2500)) if (!pub.contains(a)) pub.add(a);
                    if (!pub.isEmpty()) break;
                } catch (Exception ignored) {
                }
            }
            c.put("public", pub);
            if (!sys.isEmpty()) address = sys.get(0);
            else if (!pub.isEmpty()) address = pub.get(0);
            if (srvMissing) {
                c.set(Status.FAIL, "Ваш DNS не отдаёт игровой адрес сервера");
            } else if (sys.isEmpty() && !pub.isEmpty()) {
                c.put("broken", true);
                c.set(Status.FAIL, "Ваш DNS не находит сервер, а другие находят");
            } else if (sys.isEmpty()) {
                c.set(Status.FAIL, "Адрес сервера не находится");
            } else if (!pub.isEmpty() && sys.stream().noneMatch(pub::contains)) {
                boolean known = sys.stream().anyMatch(Kb.get()::ipAllowed);
                c.put("mismatch", !known);
                if (known) c.set(Status.OK, "Найден");
                else c.set(Status.WARN, "Ваш DNS даёт другой адрес, чем остальные");
            } else if (ms > 2500) {
                c.put("slow", true);
                c.set(Status.WARN, "Найден, но ответ шёл " + ms / 1000 + " с");
            } else {
                c.set(Status.OK, "Найден");
            }
        } finally {
            resolved.countDown();
        }
    }

    private boolean waitAddress(Check c) throws InterruptedException {
        resolved.await(12, TimeUnit.SECONDS);
        if (address != null) return true;
        c.set(Status.SKIP, "Адрес сервера не найден");
        return false;
    }

    /**
     * К серверу делается одно соединение на оба вопроса: частые подключения антибот прокси принял бы за атаку.
     * При VPN с перехватом (tun) TCP «открывается» всегда, поэтому главный ответ — статус от самого сервера.
     */
    private synchronized StatusPing.Result ask() {
        if (answer == null) {
            answer = StatusPing.ping(address, realPort, host, d.env.protocol, 7000);
            if (!answer.ok() && (answer.error() == NetError.TIMEOUT || answer.error() == NetError.CLOSED)) {
                try {
                    Thread.sleep(1500);
                } catch (InterruptedException ignored) {
                }
                StatusPing.Result again = StatusPing.ping(address, realPort, host, d.env.protocol, 7000);
                if (again.ok() || again.connectMs() > 0) answer = again;
            }
        }
        return answer;
    }

    private void port(Check c) throws InterruptedException {
        if (!waitAddress(c)) return;
        StatusPing.Result r = ask();
        c.put("port", realPort).put("address", address);
        if (r.ok() || r.connectMs() > 0) {
            c.put("ms", Math.round(r.connectMs())).put("error", "none");
            c.set(Status.OK, "Открыт, " + Math.round(r.connectMs()) + " мс");
            return;
        }
        c.put("error", r.error().id()).put("message", r.message());
        c.set(Status.FAIL, switch (r.error()) {
            case TIMEOUT -> "Не отвечает: запросы теряются по дороге";
            case REFUSED -> "Отказ: по этому адресу сервер не запущен";
            case UNREACHABLE -> "Сеть не знает дороги к серверу";
            case BLOCKED -> "Соединение запретил файрвол или антивирус";
            case RESET, CLOSED -> "Соединение обрывает кто-то по дороге";
            default -> "Не открывается";
        });
    }

    private void status(Check c) throws InterruptedException {
        if (!waitAddress(c)) return;
        StatusPing.Result r = ask();
        c.put("error", r.error().id());
        if (!r.ok()) {
            c.put("message", r.message());
            c.put("tcp_ms", Math.round(r.connectMs()));
            c.set(Status.FAIL, r.connectMs() > 0 ? "Дверь открыта, но сервер не отвечает" : "Не отвечает");
            return;
        }
        c.put("ping", Math.round(r.pingMs()));
        c.put("online", r.online());
        c.put("version", r.version());
        c.put("protocol", r.protocol());
        c.set(Status.OK, "Работает, игроков: " + r.online());
    }

    /** Качество линии — обычным ping: до сервера и до ближайшего узла, чтобы понять, чья это потеря. */
    private void quality(Check c) throws InterruptedException {
        if (!waitAddress(c)) return;
        Ping server = ping(address), ref = ping("77.88.8.8");
        server.put(c, "");
        ref.put(c, "ref_");
        Ping main = server.got > 0 ? server : ref;
        c.put("by", server.got > 0 ? "server" : "ref");
        if (main.got == 0) {
            c.set(Status.SKIP, "Ping не проходит (его закрывает VPN или провайдер)");
            return;
        }
        boolean vpnLocal = main.max < 1.5 && main == ref;
        c.put("min", Math.round(main.min)).put("jitter", Math.round(main.jitter)).put("loss", main.loss);
        c.put("everywhere", server.got > 0 && server.loss >= 8 && ref.loss >= 8);
        if (vpnLocal) {
            c.set(Status.SKIP, "Ping отвечает сам VPN — измерить нельзя");
            c.put("loss", 0).put("jitter", 0).put("min", 0);
            return;
        }
        String s = Math.round(main.min) + " мс" + (main.jitter > 15 ? ", скачет до " + Math.round(main.max) : "") + (main.loss > 0 ? ", потери " + main.loss + "%" : ", без потерь")
                + (main == ref ? " (до ближайшего узла)" : "");
        if (main.loss >= 15 || main.jitter > 60) c.set(Status.FAIL, s);
        else if (main.loss > 0 || main.jitter > 25 || main == server && main.min > 160) c.set(Status.WARN, s);
        else c.set(Status.OK, s);
    }

    private static final class Ping {
        int sent, got, loss;
        double min = 1e9, max, sum, jitter;

        void put(Check c, String prefix) {
            c.put(prefix + "got", got + "/" + sent);
            if (got > 0) c.put(prefix + "min", Math.round(min)).put(prefix + "avg", Math.round(sum / got)).put(prefix + "max", Math.round(max)).put(prefix + "jitter", Math.round(jitter));
        }
    }

    private static Ping ping(String addr) throws InterruptedException {
        Ping p = new Ping();
        double prev = -1, jit = 0;
        try {
            java.net.InetAddress a = java.net.InetAddress.getByName(addr);
            for (int i = 0; i < 12; i++) {
                long t = System.nanoTime();
                boolean ok = a.isReachable(1200);
                double ms = (System.nanoTime() - t) / 1e6;
                p.sent++;
                if (ok) {
                    p.got++;
                    p.min = Math.min(p.min, ms);
                    p.max = Math.max(p.max, ms);
                    p.sum += ms;
                    if (prev >= 0) jit += Math.abs(ms - prev);
                    prev = ms;
                } else if (p.got == 0 && p.sent >= 3) {
                    break;
                }
                Thread.sleep(130);
            }
        } catch (java.io.IOException ignored) {
        }
        p.jitter = p.got > 1 ? jit / (p.got - 1) : 0;
        p.loss = p.sent == 0 ? 0 : Math.round(100f * (p.sent - p.got) / p.sent);
        return p;
    }

    /** Видит ли сервер наша машина в другой стране: отличает «лежит у всех» от «не пускает только вас». */
    private void outside(Check c) {
        try {
            Endpoint.Response r = Endpoint.get("/v1/status", null);
            if (r.code() != 200) throw new IllegalStateException("HTTP " + r.code());
            JsonObject o = JsonParser.parseString(r.text()).getAsJsonObject();
            boolean up = o.get("up").getAsBoolean();
            c.put("up", up);
            if (o.has("online")) c.put("online", o.get("online").getAsInt());
            if (o.has("age")) c.put("age", o.get("age").getAsInt());
            if (up) c.set(Status.OK, "Открыт: другие игроки заходят");
            else c.set(Status.FAIL, "Сервер сейчас недоступен у всех");
        } catch (Exception e) {
            c.put("error", NetError.of(e).id());
            c.set(Status.SKIP, "Не удалось узнать");
        }
    }

    private void software(Check c) {
        List<Software.Found> found = Software.scan();
        d.software(found);
        List<String> ids = new ArrayList<>();
        StringBuilder names = new StringBuilder();
        for (Software.Found f : found) {
            ids.add(f.id() + (f.adapterUp() ? "+" : ""));
            if (f.type() == Software.Type.LAN) continue;
            if (names.length() > 0) names.append(", ");
            names.append(f.name());
        }
        String route = Software.route("77.88.8.8");
        c.put("found", ids).put("route", route);
        boolean vpnRoute = route.startsWith("vpn:");
        if (vpnRoute) c.set(Status.WARN, "Интернет идёт через VPN" + (names.length() > 0 ? ": " + names : ""));
        else if (d.has(Software.Type.DPI)) c.set(Status.WARN, "Запущено: " + names);
        else if (names.length() > 0) c.set(Status.INFO, "Запущено: " + names);
        else c.set(Status.OK, route.equals("wifi") ? "Ничего не мешает, связь по Wi-Fi" : "Ничего не мешает");
    }

    private void pack(Check c) {
        PackState p = d.env.pack;
        c.put("status", p.status.name().toLowerCase(Locale.ROOT)).put("setting", p.serverSetting).put("required", p.required)
                .put("selected", p.selected).put("attempts", p.attempts).put("download_ms", p.downloadMs()).put("bytes", p.bytes)
                .put("sentinels", p.sentinelTotal).put("sentinel_problems", p.sentinelProblems()).put("above", p.above.size());
        if (!p.reloadError.isEmpty()) c.put("reload_error", p.reloadError);
        if (Atlases.max() > 0) c.put("texture_max", Atlases.max());
        if (Atlases.shrunk() > 0) c.put("atlas_shrunk", Atlases.shrunk()).put("atlas_cap", Atlases.cap());
        switch (p.status) {
            case NONE -> {
                if (p.serverSetting.equals("disabled")) c.set(Status.FAIL, "Выключен в настройках сервера");
                else c.set(Status.INFO, "Сервер его ещё не присылал");
            }
            case OFFERED -> c.set(Status.WARN, "Игра ждёт вашего согласия");
            case ACCEPTED -> c.set(Status.WARN, "Скачивается" + (p.totalBytes > 0 && p.bytes >= 0 ? ": " + 100 * p.bytes / p.totalBytes + "%" : "…"));
            case DOWNLOADED -> c.set(Status.INFO, "Скачан, включается…");
            case APPLIED -> {
                if (!p.selected) c.set(Status.FAIL, "Был включён, но сейчас выключен");
                else if (!p.sentinelProblems().isEmpty()) c.set(Status.WARN, "Включён, но часть заменил другой пак");
                else c.set(Status.OK, "Включён и работает");
            }
            case DECLINED -> c.set(Status.FAIL, "Отклонён");
            case FAILED_DOWNLOAD -> c.set(Status.FAIL, "Не скачался");
            case INVALID_URL -> c.set(Status.FAIL, "Игра не поняла ссылку");
            case FAILED_RELOAD -> c.set(Status.FAIL, "Скачан, но игра не смогла его включить");
            case DISCARDED, REMOVED -> c.set(Status.WARN, "Снят");
        }
    }

    private void packHost(Check c) {
        String url = Kb.get().packUrl();
        Http.Probe r = Http.get(url, 1_500_000, 8000, 9000);
        c.put("code", r.code()).put("read", r.read()).put("size", r.length()).put("first_ms", Math.round(r.firstByteMs()))
                .put("total_ms", Math.round(r.totalMs())).put("kbps", Math.round(r.kbps())).put("error", r.error().id());
        if (!r.ok()) {
            c.put("message", r.message());
            Http.Probe plain = Http.get(Kb.get().manualPackUrl(), 200_000, 6000, 6000);
            c.put("plain_ok", plain.ok()).put("plain_error", plain.error().id());
            c.set(Status.FAIL, switch (r.error()) {
                case UNKNOWN_HOST -> "Адрес сайта с паком не находится";
                case TIMEOUT -> "Сайт с паком не отвечает";
                case TLS -> "Защищённое соединение с сайтом не удалось";
                case CERT_DATE -> "Сертификат не подошёл: похоже, на компьютере неверная дата";
                case HTTP -> "Сайт ответил ошибкой " + r.code();
                case RESET, CLOSED -> "Скачивание обрывает кто-то по дороге";
                default -> "Не открывается";
            });
            return;
        }
        double kb = r.kbps();
        String size = r.length() > 0 ? String.format(Locale.ROOT, "%.0f МБ", r.length() / 1048576.0) : "";
        if (kb > 0 && kb < 120) c.set(Status.WARN, "Медленно: " + Math.round(kb) + " КБ/с" + (size.isEmpty() ? "" : " (пак " + size + ")"));
        else c.set(Status.OK, (kb > 1024 ? String.format(Locale.ROOT, "%.1f МБ/с", kb / 1024) : Math.round(kb) + " КБ/с") + (size.isEmpty() ? "" : ", пак " + size));
    }

    private void clock(Check c) {
        long date = 0;
        String[] urls = {Kb.get().manualPackUrl(), "http://ya.ru/"};
        for (String u : urls) {
            Http.Probe r = Http.get(u, 0, 5000, 5000);
            if (r.serverDate() > 0) {
                date = r.serverDate();
                break;
            }
        }
        if (date == 0) {
            c.set(Status.SKIP, "Не с чем сверить");
            return;
        }
        long skew = (System.currentTimeMillis() - date) / 1000;
        c.put("skew_s", skew);
        long abs = Math.abs(skew);
        if (abs > 600) c.set(Status.FAIL, "Часы врут на " + human(abs));
        else if (abs > 90) c.set(Status.WARN, "Часы расходятся на " + human(abs));
        else c.set(Status.OK, "Верные");
    }

    private static String human(long s) {
        if (s > 2 * 86400) return s / 86400 + " дн.";
        if (s > 2 * 3600) return s / 3600 + " ч";
        return s > 120 ? s / 60 + " мин" : s + " с";
    }

    private void memory(Check c) {
        Sys.Memory m = Sys.memory();
        long heapMax = mb(m.heapMax()), phys = mb(m.physTotal()), free = mb(m.physFree()), commit = mb(m.commitFree());
        c.put("heap_mb", mb(m.heapUsed())).put("heap_max_mb", heapMax).put("phys_mb", phys).put("phys_free_mb", free)
                .put("commit_mb", mb(m.commitTotal())).put("commit_free_mb", commit);
        String s = "Игре " + gb(heapMax) + ", свободно " + gb(free) + " из " + gb(phys);
        if (m.commitFree() >= 0 && commit < 1200) {
            c.put("low_commit", true);
            c.set(Status.FAIL, "У Windows кончается память: свободно " + gb(commit));
        } else if (heapMax < 1900) {
            c.put("low_heap", true);
            c.set(Status.WARN, "Игре выдано мало: " + gb(heapMax));
        } else if (phys > 0 && heapMax > phys * 0.75) {
            c.put("big_heap", true);
            c.set(Status.WARN, "Игре выдано слишком много: " + gb(heapMax) + " из " + gb(phys));
        } else if (free >= 0 && free < 700) {
            c.put("low_free", true);
            c.set(Status.WARN, "Свободно всего " + gb(free));
        } else {
            c.set(Status.OK, s);
        }
    }

    private static long mb(long b) {
        return b < 0 ? -1 : b >> 20;
    }

    private static String gb(long mb) {
        return mb < 0 ? "?" : String.format(Locale.ROOT, "%.1f ГБ", mb / 1024.0);
    }

    private void disk(Check c) {
        long free = Sys.diskFree(d.env.gameDir);
        if (free < 0) {
            c.set(Status.SKIP, "Не удалось узнать");
            return;
        }
        long mb = free >> 20;
        c.put("free_mb", mb);
        if (mb < 300) c.set(Status.FAIL, "Почти не осталось: " + mb + " МБ");
        else if (mb < 2048) c.set(Status.WARN, "Мало: " + gb(mb));
        else c.set(Status.OK, "Свободно " + gb(mb));
    }

    private void mods(Check c) {
        c.put("count", d.env.mods.size());
        long bad = d.findings().stream().filter(f -> f.id.startsWith("kb:") && f.level != net.astrum.helper.core.kb.Issue.Level.INFO).count();
        c.put("known", d.issueIds());
        if (bad > 0) c.set(Status.WARN, "Модов: " + d.env.mods.size() + ", с известными проблемами: " + bad);
        else c.set(Status.OK, "Модов: " + d.env.mods.size() + ", известных проблем нет");
    }
}
