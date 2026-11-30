package net.astrum.helper.core.sys;

import net.astrum.helper.core.kb.Kb;

import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Сетевые программы, которые вмешиваются в соединение: VPN и обход блокировок. Ищутся только по своему короткому
 * списку (имя программы и сетевой адаптер); остальное, что запущено у игрока, никуда не попадает.
 */
public final class Software {

    public enum Type { DPI, VPN, LAN, BOOSTER }

    public record Known(String id, String name, Type type, List<String> processes, List<String> adapters) {
    }

    public record Found(String id, String name, Type type, boolean adapterUp) {
    }

    private Software() {
    }

    public static List<Found> scan() {
        Set<String> names = programs();
        Set<String> adapters = upAdapters();
        Map<String, Known> all = new LinkedHashMap<>();
        for (Known k : Kb.get().software()) all.put(k.id(), k);
        List<Found> out = new ArrayList<>();
        for (Known k : all.values()) {
            boolean proc = k.processes().stream().anyMatch(names::contains);
            boolean adapter = k.adapters().stream().anyMatch(a -> adapters.stream().anyMatch(x -> x.contains(a)));
            if (proc || adapter) out.add(new Found(k.id(), k.name(), k.type(), adapter));
        }
        return out;
    }

    /** Имена запущенных программ — через oshi, библиотеку самой игры. */
    private static Set<String> programs() {
        Set<String> out = new HashSet<>();
        try {
            for (oshi.software.os.OSProcess p : new oshi.SystemInfo().getOperatingSystem().getProcesses()) out.add(base(p.getName()));
        } catch (Throwable t) {
            ProcessHandle.allProcesses().forEach(p -> p.info().command().ifPresent(c -> out.add(base(c))));
        }
        return out;
    }

    static String base(String path) {
        String s = path.replace('\\', '/');
        s = s.substring(s.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
        return s.endsWith(".exe") ? s.substring(0, s.length() - 4) : s;
    }

    private static Set<String> upAdapters() {
        Set<String> out = new LinkedHashSet<>();
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback() || !ni.getInetAddresses().hasMoreElements()) continue;
                out.add((ni.getName() + " " + ni.getDisplayName()).toLowerCase(Locale.ROOT));
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** Через какой адаптер система отправит данные к адресу: обычный, VPN или игровая «виртуальная сеть». */
    public static String route(String address) {
        try (DatagramSocket s = new DatagramSocket()) {
            s.connect(new InetSocketAddress(InetAddress.getByName(address), 53));
            NetworkInterface ni = NetworkInterface.getByInetAddress(s.getLocalAddress());
            if (ni == null) return "unknown";
            String d = (ni.getName() + " " + ni.getDisplayName()).toLowerCase(Locale.ROOT);
            for (Known k : Kb.get().software()) for (String a : k.adapters()) if (d.contains(a)) return (k.type() == Type.LAN ? "lan:" : "vpn:") + k.id();
            if (d.contains("wintun") || d.contains("tunnel") || d.contains("tun0") || d.contains("utun") || d.contains("vpn") || d.contains("ppp")) return "vpn:other";
            if (d.contains("wi-fi") || d.contains("wireless") || d.contains("wlan") || d.contains("802.11")) return "wifi";
            if (d.contains("mobile") || d.contains("cellular") || d.contains("rndis") || d.contains("usb")) return "mobile";
            return "ethernet";
        } catch (Throwable t) {
            return "unknown";
        }
    }
}
