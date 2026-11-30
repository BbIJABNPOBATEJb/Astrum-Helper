package net.astrum.helper.core.diag;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Подробности, которые долго собирать: что меняют паки и какие моды вмешиваются в ту же часть игры. Читаются в фоне. */
public final class Extras {

    public PackScan packs = new PackScan();
    /** Часть игры → моды, которые её меняют. */
    public Map<String, List<String>> mixins = new LinkedHashMap<>();
    /** В каком моде лежит класс. */
    public Function<String, String> modOf = c -> null;
}
