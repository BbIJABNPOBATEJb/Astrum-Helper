package net.astrum.helper.core.diag;

import net.astrum.helper.core.diag.Check.Status;
import net.astrum.helper.core.kb.Issue.Level;
import net.astrum.helper.core.kb.Kb;
import net.astrum.helper.core.log.Stacks;
import net.astrum.helper.core.sys.Software;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Переводит вид сбоя и результаты проверок в понятный вывод с шагами. */
final class Diagnoser {

    private final Diagnosis d;
    private final Problem p;
    private final List<Finding> out = new ArrayList<>();

    Diagnoser(Diagnosis d) {
        this.d = d;
        this.p = d.problem;
    }

    List<Finding> findings() {
        switch (p.kind.category) {
            case CONNECTION -> connection();
            case LAG -> lag();
            case PACK -> pack(false);
            case CRASH -> crash();
            case MODS -> {
            }
            case MANUAL -> {
                network(false);
                pack(true);
            }
        }
        system();
        if (out.isEmpty() && p.kind == Kind.MANUAL && d.done()) {
            add("all_ok", Level.INFO, 5, "Проблем не видно", "Все проверки прошли: сервер открывается, ресурспак на месте, компьютер в порядке.")
                    .step("Если что-то всё же не так, опишите это в Discord и приложите код отчёта — так мы увидим всё то же, что видит мод.", "open_url:" + Kb.get().supportUrl())
                    .step("Отправьте отчёт внизу этого окна.");
        }
        return out;
    }

    private Finding add(String id, Level level, int weight, String title, String text) {
        Finding f = new Finding(id, level, weight, title, text);
        out.add(f);
        return f;
    }

    private boolean is(String check, Status s) {
        return d.status(check) == s;
    }

    private boolean fail(String check) {
        return is(check, Status.FAIL);
    }

    private boolean ok(String check) {
        return is(check, Status.OK) || is(check, Status.INFO);
    }

    private String data(String check, String key) {
        Check c = d.check(check);
        return c == null ? "" : c.str(key);
    }

    private boolean vpn() {
        return data("software", "route").startsWith("vpn:");
    }

    // ---------- соединение

    private void connection() {
        switch (p.kind) {
            case RESTART -> {
                add("restart", Level.INFO, 95, "Сервер перезапускается", "Это не у вас: сервер или режим закрыли на перезапуск. Обычно он открывается через 1–3 минуты.")
                        .step("Подождите пару минут и зайдите снова.", "reconnect");
                return;
            }
            case BANNED -> {
                add("banned", Level.INFO, 95, "Вход закрыт наказанием", "Сервер ответил, что вход заблокирован: " + quote(p.reason))
                        .step("Если считаете это ошибкой, подайте апелляцию в Discord.", "open_url:" + Kb.get().supportUrl());
                return;
            }
            case MOD_BLOCKED -> {
                add("mod_blocked", Level.ERROR, 95, "Сервер не пускает с одним из модов или паков", "Вот что ответил сервер: " + quote(p.reason))
                        .step("Откройте папку модов и уберите названный мод.", "open_mods")
                        .step("Полностью закройте игру и запустите снова — мод выключается только после перезапуска.");
                return;
            }
            case KICKED -> {
                add("kicked", Level.INFO, 60, "Сервер отключил вас сам", "Причина от сервера: " + quote(p.reason))
                        .step("Прочитайте причину выше. Если она непонятна, спросите в Discord.", "open_url:" + Kb.get().supportUrl());
                return;
            }
            case PACK_REQUIRED -> {
                pack(false);
                return;
            }
            case VERSION -> {
                add("version", Level.ERROR, 94, "Не та версия игры", "Astrum открыт для версии 1.21.11 и новее. У вас " + d.env.minecraft + ".")
                        .step("Выберите в лаунчере версию 1.21.11 (Fabric).")
                        .step("Если стоит ViaFabricPlus — в его настройках верните версию протокола «авто» или 1.21.11.");
                network(false);
                return;
            }
            case AUTH -> {
                add("auth", Level.ERROR, 94, "Игра не прошла проверку аккаунта", "Так бывает, когда вход в лаунчере устарел или второй клиент зашёл под тем же аккаунтом.")
                        .step("Полностью закройте игру и лаунчер, откройте лаунчер и войдите в аккаунт заново.")
                        .step("Если аккаунта с лицензией нет, запускайте игру в обычном (офлайн) профиле лаунчера.")
                        .step("Проверьте, что дата и время на компьютере верные.");
                network(false);
                return;
            }
            case DECODE -> {
                decode();
                network(false);
                return;
            }
            default -> {
            }
        }
        network(true);
        String k = p.kind.id();
        boolean good = ok("port") && is("status", Status.OK);
        if (p.kind == Kind.TIMEOUT && d.done() && noCause()) {
            add("timeout_ok", Level.WARN, 45, "Связь пропала на несколько секунд", "Сервер не получал от вас данных примерно 30 секунд и закрыл соединение. Сейчас всё работает, значит сбой был временным — моргнул интернет или надолго подвисла игра.")
                    .step("Зайдите снова.", "reconnect")
                    .step("Если играете по Wi-Fi — сядьте ближе к роутеру или подключите кабель.")
                    .step("Если игра подвисала перед вылетом — посмотрите на HUD (F6): там видно, чего не хватает.");
        } else if ((p.kind == Kind.RESET || p.kind == Kind.CLOSED || p.kind == Kind.CONNECT_RESET) && d.done() && noCause()) {
            add("reset_ok", Level.WARN, 45, "Соединение оборвалось", "Связь оборвал не ваш клиент: её закрыл сервер, провайдер или программа по дороге. Сейчас сервер отвечает.")
                    .step("Зайдите снова.", "reconnect")
                    .step("Если повторяется — выключите VPN, zapret и похожие программы.")
                    .step("Повторяется и без них — перезагрузите роутер.");
        } else if (good && d.done() && k.startsWith("connect") && noCause()) {
            add("temporary", Level.INFO, 40, "Сейчас сервер отвечает", "Сбой был временным: проверка дошла до сервера без ошибок.")
                    .step("Попробуйте зайти ещё раз.", "reconnect");
        } else if (p.kind == Kind.DNS && is("dns", Status.OK) && d.done() && noCause()) {
            add("dns_ok", Level.INFO, 40, "Адрес снова находится", "Похоже, DNS вашего провайдера не ответил один раз.")
                    .step("Попробуйте зайти ещё раз.", "reconnect");
        }
    }

