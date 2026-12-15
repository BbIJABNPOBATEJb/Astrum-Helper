package net.astrum.helper.compat;

import io.netty.buffer.Unpooled;
import net.astrum.helper.Platform;
import net.astrum.helper.core.diag.Env;
import net.astrum.helper.core.diag.Extras;
import net.astrum.helper.core.diag.PackScan;
import net.astrum.helper.core.kb.Kb;
import net.astrum.helper.core.log.Sanitizer;
import net.astrum.helper.core.sys.Launcher;
import net.astrum.helper.mc.ConnectionWatch;
import net.astrum.helper.mc.Live;
import net.astrum.helper.mc.PackWatch;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.ping.ServerboundPingRequestPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.Util;

import java.io.IOException;
import java.lang.reflect.Method;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Часть, общая для загрузчиков: обращения к самой игре. */
public abstract class BasePlatform implements Platform {

    /** Последний сервер, к которому подключались (для «Зайти снова»). */
    public static volatile ServerData lastServer;

    protected abstract String loader();

    protected abstract String minecraft();

    protected abstract void mods(Map<String, String> out);

    /** Пак, который приносит сам мод, а не игрок. */
    protected abstract boolean modPack(String id);

    @Override
    public String minecraftVersion() {
        return minecraft();
    }

    private static Launcher.Info launcher;

    private static Minecraft mc() {
        return Minecraft.getInstance();
    }

    @Override
    public Screen screen() {
        //? if <26.2 {
        return mc().screen;
        //?} else {
        /*return mc().gui.screen();
        *///?}
    }

    @Override
    public void setScreen(Screen screen) {
        //? if <26.2 {
        mc().setScreen(screen);
        //?} else {
        /*mc().gui.setScreen(screen);
        *///?}
    }

    @Override
    public void openUrl(String url) {
        //? if <26.3 {
        Util.getPlatform().openUri(URI.create(url));
        //?} else {
        /*com.mojang.blaze3d.Blaze3D.openUri(URI.create(url));
        *///?}
    }

    @Override
    public void openPath(Path path) {
        try {
            Files.createDirectories(path);
        } catch (IOException ignored) {
        }
        //? if <26.3 {
        Util.getPlatform().openPath(path);
        //?} else {
        /*com.mojang.blaze3d.Blaze3D.openPath(path);
        *///?}
    }

    @Override
    public boolean overlayFree() {
        //? if <26.2 {
        return mc().getOverlay() == null;
        //?} else {
        /*return mc().gui.overlay() == null;
        *///?}
    }

    @Override
    public List<String> selectedPacks() {
        return new ArrayList<>(mc().getResourcePackRepository().getSelectedIds());
    }

    @Override
    public String resourceSource(String id) {
        return mc().getResourceManager().getResource(Mc.id(id)).map(Resource::sourcePackId).orElse(null);
    }

    @Override
    public boolean hudHidden() {
        //? if <26.2 {
        return mc().options.hideGui;
        //?} else {
        /*return mc().gui.hud.isHidden();
        *///?}
    }

    @Override
    public void openPackScreen() {
        Minecraft mc = mc();
        Screen back = screen();
        setScreen(new PackSelectionScreen(mc.getResourcePackRepository(), r -> {
            mc.options.updateResourcePacks(r);
            setScreen(back);
        }, mc.getResourcePackDirectory(), Mc.translatable("resourcePack.title")));
    }

    private static boolean same(ServerData s, ServerData t) {
        return s.ip.trim().equalsIgnoreCase(t.ip.trim());
    }

    @Override
    public boolean enablePack() {
        boolean done = false;
        ServerData target = lastServer;
        if (target != null && Kb.get().astrum(target.ip)) {
            target.setResourcePackStatus(ServerData.ServerPackStatus.ENABLED);
            done = true;
        }
        // Настройка хранится в списке серверов: правим все записи Astrum.
        ServerList list = new ServerList(mc());
        list.load();
        boolean changed = false;
        for (int i = 0; i < list.size(); i++) {
            ServerData s = list.get(i);
            if (!Kb.get().astrum(s.ip)) continue;
            s.setResourcePackStatus(ServerData.ServerPackStatus.ENABLED);
            changed = true;
        }
        if (changed) list.save();
        return done || changed;
    }

