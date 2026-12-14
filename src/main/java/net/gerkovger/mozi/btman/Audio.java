package net.gerkovger.mozi.btman;

import java.util.*;
import java.util.regex.*;

final class Audio {
    record Sink(int id, String name, boolean selected) {
    }

    static List<Sink> sinks() throws Exception {
        var list = new ArrayList<Sink>();
        boolean in = false;
        for (String line : Commands.run("wpctl", "status").split("\n")) {
            if (line.contains("Sinks:")) {
                in = true;
                continue;
            }
            if (in && line.matches(".*[├└]─ .*:\\s*$")) break;
            if (in) {
                var m = Pattern.compile("^\\s*[│ ]*\\s*(\\*)?\\s*(\\d+)\\.\\s+(.+?)(?:\\s+\\[vol:.*)?\\s*$").matcher(line);
                if (m.matches())
                    list.add(new Sink(Integer.parseInt(m.group(2)), m.group(3).trim(), m.group(1) != null));
            }
        }
        return list;
    }

    static String status() throws Exception {
        var out = new StringJoiner(",", "[", "]");
        for (var s : sinks())
            out.add("{\"id\":" + s.id() + ",\"name\":" + Main.q(s.name()) + ",\"selected\":" + s.selected() + "}");
        return out.toString();
    }

    static void select(String id) throws Exception {
        int n = Integer.parseInt(id);
        if (sinks().stream().noneMatch(s -> s.id() == n)) throw new IllegalArgumentException("Not a current sink");
        Commands.run("wpctl", "set-default", id);
    }

    static boolean auto(String mac) throws Exception {
        String needle = mac.replace(':', '_').toLowerCase(Locale.ROOT);
        for (int i = 0; i < 8; i++) {
            for (var s : sinks()) {
                String info = Commands.run("wpctl", "inspect", Integer.toString(s.id())).toLowerCase(Locale.ROOT);
                if (info.contains("bluez") && (info.contains(needle) || info.contains(mac.toLowerCase(Locale.ROOT)))) {
                    select(Integer.toString(s.id()));
                    return true;
                }
            }
            Thread.sleep(750);
        }
        return false;
    }

    static String volume() throws Exception {
        String s = Commands.run("wpctl", "get-volume", "@DEFAULT_AUDIO_SINK@");
        var m = Pattern.compile("Volume:\\s*([0-9.]+)").matcher(s);
        if (!m.find()) throw new java.io.IOException(s);
        return "{\"percent\":" + Math.round(Double.parseDouble(m.group(1)) * 100) + ",\"muted\":" + s.contains("[MUTED]") + "}";
    }

    static void volume(String value) throws Exception {
        int n = Integer.parseInt(value);
        if (n < 0 || n > 100) throw new IllegalArgumentException("Volume 0–100");
        Commands.run("wpctl", "set-volume", "@DEFAULT_AUDIO_SINK@", n + "%");
    }

    static void mute(String value) throws Exception {
        if (!List.of("0", "1").contains(value)) throw new IllegalArgumentException("Mute 0/1");
        Commands.run("wpctl", "set-mute", "@DEFAULT_AUDIO_SINK@", value);
    }
}