    /** Пока не найдено ни одной настоящей причины. */
    private boolean noCause() {
        return out.stream().noneMatch(f -> f.weight >= 50);
    }

    private void network(boolean problem) {
        if (fail("internet")) {
            add("no_internet", Level.ERROR, 100, "На компьютере нет интернета", "Не отвечает ни один из проверочных адресов, не только Astrum.")
                    .step("Проверьте, открываются ли сайты в браузере.")
                    .step("Перезагрузите роутер: выдерните из розетки на 10 секунд.")
                    .step("Если интернет есть только в браузере — выключите VPN и прокси.");
            return;
        }
        if (is("outside", Status.FAIL) && !ok("port")) {
            add("down", Level.ERROR, 98, "Сервер сейчас недоступен у всех", "Наша проверка из другой страны тоже не может войти. Чинить у себя ничего не нужно.")
                    .step("Новости о работах — в Discord.", "open_url:" + Kb.get().supportUrl())
                    .step("Попробуйте через несколько минут.", "reconnect");
        }
        if (fail("clock")) {
            add("clock", Level.ERROR, 70, "На компьютере неверная дата или время", "Из-за этого не проходят защищённые соединения: вход в аккаунт, скачивание ресурспака, сайт.")
                    .step("Windows: Параметры → Время и язык → Дата и время → включите «Автоматически» и нажмите «Синхронизировать».")
                    .step("Перезапустите игру.");
        }
        Check dns = d.check("dns");
        if (dns != null) {
            if ("true".equals(dns.str("srv_missing"))) {
                add("srv_missing", Level.ERROR, 94, "Игра не узнала настоящий адрес сервера", "По адресу " + Kb.get().mainHost() + " открывается сайт, а сам сервер игра находит по особой записи DNS. Ваш DNS её не отдал, и игра стучалась не туда — отсюда таймаут.")
                        .step("Зайдите по прямому адресу: " + Kb.get().directHost(), "connect:" + Kb.get().directHost())
                        .step("Замените им адрес в списке серверов.", "copy:" + Kb.get().directHost())
                        .step("Чтобы починить насовсем: поставьте DNS 77.88.8.8 в параметрах сети.", "copy:77.88.8.8");
            }
            if ("true".equals(dns.str("broken"))) {
                add("dns_broken", Level.ERROR, 92, "Ваш DNS не находит сервер", "DNS — это «телефонная книга» интернета. У вашего провайдера она сейчас не знает адрес Astrum, а у других знает.")
                        .step("Очистите кэш DNS: Win+R → cmd → ipconfig /flushdns — и попробуйте снова.", "flush_dns")
                        .step("Если не помогло — поставьте DNS Яндекса: Параметры → Сеть и Интернет → ваше подключение → Назначение DNS → вручную → IPv4: 77.88.8.8 и 77.88.8.1.", "copy:77.88.8.8")
                        .step("Зайдите снова.", "reconnect");
            } else if ("true".equals(dns.str("mismatch"))) {
                add("dns_mismatch", Level.WARN, 74, "Ваш DNS отправляет игру не туда", "Он даёт другой адрес, чем остальные: подменяет провайдер, VPN, прокси или вирус.")
                        .step("Выключите VPN и прокси.")
                        .step("Если когда-то прописывали адрес сервера в файле hosts — удалите оттуда строки с «astrummc».", "copy:C:\\Windows\\System32\\drivers\\etc\\hosts")
                        .step("Очистите кэш DNS: Win+R → cmd → ipconfig /flushdns.", "flush_dns")
                        .step("Поставьте DNS 77.88.8.8 в параметрах сети.", "copy:77.88.8.8");
            } else if (fail("dns") && !"true".equals(dns.str("srv_missing"))) {
                add("dns_unknown", Level.ERROR, 80, "Адрес сервера не находится", "Проверьте, что адрес набран верно.")
                        .step("Адрес сервера: " + Kb.get().mainHost(), "copy:" + Kb.get().mainHost())
                        .step("Если адрес верный — перезагрузите роутер.");
            }
        }
        String err = data("port", "error");
        boolean dpi = d.has(Software.Type.DPI);
        boolean vpn = vpn() || d.software().stream().anyMatch(f -> f.type() == Software.Type.VPN);
        if (fail("port")) {
            switch (err) {
                case "blocked" -> add("firewall", Level.ERROR, 96, "Соединение запрещает файрвол или антивирус", "Windows не дала Java открыть соединение с сервером.")
                        .step("Windows: Безопасность Windows → Брандмауэр → Разрешить работу с приложением → найдите Java (javaw.exe) и поставьте обе галочки.")
                        .step("Добавьте папку лаунчера и Java в исключения антивируса.")
                        .step("Зайдите снова.", "reconnect");
                case "refused" -> {
                    if (!"true".equals(data("outside", "up")) || !is("outside", Status.OK)) {
                        add("refused", Level.WARN, 82, "Сервер не принимает подключения", "По этому адресу сейчас ничего не запущено: сервер перезапускается, или адрес набран с ошибкой.")
                                .step("Правильный адрес: " + Kb.get().mainHost(), "copy:" + Kb.get().mainHost())
                                .step("Подождите пару минут и попробуйте снова.", "reconnect");
                    } else {
                        add("refused_here", Level.ERROR, 84, vpn() ? "Скорее всего, не пускает VPN" + vpnNames() : "Вас не пускает что-то по дороге",
                                "У других игроков сервер открыт, а вам приходит отказ. Так делает VPN, прокси или фильтр провайдера.")
                                .step(vpn() ? "Выключите VPN." : "Выключите VPN, прокси и zapret.")
                                .step("Правильный адрес: " + Kb.get().mainHost(), "copy:" + Kb.get().mainHost())
                                .step("Зайдите снова.", "reconnect");
                    }
                }
                case "timeout", "unreachable", "reset", "closed" -> blockedPath(err, dpi, vpn);
                default -> {
                }
            }
        } else if (ok("port") && fail("status")) {
            add("filtered", Level.ERROR, 86, "Соединение портит программа или провайдер", "Порт сервера открывается, но игровые данные не проходят. Чаще всего мешают zapret, VPN, антивирус с проверкой трафика или фильтр провайдера.")
                    .step(dpi ? "Закройте " + d.names(Software.Type.DPI) + " полностью (и службу) и зайдите снова." : vpn() ? "Выключите VPN" + vpnNames() + " и зайдите снова." : "Выключите VPN и программы обхода блокировок (zapret, GoodbyeDPI).")
                    .step("Не помогло — включите VPN с сервером в России.")
                    .step("Зайдите снова.", "reconnect");
        }
        if (problem && dpi && out.stream().noneMatch(f -> f.weight >= 86)) {
            add("dpi", Level.WARN, 76, "Запущен " + d.names(Software.Type.DPI), "Эти программы меняют сетевые пакеты и часто рвут соединение с игровыми серверами.")
                    .step("Закройте программу полностью (у zapret — ещё и службу: service.bat → Remove Services) и зайдите снова.", "reconnect")
                    .step("Помогло — добавьте astrummc.net в исключения программы.", "copy:astrummc.net");
        }
        if (problem && vpn() && out.stream().noneMatch(f -> f.weight >= 86)) {
            add("vpn", Level.WARN, 68, "Вы играете через VPN", "Весь трафик идёт через VPN" + vpnNames() + ". Он добавляет задержку и может обрывать связь.")
                    .step("Выключите VPN и зайдите снова.", "reconnect")
                    .step("Без VPN не заходит — выберите в нём сервер в России.");
        }
        quality(problem);
    }