    @Override
    public boolean reconnect() {
        ServerData s = lastServer;
        if (s == null || !Kb.get().astrum(s.ip)) return false;
        Minecraft mc = mc();
        ServerAddress a = ServerAddress.parseString(s.ip);
        ConnectScreen.startConnecting(new JoinMultiplayerScreen(new TitleScreen()), mc, a, s, false, null);
        return true;
    }

    @Override
    public void connect(String address) {
        ServerData s = new ServerData("Astrum", address, ServerData.Type.OTHER);
        if (lastServer != null) s.setResourcePackStatus(lastServer.getResourcePackStatus());
        ConnectScreen.startConnecting(new JoinMultiplayerScreen(new TitleScreen()), mc(), ServerAddress.parseString(address), s, false, null);
    }

    @Override
    public boolean clearPackCache() {
        if (ConnectionWatch.onAstrum() || mc().level != null) return false;
        Path dir = gameDir().resolve("downloads");
        if (!Files.isDirectory(dir)) return true;
        boolean ok = true;
        List<Path> all;
        try (Stream<Path> s = Files.walk(dir)) {
            all = s.sorted(Comparator.reverseOrder()).toList();
        } catch (IOException e) {
            return false;
        }
        for (Path p : all) {
            if (p.equals(dir) || p.getFileName().toString().equals("log.json")) continue;
            try {
                Files.deleteIfExists(p);
            } catch (IOException e) {
                // Файл держит сама игра (пак ещё открыт) — не страшно, он удалится в другой раз.
                ok &= Files.isDirectory(p);
            }
        }
        return ok;
    }

    @Override
    public void copy(String text) {
        Mc.setClipboard(text);
    }

    @Override
    public void sendPing() {
        ClientPacketListener c = mc().getConnection();
        if (c == null || mc().isLocalServer()) return;
        long now = Util.getMillis();
        Live.markPing(now);
        c.send(new ServerboundPingRequestPacket(now));
    }

    @Override
    public boolean sendHello(String namespace, String path) {
        ClientPacketListener c = mc().getConnection();
        if (c == null || mc().isLocalServer()) return false;
        ServerboundCustomPayloadPacket p = hello(Identifier.fromNamespaceAndPath(namespace, path));
        if (p == null) return false;
        c.send(p);
        return true;
    }

