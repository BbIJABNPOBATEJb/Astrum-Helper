package net.astrum.helper.core.sys;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Настройки игры из options.txt. Графика, мышь и прочее нужны для разбора всегда; привязки клавиш выдают,
 * какие моды стоят у игрока, поэтому идут только в полный отчёт.
 */
public final class GameOptions {

    /** Что не берём никогда: последний сервер, имя звукового устройства, списки паков (они есть отдельно). */
    private static final Set<String> SKIP = Set.of("lastServer", "soundDevice", "resourcePacks", "incompatibleResourcePacks", "version");

    private GameOptions() {
    }

    private static Map<String, String> read(Path gameDir) {
        Map<String, String> out = new LinkedHashMap<>();
        try {
            List<String> lines = Files.readAllLines(gameDir.resolve("options.txt"), StandardCharsets.UTF_8);
            for (String l : lines) {
                int i = l.indexOf(':');
                if (i > 0 && l.length() < 400) out.put(l.substring(0, i), l.substring(i + 1));
            }
        } catch (IOException | RuntimeException ignored) {
        }
        return out;
    }

    /** Графика, мышь, звук, доступность и остальное, кроме клавиш. */
    public static Map<String, Object> settings(Path gameDir) {
        Map<String, Object> out = new LinkedHashMap<>();
        read(gameDir).forEach((k, v) -> {
            if (!k.startsWith("key_") && !SKIP.contains(k)) out.put(k, v);
        });
        return out;
    }

    /** Привязки клавиш, в том числе модов. */
    public static Map<String, Object> binds(Path gameDir) {
        Map<String, Object> out = new LinkedHashMap<>();
        read(gameDir).forEach((k, v) -> {
            if (k.startsWith("key_")) out.put(k.substring(4), v);
        });
        return out;
    }

    /** Настройки графики модов: Sodium и Iris (какой шейдерпак включён). */
    public static Map<String, Object> modGraphics(Path gameDir) {
        Map<String, Object> out = new LinkedHashMap<>();
        Path config = gameDir.resolve("config");
        try {
            Path iris = config.resolve("iris.properties");
            if (Files.exists(iris)) {
                for (String l : Files.readAllLines(iris, StandardCharsets.UTF_8)) {
                    if (l.startsWith("shaderPack=") || l.startsWith("enableShaders=") || l.startsWith("maxShadowRenderDistance=")) {
                        out.put("iris." + l.substring(0, l.indexOf('=')), l.substring(l.indexOf('=') + 1));
                    }
                }
            }
        } catch (IOException | RuntimeException ignored) {
        }
        try {
            Path sodium = config.resolve("sodium-options.json");
            if (Files.exists(sodium) && Files.size(sodium) < 8000) {
                com.google.gson.JsonObject o = com.google.gson.JsonParser.parseString(Files.readString(sodium, StandardCharsets.UTF_8)).getAsJsonObject();
                for (String group : new String[]{"quality", "advanced", "performance"}) {
                    if (o.has(group) && o.get(group).isJsonObject()) {
                        for (Map.Entry<String, com.google.gson.JsonElement> e : o.getAsJsonObject(group).entrySet()) {
                            if (e.getValue().isJsonPrimitive()) out.put("sodium." + e.getKey(), e.getValue().getAsString());
                        }
                    }
                }
            }
        } catch (IOException | RuntimeException ignored) {
        }
        return out;
    }
}