    private String vpnNames() {
        String n = d.names(Software.Type.VPN);
        return n.isEmpty() ? "" : " (" + n + ")";
    }

    private void blockedPath(String err, boolean dpi, boolean vpn) {
        boolean othersOk = "true".equals(data("outside", "up"));
        if (dpi) {
            add("path_dpi", Level.ERROR, 90, "Скорее всего, мешает " + d.names(Software.Type.DPI), "Запросы к серверу теряются по дороге, а такие программы как раз меняют сетевые пакеты.")
                    .step("Закройте программу полностью (у zapret — ещё и службу: service.bat → Remove Services).")
                    .step("Зайдите снова.", "reconnect")
                    .step("Помогло — добавьте astrummc.net в исключения программы.", "copy:astrummc.net");
        } else if (vpn()) {
            add("path_vpn", Level.ERROR, 90, "Скорее всего, мешает VPN" + vpnNames(), "Интернет идёт через VPN, а через него сервер не отвечает.")
                    .step("Выключите VPN и зайдите снова.", "reconnect")
                    .step("Без VPN тоже не заходит — выберите в VPN сервер в России.");
        } else {
            String why = switch (err) {
                case "unreachable" -> "Ваша сеть не знает дороги к серверу.";
                case "reset", "closed" -> "Кто-то по дороге обрывает соединение.";
                default -> "Запросы уходят, но ответа нет.";
            };
            add("path_provider", Level.ERROR, 85, othersOk ? "Ваш провайдер не пропускает к серверу" : "Сервер не отвечает именно вам",
                    why + (othersOk ? " У других игроков сервер открывается." : ""))
                    .step("Выключите и включите роутер (10 секунд из розетки).")
                    .step("Проверьте через раздачу с телефона: если заходит — дело в домашнем провайдере.")
                    .step("Часто помогает VPN с сервером в России." + (vpn ? " Программа для VPN у вас уже есть." : ""))
                    .step("Отправьте отчёт внизу — по нему мы увидим, какие провайдеры не пускают.");
        }
    }

