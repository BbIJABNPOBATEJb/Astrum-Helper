//? if fabric
package net.astrum.helper.compat;

import net.astrum.helper.Helper;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;

import java.nio.file.Path;
import java.util.Map;

public class FabricEntry extends BasePlatform implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        Helper.init(this);
    }

    @Override
    public Path configDir() {
        return FabricLoader.getInstance().getConfigDir();
    }

    @Override
    public Path gameDir() {
        return FabricLoader.getInstance().getGameDir();
    }

    @Override
    public String modVersion() {
        return version(Helper.ID);
    }

    @Override
    protected String loader() {
        return "fabric " + version("fabricloader");
    }

    @Override
    protected String minecraft() {
        return version("minecraft");
    }

    private static String version(String id) {
        return FabricLoader.getInstance().getModContainer(id).map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?");
    }

    @Override
    protected boolean modPack(String id) {
        if (FabricLoader.getInstance().isModLoaded(id)) return true;
        int i = id.indexOf('_');
        return id.startsWith("fabric-") || !id.startsWith("file/") && !id.startsWith("server/") && i > 0 && FabricLoader.getInstance().isModLoaded(id.substring(0, i));
    }

    @Override
    protected boolean modLoaded(String id) {
        return FabricLoader.getInstance().isModLoaded(id);
    }

    @Override
    protected String modOf(String className) {
        String path = className.replace('.', '/') + ".class";
        for (ModContainer m : FabricLoader.getInstance().getAllMods()) {
            String id = m.getMetadata().getId();
            if (id.equals("java") || id.equals("minecraft") || id.equals(Helper.ID) || id.startsWith("fabric")) continue;
            if (m.findPath(path).isPresent()) return id;
        }
        return null;
    }

    @Override
    protected void mods(Map<String, String> out) {
        for (ModContainer m : FabricLoader.getInstance().getAllMods()) {
            String id = m.getMetadata().getId();
            // Вложенные библиотеки Fabric API и сама Java в список не нужны.
            if (id.equals("java") || id.equals("minecraft") || id.startsWith("fabric-") && !id.equals("fabric-api") || m.getContainingMod().isPresent() && !id.equals("mixinextras")) continue;
            if (id.equals("mixinextras")) continue;
            out.put(id, m.getMetadata().getVersion().getFriendlyString());
        }
    }
}
