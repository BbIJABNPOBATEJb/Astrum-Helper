package net.astrum.helper;

import net.astrum.helper.core.diag.Env;
import net.minecraft.client.gui.screens.Screen;

import java.nio.file.Path;
import java.util.List;

/** То, что зависит от версии игры и загрузчика модов. */
public interface Platform {

    Screen screen();

    void setScreen(Screen screen);

    Path gameDir();

    Path configDir();

    String modVersion();

    String minecraftVersion();

    void openUrl(String url);

    void openPath(Path path);

    /** Нет ли поверх экрана заставки загрузки. */
    boolean overlayFree();

    /** Включённые паки снизу вверх. */
    List<String> selectedPacks();

    /** Из какого пака игра берёт файл; {@code null} — файла нет. */
    String resourceSource(String id);

    /** Снимок клиента для диагноза и отчёта. */
    Env env();

    boolean hudHidden();

    /** Экран выбора наборов ресурсов. */
    void openPackScreen();

    /** Включить пак для последнего сервера Astrum и сохранить. */
    boolean enablePack();

    /** Подключиться снова к последнему серверу. */
    boolean reconnect();

    /** Подключиться по адресу Astrum, сохранив настройки последнего сервера. */
    void connect(String address);

    /** Удалить скачанные серверные паки (если сейчас не на сервере). */
    boolean clearPackCache();

    void copy(String text);

    /** Раз в секунду: попросить сервер ответить, чтобы измерить пинг. */
    void sendPing();

    /** Сообщить серверу, что мод установлен: пустой пакет на канале {@code namespace:path}. Ложь — отправить нельзя. */
    boolean sendHello(String namespace, String path);

    /** Соединение игры с сервером ещё открыто. */
    boolean alive(Object connection);

    /** Папка модов этой сборки. */
    Path modsDir();

    float[] packetRates();

    int tabPing();

    /** Мышь захвачена игрой (курсора нет). */
    boolean mouseGrabbed();

    double[] mouse();
}