    private void quality(boolean problem) {
        if (!fail("quality") && !is("quality", Status.WARN)) return;
        if (fail("port")) return;
        int loss = num(data("quality", "loss")), jitter = num(data("quality", "jitter")), min = num(data("quality", "min"));
        boolean bad = fail("quality");
        boolean wifi = data("software", "route").equals("wifi");
        if (loss >= 8 || jitter > 25) {
            boolean home = data("quality", "by").equals("ref") || "true".equals(data("quality", "everywhere"));
            Finding f = add("quality", bad ? Level.ERROR : Level.WARN, bad ? 78 : 50, home ? "Ваш интернет работает с перебоями" : "Связь с сервером нестабильна",
                    (loss > 0 ? "Теряется около " + loss + "% запросов. " : "") + "Пинг скачет на " + jitter + " мс. Из-за этого откаты, пропажа ударов и вылеты по таймауту.");
            if (wifi) f.step("Вы играете по Wi-Fi: подключите кабель или сядьте ближе к роутеру — это помогает чаще всего.");
            f.step("Остановите загрузки, обновления, стримы и торренты — в том числе на других устройствах дома.");
            if (vpn()) f.step("Выключите VPN" + vpnNames() + ".");
            f.step("Перезагрузите роутер.");
        } else if (min > 160) {
            Finding f = add("far", Level.WARN, 35, "Высокий пинг: " + min + " мс", "Сервер стоит в Москве. Такой пинг бывает из-за расстояния или VPN.");
            if (vpn()) f.step("Выключите VPN" + vpnNames() + " или выберите сервер в России.");
            else f.step("Если вы далеко от Москвы — это нормально, поможет только другой провайдер.");
        }
    }

    private void decode() {
        Throwable root = Stacks.root(p.error);
        String detail = root == null ? p.reason : root.getClass().getSimpleName() + (root.getMessage() == null ? "" : ": " + root.getMessage());
        String channel = p.outgoing();
        if (channel != null) {
            String id = channel.contains(":") ? channel.substring(0, channel.indexOf(':')) : channel;
            Finding f = add("encode", Level.ERROR, 90, "Ваша игра не смогла отправить пакет серверу", "Сервер ни при чём: пакет «" + cut(channel, 60) + "» собирает мод у вас, а другой мод или клиент мешает его записать, и игра сама рвёт соединение.\nТехнически: " + cut(detail, 160));
            if (id.equals("astrum_helper")) f.step("Обновите Astrum Helper или выключите в нём Настройки → Отчёты → «Сообщать серверу о моде» и зайдите снова.", "reconnect");
            else f.step(d.env.mods.containsKey(id) ? "Обновите мод «" + id + "» или зайдите без него." : "Обновите моды, которые общаются с сервером, или зайдите без них.", "open_mods");
            f.step("Отправьте отчёт внизу: по нему видно, какие моды вмешались.");
            return;
        }
        boolean via = d.env.mods.containsKey("viafabricplus") || d.env.mods.containsKey("viafabric");
        Finding f = add("decode", Level.ERROR, 88, "Игра не поняла данные от сервера", "Сервер прислал пакет, который ваш клиент не смог прочитать. Обычно виноват мод, который меняет сетевые пакеты, либо версия игры отличается от версии сервера.\nТехнически: " + cut(detail, 160));
        if (via) f.step("У вас стоит ViaFabric(Plus): поставьте в нём версию «авто» или 1.21.11 — на Astrum он не нужен.");
        if (!d.blame().isEmpty()) f.step("В ошибке замечен мод «" + d.blame().get(0).mod() + "» — попробуйте зайти без него.", "open_mods");
        f.step("Обновите моды, которые меняют сеть и чат, и попробуйте зайти без них.", "open_mods");
        f.step("Отправьте отчёт внизу: в нём видно, какой пакет сломался, и мы сможем починить на сервере.");
    }

    // ---------- лаги

    private void lag() {
        network(true);
        if (d.done() && noCause()) {
            add("lag", Level.WARN, 45, "Сервер долго молчал", "Несколько секунд от сервера ничего не приходило. Сейчас проверки проходят: сбой мог быть на сервере или мигнул интернет.")
                    .step("Если повторяется каждые несколько минут — отправьте отчёт внизу.")
                    .step("Смотрите на HUD (F6): «Тишина» и «TPS» покажут, сервер это или связь.");
        }
    }

    // ---------- ресурспак