    /**
     * Пустой пакет на канале. Собирает его сама игра, разбирая готовые байты: моды и клиенты (Lunar) добавляют к пакету своё, и
     * созданный вручную у них не записывается — соединение рвётся. Поэтому же сначала пробуем записать в черновик.
     */
    private static ServerboundCustomPayloadPacket hello(Identifier id) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buf.writeIdentifier(id);
            ServerboundCustomPayloadPacket p = ServerboundCustomPayloadPacket.STREAM_CODEC.decode(buf);
            buf.clear();
            ServerboundCustomPayloadPacket.STREAM_CODEC.encode(buf, p);
            return p;
        } catch (Throwable t) {
            System.err.println("[AstrumHelper] приветствие не собралось: " + t);
            return null;
        } finally {
            buf.release();
        }
    }

    @Override
    public float[] packetRates() {
        ClientPacketListener c = mc().getConnection();
        if (c == null) return null;
        Connection n = c.getConnection();
        return new float[]{n.getAverageReceivedPackets(), n.getAverageSentPackets()};
    }

    @Override
    public int tabPing() {
        ClientPacketListener c = mc().getConnection();
        if (c == null || mc().player == null) return -1;
        PlayerInfo i = c.getPlayerInfo(mc().player.getUUID());
        return i == null || i.getLatency() <= 0 ? -1 : i.getLatency();
    }

    @Override
    public boolean mouseGrabbed() {
        return mc().mouseHandler.isMouseGrabbed();
    }

    @Override
    public double[] mouse() {
        return new double[]{mc().mouseHandler.getScaledXPos(mc().getWindow()), mc().mouseHandler.getScaledYPos(mc().getWindow())};
    }

    @Override
    public Env env() {
        Minecraft mc = mc();
        Env e = new Env();
        e.minecraft = minecraft();
        e.protocol = SharedConstants.getCurrentVersion().protocolVersion();
        e.loader = loader();
        e.helper = modVersion();
        e.gameDir = gameDir();
        if (launcher == null) launcher = Launcher.detect(gameDir());
        e.launcher = launcher;
        e.account = Launcher.account(mc.getUser().getName(), mc.getUser().getProfileId());
        e.test = System.getProperty("astrumhelper.test") != null;
        gpu(e);
        mods(e.mods);
        e.modsDir = modsDir();
        e.modFiles = modFiles();
        List<String> packs = new ArrayList<>();
        for (String id : selectedPacks()) {
            // Паки самих модов и ванили не интересны: они есть у всех.
            if (id.equals("vanilla") || id.equals("fabric") || modPack(id)) continue;
            packs.add(0, id.startsWith("server/") ? "server/<пак сервера>" : id);
        }
        e.packs = packs;
        e.pack = PackWatch.state();
        options(e, mc);
        if (ConnectionWatch.onAstrum()) {
            e.live.putAll(Live.describe());
            if (ConnectionWatch.silenceMs() >= 0) e.live.put("silence_ms", ConnectionWatch.silenceMs());
            float[] r = packetRates();
            if (r != null) {
                e.live.put("packets_in", Math.round(r[0]));
                e.live.put("packets_out", Math.round(r[1]));
            }
            e.live.put("fps", mc.getFps());
            ClientPacketListener c = mc.getConnection();
            if (c != null && c.serverBrand() != null) e.live.put("brand", c.serverBrand());
        }
        e.identity = identity(mc);
        e.extras(this::extras);
        return e;
    }

    private Extras extras() {
        Extras x = new Extras();
        x.packs = scanPacks();
        x.modOf = this::modOf;
        Map<String, Class<?>> watched = new LinkedHashMap<>();
        // Сеть и вход.
        watched.put("Connection", Connection.class);
        watched.put("ClientPacketListener", ClientPacketListener.class);
        watched.put("ClientCommonPacketListenerImpl", net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl.class);
        watched.put("ClientHandshakePacketListenerImpl", net.minecraft.client.multiplayer.ClientHandshakePacketListenerImpl.class);
        watched.put("ConnectScreen", ConnectScreen.class);
        // Ресурспаки, шейдеры, шрифты.
        watched.put("DownloadedPackSource", net.minecraft.client.resources.server.DownloadedPackSource.class);
        watched.put("PackRepository", net.minecraft.server.packs.repository.PackRepository.class);
        watched.put("ShaderManager", net.minecraft.client.renderer.ShaderManager.class);
        watched.put("Font", net.minecraft.client.gui.Font.class);
        watched.put("FontManager", net.minecraft.client.gui.font.FontManager.class);
        watched.put("FontSet", net.minecraft.client.gui.font.FontSet.class);
        // Интерфейс и картинка.
        watched.put("Gui", net.minecraft.client.gui.Gui.class);
        watched.put("BossHealthOverlay", net.minecraft.client.gui.components.BossHealthOverlay.class);
        watched.put("PlayerTabOverlay", net.minecraft.client.gui.components.PlayerTabOverlay.class);
        watched.put("ChatComponent", net.minecraft.client.gui.components.ChatComponent.class);
        watched.put("GameRenderer", net.minecraft.client.renderer.GameRenderer.class);
        watched.put("LevelRenderer", net.minecraft.client.renderer.LevelRenderer.class);
        // Игрок и управление.
        watched.put("Minecraft", Minecraft.class);
        watched.put("LocalPlayer", net.minecraft.client.player.LocalPlayer.class);
        watched.put("MultiPlayerGameMode", net.minecraft.client.multiplayer.MultiPlayerGameMode.class);
        watched.put("KeyboardHandler", net.minecraft.client.KeyboardHandler.class);
        watched.put("MouseHandler", net.minecraft.client.MouseHandler.class);
        watched.forEach((name, cls) -> {
            List<String> mods = mixins(cls);
            if (!mods.isEmpty()) x.mixins.put(name, mods);
        });
        return x;
    }

    /** Папки пака, по которым видно, что он меняет. */
    private static final String[] PACK_DIRS = {"shaders", "post_effect", "font", "atlases", "textures", "items", "models", "equipment", "lang", "texts"};

    private PackScan scanPacks() {
        PackScan out = new PackScan();
        List<PackResources> all = mc().getResourceManager().listPacks().toList();
        int at = -1;
        for (int i = 0; i < all.size(); i++) if (all.get(i).packId().startsWith("server/")) at = i;
        PackResources server = at < 0 ? null : all.get(at);
        for (int i = all.size() - 1; i >= 0; i--) {
            PackResources p = all.get(i);
            String id = p.packId();
            if (id.equals("vanilla") || id.equals(net.astrum.helper.Helper.ID)) continue;
            boolean mod = modPack(id), srv = id.startsWith("server/");
            Pack info = mc().getResourcePackRepository().getPack(id);
            PackScan.Pack pack = new PackScan.Pack(srv ? "server/<пак сервера>" : id, info == null ? "" : info.getTitle().getString(),
                    srv ? "server" : mod ? "mod" : id.startsWith("file/") ? "file" : "builtin", info == null || info.getCompatibility().isCompatible(), at >= 0 && i > at);
            try {
                for (String ns : p.getNamespaces(PackType.CLIENT_RESOURCES)) {
                    for (String dir : PACK_DIRS) {
                        // Пак сервера большой и известный: у него смотрим только шейдеры и шрифты.
                        if (srv && !dir.equals("shaders") && !dir.equals("post_effect")) continue;
                        p.listResources(PackType.CLIENT_RESOURCES, ns, dir, (file, in) -> pack.file(file.toString(),
                                f -> server != null && server.getResource(PackType.CLIENT_RESOURCES, file) != null));
                    }
                }
            } catch (Throwable t) {
                pack.important.add("не прочитан: " + t.getClass().getSimpleName());
            }
            // Паки модов нужны, только если они меняют важное: шейдеры, шрифты, атласы самой игры.
            if (mod && pack.important.stream().noneMatch(f -> f.startsWith("minecraft:"))) continue;
            out.packs.add(pack);
            if (out.packs.size() >= 40) break;
        }
        return out;
    }

    /** Имя мода загрузчик пишет в название вставленного метода: {@code handler$zbc000$modid$метод}. */
    private static final Pattern INSERTED = Pattern.compile("\\$[a-z0-9]{6}\\$([a-z0-9_-]{2,60})\\$");

    /** Какие моды вставили свой код в этот класс игры. */
    private List<String> mixins(Class<?> cls) {
        Set<String> out = new TreeSet<>();
        try {
            for (Method m : cls.getDeclaredMethods()) {
                Matcher x = INSERTED.matcher(m.getName());
                if (!x.find()) continue;
                String id = x.group(1);
                if (!id.startsWith(net.astrum.helper.Helper.ID) && !id.startsWith("fabric-") && modLoaded(id)) out.add(id);
            }
        } catch (Throwable ignored) {
            // В методах мода может быть тип, которого нет: тогда об этом классе ничего не узнать.
        }
        return List.copyOf(out);
    }

    protected abstract boolean modLoaded(String id);

    /** В каком моде лежит класс. */
    protected abstract String modOf(String className);

    private void gpu(Env e) {
        try {
            //? if <26.2 {
            com.mojang.blaze3d.systems.GpuDevice d = com.mojang.blaze3d.systems.RenderSystem.getDevice();
            e.gpu = d.getRenderer() + " (" + d.getVendor() + ")";
            e.gpuVersion = d.getBackendName() + " " + d.getVersion();
            //?} else {
            /*var d = com.mojang.blaze3d.systems.RenderSystem.getDevice().getDeviceInfo();
            e.gpu = d.name() + " (" + d.vendorName() + ")";
            e.gpuVersion = d.backendName() + " " + d.driverInfo().lines().findFirst().orElse("");
            *///?}
        } catch (Throwable t) {
            e.gpu = "?";
        }
        // Предел текстуры по словам драйвера. Игра проверяет его сама и может взять меньше — тогда пак не влезает.
        if (net.astrum.helper.core.diag.Atlases.glMax() == 0 && e.gpuVersion.startsWith("OpenGL") && "Render thread".equals(Thread.currentThread().getName())) {
            try {
                net.astrum.helper.core.diag.Atlases.glMax(org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL11.GL_MAX_TEXTURE_SIZE));
            } catch (Throwable ignored) {
            }
        }
        try {
            //? if <26.3 {
            e.cpu = com.mojang.blaze3d.platform.GLX._getCpuInfo();
            //?} else {
            /*e.cpu = net.minecraft.client.gui.components.debug.DebugEntrySystemSpecs.getCpuInfo();
            *///?}
        } catch (Throwable t) {
            e.cpu = Runtime.getRuntime().availableProcessors() + " потоков";
        }
    }

    private List<String> modFiles() {
        Path dir = modsDir();
        if (!Files.isDirectory(dir)) return List.of();
        try (Stream<Path> s = Files.list(dir)) {
            return s.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".jar") || n.endsWith(".zip")).sorted().limit(600).toList();
        } catch (IOException ex) {
            return List.of();
        }
    }

    @Override
    public boolean alive(Object connection) {
        return ((Connection) connection).isConnected();
    }

    @Override
    public Path modsDir() {
        // Lunar держит моды отдельно для каждой версии, Fabric даёт назвать папку самому.
        for (String key : new String[]{"ichor.fabric.localModPath", "ichor.fabric.profileModPath", "fabric.modsFolder"}) {
            String v = System.getProperty(key);
            if (v == null || v.isBlank()) continue;
            try {
                Path own = Path.of(v).resolve("fabric-" + minecraft());
                if (Files.isDirectory(own)) return own;
                if (Files.isDirectory(Path.of(v))) return Path.of(v);
            } catch (java.nio.file.InvalidPathException ignored) {
            }
        }
        return gameDir().resolve("mods");
    }

    private void options(Env e, Minecraft mc) {
        try {
            e.options.put("gui_scale", mc.options.guiScale().get());
            e.options.put("render_distance", mc.options.renderDistance().get());
            e.options.put("force_unicode", mc.options.forceUnicodeFont().get());
            e.options.put("language", mc.options.languageCode);
            e.options.put("max_fps", mc.options.framerateLimit().get());
            e.options.put("vsync", mc.options.enableVsync().get());
            e.options.put("window", mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight());
            e.options.put("native_transport", mc.options.useNativeTransport());
        } catch (Throwable ignored) {
        }
        e.options.put("shaders", iris());
    }

    private static boolean iris() {
        try {
            Object api = Class.forName("net.irisshaders.iris.api.v0.IrisApi").getMethod("getInstance").invoke(null);
            return (boolean) Class.forName("net.irisshaders.iris.api.v0.IrisApi").getMethod("isShaderPackInUse").invoke(api);
        } catch (Throwable t) {
            return false;
        }
    }

    private Sanitizer.Identity identity(Minecraft mc) {
        Set<String> others = new LinkedHashSet<>();
        ClientPacketListener c = mc.getConnection();
        if (c != null) {
            Collection<PlayerInfo> all = c.getOnlinePlayers();
            for (PlayerInfo i : all) others.add(i.getProfile().name());
        }
        others.remove(mc.getUser().getName());
        String host = System.getenv("COMPUTERNAME");
        if (host == null) host = System.getenv("HOSTNAME");
        return new Sanitizer.Identity(mc.getUser().getName(), mc.getUser().getProfileId().toString(), System.getProperty("user.name"),
                host, gameDir().toAbsolutePath().normalize().toString(), System.getProperty("user.home"), others);
    }
}
