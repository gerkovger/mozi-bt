package net.gerkovger.mozi.btman;

import java.util.*;
import java.util.regex.*;

final class Bluetooth {
    static String mac(String s) {
        if (s == null || !s.matches("(?i)([0-9a-f]{2}:){5}[0-9a-f]{2}"))
            throw new IllegalArgumentException("Invalid MAC");
        return s.toUpperCase(Locale.ROOT);
    }

    static String bt(String... a) throws Exception {
        var l = new ArrayList<String>();
        l.add("bluetoothctl");
        l.add("--timeout");
        l.add("25");
        l.addAll(List.of(a));
        return Commands.run(l.toArray(String[]::new));
    }

    static boolean yes(String s, String key) {
        return Pattern.compile("(?m)^\\s*" + key + ":\\s*yes\\s*$").matcher(s).find();
    }

    static String status() throws Exception {
        return "{\"powered\":" + yes(bt("show"), "Powered") + "}";
    }

    static String devices() throws Exception {
        var m = Pattern.compile("(?m)^Device ([0-9A-Fa-f:]{17}) (.*)$").matcher(bt("devices"));
        var out = new StringJoiner(",", "[", "]");
        while (m.find()) {
            String address = mac(m.group(1)), name = m.group(2).trim();
            String info;
            try {
                info = bt("info", address);
            } catch (java.io.IOException e) {
                continue;
            }
            out.add("{\"mac\":" + Main.q(address) + ",\"name\":" + Main.q(name) + ",\"paired\":" + yes(info, "Paired") + ",\"trusted\":" + yes(info, "Trusted") + ",\"connected\":" + yes(info, "Connected") + "}");
        }
        return out.toString();
    }

    static void scan() throws Exception {
        Commands.execute(true, "bluetoothctl", "--timeout", "10", "scan", "on");
    }

    static void power(String value) throws Exception {
        if (!List.of("on", "off").contains(value)) throw new IllegalArgumentException("Expected on/off");
        bt("power", value);
    }

    static void action(String action, String address) throws Exception {
        String m = mac(address);
        switch (action) {
            case "pair" -> {
                if (!yes(bt("info", m), "Paired"))
                    Commands.run("bluetoothctl", "--agent", "NoInputNoOutput", "--timeout", "25", "pair", m);
                bt("trust", m);
                if (!yes(bt("info", m), "Connected")) bt("connect", m);
            }
            case "connect", "disconnect", "trust", "remove" -> bt(action, m);
            default -> throw new IllegalArgumentException("Unknown action");
        }
    }
}