    private void pack(boolean quiet) {
        if (p.kind == Kind.PACK_STUCK) {
            stuck();
            return;
        }
        PackState s = d.env.pack;
        PackState.Status st = s.status;
        if (p.kind == Kind.PACK_REQUIRED && st == PackState.Status.NONE) st = PackState.Status.DECLINED;
        boolean disabled = s.serverSetting.equals("disabled");
        if (disabled && (st == PackState.Status.NONE || st == PackState.Status.DECLINED)) {
            add("pack_disabled", Level.ERROR, 90, "Ресурспаки для Astrum у вас выключены", "В списке серверов у Astrum стоит «Наборы ресурсов: Выключены», поэтому игра сама отказывается от пака. Без него не видно HUD, откатов, косметики и многих предметов.")
                    .step("Нажмите кнопку — мод включит пак для сервера и перезайдёт.", "pack_enable")
                    .step("Вручную: Сетевая игра → выберите Astrum → Изменить → Наборы ресурсов: Включены.");
        } else if (st == PackState.Status.DECLINED) {
            add("pack_declined", Level.ERROR, 88, "Вы отказались от ресурспака", "На вопрос сервера был ответ «Нет». Без пака не видно HUD, откатов легендарок, косметики и значков.")
                    .step("Нажмите кнопку — мод включит пак для сервера и перезайдёт.", "pack_enable");
        } else if (st == PackState.Status.FAILED_DOWNLOAD || p.kind == Kind.PACK_DOWNLOAD) {
            packDownload();
        } else if (st == PackState.Status.INVALID_URL || p.kind == Kind.PACK_URL) {
            add("pack_url", Level.ERROR, 85, "Игра не смогла открыть ссылку на пак", "Так бывает из-за модов, которые подменяют ссылки или прокси лаунчера.")
                    .step("Отправьте отчёт внизу — это почти всегда чинится с нашей стороны.")
                    .step("Пока можно поставить пак вручную: скачайте и положите файл в папку resourcepacks.", "open_url:" + Kb.get().manualPackUrl());
        } else if (st == PackState.Status.FAILED_RELOAD || p.kind == Kind.PACK_RELOAD) {
            packReload();
        } else if (p.kind == Kind.PACK_REMOVED || st == PackState.Status.APPLIED && !s.selected) {
            add("pack_removed", Level.ERROR, 84, "Ресурспак сервера выключился", "Он был включён, но сейчас его нет в списке. Так бывает, когда игра сбросила паки из-за ошибки в другом паке или мод убрал серверный пак.")
                    .step("Перезайдите на сервер — пак включится заново.", "reconnect")
                    .step("Если повторяется — уберите лишние паки.", "open_packs");
        } else if (st == PackState.Status.APPLIED && !s.sentinelProblems().isEmpty()) {
            packOverridden(s);
        } else if (p.kind == Kind.PACK_SLOW || st == PackState.Status.ACCEPTED && s.downloadMs() > 25_000) {
            packSlow(s);
        } else if (st == PackState.Status.OFFERED) {
            add("pack_prompt", Level.WARN, 60, "Игра ждёт вашего ответа про ресурспак", "Сервер предложил пак, но на вопрос ещё не ответили.")
                    .step("Вернитесь в игру и нажмите «Да».");
        } else if (!quiet && st == PackState.Status.APPLIED) {
            packLooks(s);
        }
        if (fail("pack_host") && st != PackState.Status.APPLIED && out.stream().noneMatch(f -> f.id.startsWith("pack_dl"))) packDownload();
        if (is("pack_host", Status.WARN) && st != PackState.Status.APPLIED) packSlow(s);
        if (quiet && st == PackState.Status.APPLIED) packLooks(s);
    }

    private void packDownload() {
        String err = data("pack_host", "error");
        boolean hostOk = is("pack_host", Status.OK) || is("pack_host", Status.WARN);
        String log = p.error == null ? d.env.pack.reloadError : Stacks.brief(p.error);
        String low = log.toLowerCase(Locale.ROOT);
        Finding f;
        if (low.contains("hash of downloaded")) {
            f = add("pack_dl_hash", Level.ERROR, 90, "Пак скачался с ошибкой", "Файл не совпал с тем, что ждал сервер: скачивание оборвалось или его изменил прокси, антивирус или VPN.")
                    .step("Очистите кэш паков и зайдите снова.", "pack_clear")
                    .step("Выключите VPN, прокси и «проверку защищённых соединений» в антивирусе.");
        } else if (err.equals("cert_date") || fail("clock")) {
            f = add("pack_dl_clock", Level.ERROR, 91, "Пак не качается: на компьютере неверная дата", "Защищённые соединения не работают, когда часы врут.")
                    .step("Windows: Параметры → Время и язык → Дата и время → «Автоматически» → «Синхронизировать».")
                    .step("Перезапустите игру и зайдите снова.");
        } else if (err.equals("tls")) {
            f = add("pack_dl_tls", Level.ERROR, 87, "Защищённое соединение с сайтом пака не удалось", "Его вскрывает антивирус или прокси, либо в этой сборке Java старые сертификаты.")
                    .step("Выключите в антивирусе «проверку HTTPS / защищённых соединений».")
                    .step("Обновите Java в лаунчере: нужна Java 21.");
        } else if (d.has(Software.Type.DPI) && !hostOk) {
            f = add("pack_dl_dpi", Level.ERROR, 89, "Скачиванию мешает " + d.names(Software.Type.DPI), "Программа меняет сетевые пакеты, и файл пака не докачивается.")
                    .step("Закройте её полностью и зайдите снова.", "reconnect")
                    .step("Помогло — добавьте static.astrummc.net в исключения.", "copy:static.astrummc.net");
        } else if (vpn() && !hostOk) {
            f = add("pack_dl_vpn", Level.ERROR, 88, "Скачиванию мешает VPN" + vpnNames(), "Через VPN сайт с паком не открывается.")
                    .step("Выключите VPN и зайдите снова.", "reconnect");
        } else if (hostOk) {
            f = add("pack_dl_retry", Level.WARN, 70, "Пак не скачался с первого раза", "Сейчас сайт с паком отвечает нормально" + speed() + ", значит сбой был временным.")
                    .step("Зайдите снова — игра попробует ещё раз.", "reconnect")
                    .step("Не помогло — очистите кэш паков.", "pack_clear");
        } else {
            f = add("pack_dl", Level.ERROR, 86, "Пак не скачивается", "Сайт с паком не открывается с вашего компьютера" + (err.isEmpty() ? "" : " (" + errName(err) + ")") + ".")
                    .step("Выключите VPN, прокси, zapret и зайдите снова.", "reconnect")
                    .step("Не помогло — включите VPN с сервером в России.")
                    .step("Можно поставить пак вручную: скачайте в браузере и положите в resourcepacks.", "open_url:" + Kb.get().manualPackUrl());
        }
        f.step("Папка для ручной установки пака.", "open_packs_folder");
        if (fail("disk")) f.step("На диске почти нет места — освободите хотя бы 1 ГБ.");
    }

    private String speed() {
        int k = num(data("pack_host", "kbps"));
        return k <= 0 ? "" : k > 1024 ? String.format(Locale.ROOT, " (%.1f МБ/с)", k / 1024.0) : " (" + k + " КБ/с)";
    }

    private void stuck() {
        Finding f = add("pack_stuck", Level.ERROR, 88, Boolean.FALSE.equals(p.details.get("loading")) ? "Игра надолго зависла" : "Игра зависла на загрузке ресурсов", p.reason + ". Обычно не хватает памяти или мешает другой мод или пак.");
        if (!d.blame().isEmpty()) f.step("В этот момент работал мод «" + d.blame().get(0).mod() + "» — обновите его или попробуйте без него.", "open_mods");
        if (is("memory", Status.WARN) || fail("memory")) f.step("Проверьте память: " + summary("memory") + ".");
        f.step("Уберите свои ресурспаки, оставьте только пак сервера.", "open_packs");
        f.step("Отправьте отчёт внизу: по нему видно, где именно остановилась загрузка.");
    }

    private String summary(String check) {
        Check c = d.check(check);
        return c == null ? "" : c.summary();
    }

    private void packSlow(PackState s) {
        if (out.stream().anyMatch(f -> f.id.equals("pack_slow"))) return;
        boolean fine = num(data("pack_host", "kbps")) > 2048;
        Finding f = add("pack_slow", Level.WARN, 66, "Пак качается медленно", (fine ? "Сейчас скорость до сайта с паком хорошая" + speed() + ", но скачивание затянулось"
                : "Скорость до сайта с паком низкая" + speed()) + ". Пока пак не скачается, HUD и предметы выглядят неправильно.")
                .step("Подождите: после первого раза пак хранится на диске и больше не качается, пока мы его не обновим.");
        if (vpn()) f.step("Выключите VPN" + vpnNames() + " — через него медленнее.");
        f.step("Остановите другие загрузки.");
        f.step("Можно скачать в браузере и положить в папку resourcepacks.", "open_url:" + Kb.get().manualPackUrl());
    }

    private void packReload() {
        String err = d.env.pack.reloadError;
        if (err.isEmpty() && p.error != null) err = Stacks.brief(p.error);
        String low = err.toLowerCase(Locale.ROOT);
        boolean atlas = low.contains("unable to fit") || low.contains("stitching") || !Atlases.failed().isEmpty();
        boolean named = atlas || low.contains("zip") || low.contains("invalid pack metadata") || low.contains("end header") || low.contains("shader") || low.contains("font");
        if (atlas) {
            int max = Atlases.max();
            add("pack_rl_atlas", Level.ERROR, 91, "Видеокарта не вмещает текстуры пака", "Игра склеивает картинки пака в одну большую текстуру, а видеокарта "
                    + (max > 0 ? "принимает не больше " + max + "×" + max : "не приняла такую большую") + ". Поэтому пак не включился.")
                    .step("Обновите драйвер видеокарты с сайта Intel, NVIDIA или AMD.")
                    .step("Если в компьютере две видеокарты, запустите игру на мощной: Параметры → Система → Дисплей → Графика → javaw.exe → «Высокая производительность».")
                    .step("Уберите свои паки высокого разрешения.", "open_packs")
                    .step("Отправьте отчёт внизу: в нём размер, который приняла видеокарта.");
            return;
        }
        // Мало памяти — догадка: она уступает причине, которая прямо названа в ошибке.
        if (low.contains("outofmemory") || !named && "true".equals(data("memory", "low_heap"))) {
            add("pack_rl_memory", Level.ERROR, 90, "Игре не хватило памяти на ресурспак", "Паку Astrum с модами нужно не меньше 2–3 ГБ, а игре выдано " + gb(num(data("memory", "heap_max_mb"))) + ".")
                    .step("В настройках лаунчера поставьте 3–4 ГБ (3072–4096 МБ) памяти.")
                    .step("Закройте браузер и другие тяжёлые программы.")
                    .step("Перезапустите игру.");
        } else if (low.contains("zip") || low.contains("invalid pack metadata") || low.contains("end header")) {
            add("pack_rl_zip", Level.ERROR, 89, "Скачанный файл пака повреждён", "Игра сохранила битый файл и пытается использовать его снова.")
                    .step("Очистите кэш паков и зайдите снова.", "pack_clear")
                    .step("Выключите VPN и прокси на время скачивания.");
        } else if (low.contains("shader")) {
            add("pack_rl_shader", Level.ERROR, 88, "Шейдеры паков конфликтуют", "Два пака меняют одни и те же шейдеры игры, и видеокарта не смогла их собрать. Чаще всего мешает ваш личный пак с красивым текстом, интерфейсом или руками.\n" + cut(err, 140))
                    .step("Откройте наборы ресурсов и уберите всё, кроме пака сервера.", "open_packs")
                    .step("Зайдите снова. Если заработало — возвращайте паки по одному, чтобы найти виновника.", "reconnect");
        } else if (low.contains("font")) {
            add("pack_rl_font", Level.ERROR, 87, "Паки конфликтуют из-за шрифта", "Один из ваших паков меняет шрифт так, что игра не смогла его загрузить.")
                    .step("Уберите паки со шрифтами.", "open_packs")
                    .step("Зайдите снова.", "reconnect");
        } else {
            add("pack_rl", Level.ERROR, 80, "Игра не смогла включить ресурспак", "Пак скачался, но при загрузке произошла ошибка." + (err.isEmpty() ? "" : "\nТехнически: " + cut(err, 160)))
                    .step("Уберите свои паки и попробуйте только с паком сервера.", "open_packs")
                    .step("Очистите кэш паков.", "pack_clear")
                    .step("Отправьте отчёт внизу — в нём полная ошибка.");
        }
    }

    private static String packName(PackScan.Pack p) {
        return p.title.isBlank() ? p.id.replaceFirst("^file/", "") : cut(p.title, 40);
    }

    private void packOverridden(PackState s) {
        List<String> probs = s.sentinelProblems();
        boolean missing = probs.stream().anyMatch(x -> x.endsWith("нет"));
        add("pack_overridden", missing ? Level.ERROR : Level.WARN, missing ? 84 : 64, missing ? "В ресурспаке не хватает файлов" : "Ваш пак перекрывает пак сервера",
                missing ? "Пак включён, но нужных файлов в нём не видно — скачалась старая или чужая версия." : "Часть файлов Astrum заменил пак, который стоит выше: из-за этого может пропасть HUD, откаты или значки.")
                .step(missing ? "Очистите кэш паков и зайдите снова." : "Откройте наборы ресурсов и опустите или уберите свои паки (шрифты, интерфейс, шейдеры текста).", missing ? "pack_clear" : "open_packs")
                .step("Зайдите снова.", "reconnect");
    }

    /** Пак на месте, но игрок жалуется на вид: что обычно ломает HUD. */
    private void packLooks(PackState s) {
        Extras x = d.env.extrasIfReady();
        if (x != null && out.stream().noneMatch(f -> f.id.equals("pack_overridden"))) {
            for (PackScan.Pack p : x.packs.conflicting()) {
                boolean serious = p.conflicts.keySet().stream().anyMatch(g -> g.important);
                add("pack_conflict", Level.WARN, serious ? 63 : 40, "Пак «" + packName(p) + "» заменяет файлы пака сервера", "Он стоит выше, поэтому игра берёт из него " + PackScan.words(p.conflicts) + ".")
                        .step("Откройте наборы ресурсов и уберите этот пак или опустите его ниже.", "open_packs");
                break;
            }
            for (PackScan.Pack p : x.packs.shaderPacks()) {
                if (!p.conflicts.isEmpty()) continue;
                add("pack_shaders", Level.INFO, 34, "Пак «" + packName(p) + "» меняет шейдеры игры", "Вместе с шейдерами Astrum из-за него может пропасть HUD, откаты или текст.")
                        .step("Если что-то выглядит неправильно — уберите этот пак и проверьте ещё раз.", "open_packs");
                break;
            }
        }
        Object iris = d.env.options.get("shaders");
        if (Boolean.TRUE.equals(iris)) {
            add("iris", Level.INFO, 30, "Включены шейдеры", "Некоторые шейдерпаки рисуют текст по-своему, и HUD Astrum может выглядеть иначе.")
                    .step("Если не видно HUD или откатов — выключите шейдеры (клавиша K) и посмотрите ещё раз.");
        }
        if (Boolean.TRUE.equals(d.env.options.get("force_unicode"))) {
            add("unicode", Level.WARN, 46, "Включён «Шрифт Unicode»", "С ним меняется ширина букв и может разъезжаться HUD.")
                    .step("Настройки → Язык → Настройки шрифта → «Шрифт Unicode»: Выкл.");
        }
        if (d.env.mods.containsKey("vulkanmod")) {
            add("vulkanmod", Level.WARN, 62, "Стоит VulkanMod", "Он не поддерживает шейдеры ресурспаков, на которых держится HUD Astrum.")
                    .step("Уберите VulkanMod, поставьте вместо него Sodium.", "open_mods");
        }
    }

    // ---------- вылет и система

    private void crash() {
        String text = String.valueOf(p.details.getOrDefault("crash", ""));
        String low = text.toLowerCase(Locale.ROOT);
        if (low.contains("insufficient memory") || low.contains("out of physical ram") || low.contains("native memory allocation")) {
            add("crash_commit", Level.ERROR, 95, "Игра вылетела: у Windows кончилась память", "Не хватило оперативной памяти вместе с файлом подкачки — это не ошибка сервера и не мода.")
                    .step("Закройте браузер, Discord-стримы и другие тяжёлые программы перед игрой.")
                    .step("Увеличьте файл подкачки: Win+R → sysdm.cpl → Дополнительно → Быстродействие: Параметры → Дополнительно → Изменить → «По выбору системы».", "copy:sysdm.cpl")
                    .step("Не выдавайте игре больше половины памяти компьютера (обычно 3–4 ГБ достаточно).");
        } else if (low.contains("outofmemoryerror")) {
            add("crash_heap", Level.ERROR, 94, "Игра вылетела: ей не хватило памяти", "Вся выданная игре память кончилась.")
                    .step("В настройках лаунчера поставьте 4 ГБ (4096 МБ).")
                    .step("Уменьшите дальность прорисовки.");
        } else if (low.contains("access_violation") && (low.contains("atio") || low.contains("nvoglv") || low.contains("ig9") || low.contains("ig8") || low.contains("igc64"))) {
            add("crash_driver", Level.ERROR, 93, "Игра вылетела в драйвере видеокарты", "Ошибка случилась внутри драйвера, а не в игре.")
                    .step("Обновите драйвер видеокарты с сайта NVIDIA / AMD / Intel.")
                    .step("Уберите разгон и оверлеи (RivaTuner, Discord, GeForce).");
        } else {
            String mod = String.valueOf(p.details.getOrDefault("crash_mod", ""));
            add("crash", Level.ERROR, 80, mod.isEmpty() ? "В прошлый раз игра вылетела" : "Игра вылетела, похоже, из-за мода " + mod, "Вот первая строка ошибки: " + quote(String.valueOf(p.details.getOrDefault("crash_head", ""))))
                    .step(mod.isEmpty() ? "Обновите моды, добавленные последними, или уберите их по одному." : "Обновите или уберите мод " + mod + ".", "open_mods")
                    .step("Отправьте отчёт внизу — в нём полная ошибка, по ней мы найдём виновника.");
        }
    }

    private void system() {
        if ("true".equals(data("memory", "low_commit"))) {
            add("commit", Level.ERROR, p.kind.category == Kind.Category.MANUAL ? 70 : 58, "У Windows кончается память", "Игра может вылететь в любой момент.")
                    .step("Закройте браузер и другие тяжёлые программы.")
                    .step("Увеличьте файл подкачки: Win+R → sysdm.cpl → Дополнительно → Быстродействие → Дополнительно → Изменить → «По выбору системы».", "copy:sysdm.cpl");
        }
        if ("true".equals(data("memory", "low_heap")) && out.stream().noneMatch(f -> f.id.equals("pack_rl_memory"))) {
            add("heap_low", Level.WARN, 42, "Игре выдано мало памяти", "Выдано " + gb(num(data("memory", "heap_max_mb"))) + ". С паком Astrum и модами нужно 3–4 ГБ, иначе подвисания и вылеты.")
                    .step("В настройках лаунчера поставьте 3072–4096 МБ.");
        }
        if ("true".equals(data("memory", "big_heap"))) {
            add("heap_big", Level.INFO, 28, "Игре выдано слишком много памяти", "Почти вся память компьютера отдана игре, Windows начинает подвисать.")
                    .step("Поставьте в лаунчере 4096 МБ.");
        }
        if (Atlases.shrunk() > 0) {
            add("atlas_shrunk", Level.INFO, 30, "Текстуры пака уменьшены под видеокарту", "Видеокарта принимает текстуры не больше " + Atlases.max() + "×" + Atlases.max()
                    + ", а пак в неё не помещался. Чтобы он работал, мод уменьшил " + Atlases.shrunk() + " картинок до " + Atlases.cap() + " точек — они чуть менее чёткие.")
                    .step("Обновите драйвер видеокарты с сайта Intel, NVIDIA или AMD.")
                    .step("Если в компьютере две видеокарты, запустите игру на мощной: Параметры → Система → Дисплей → Графика → javaw.exe → «Высокая производительность».");
        }
        if (fail("disk")) {
            add("disk", Level.ERROR, 65, "На диске почти нет места", "Игра не сможет сохранить пак, настройки и мир.")
                    .step("Освободите хотя бы 2 ГБ на диске с игрой.");
        }
        String gpu = d.env.gpu.toLowerCase(Locale.ROOT);
        if (gpu.contains("llvmpipe") || gpu.contains("basic render") || gpu.contains("gdi generic")) {
            add("gpu_soft", Level.ERROR, 75, "Игра рисует без видеокарты", "Драйвер видеокарты не установлен, картинку считает процессор — отсюда низкий FPS и ошибки графики.")
                    .step("Установите драйвер с сайта NVIDIA / AMD / Intel.");
        }
        if (is("clock", Status.WARN)) {
            add("clock_warn", Level.INFO, 26, "Часы компьютера немного врут", d.check("clock").summary() + ". Обычно не мешает, но лучше поправить.")
                    .step("Параметры → Время и язык → Дата и время → «Синхронизировать».");
        }
    }

    private static String errName(String e) {
        return switch (e) {
            case "timeout" -> "нет ответа";
            case "refused" -> "отказ";
            case "reset", "closed" -> "обрыв";
            case "unknown_host" -> "адрес не найден";
            case "unreachable" -> "нет дороги";
            case "http" -> "ошибка сайта";
            case "blocked" -> "запрещено файрволом";
            default -> e;
        };
    }

    private static int num(String s) {
        try {
            return s.isEmpty() ? 0 : (int) Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static String gb(int mb) {
        return mb <= 0 ? "мало" : String.format(Locale.ROOT, "%.1f ГБ", mb / 1024.0);
    }

    private static String quote(String s) {
        return "«" + cut(s.replaceAll("§.", "").replaceAll("\\s+", " ").trim(), 220) + "»";
    }

    private static String cut(String s, int n) {
        if (s == null) return "";
        return s.length() <= n ? s : s.substring(0, n) + "…";
    }
}
