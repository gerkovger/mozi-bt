package net.gerkovger.mozi.btman;

import com.sun.net.httpserver.*;

import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;

public class Main {
    static String q(String s) {
        var b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            if (c == '"' || c == '\\') b.append('\\').append(c);
            else if (c < 32) b.append(String.format("\\u%04x", (int) c));
            else b.append(c);
        }
        return b.append('"').toString();
    }

    static final Object lock = new Object();

    static void send(HttpExchange e, int code, String type, String body) throws java.io.IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        e.getResponseHeaders().set("Content-Type", type + "; charset=utf-8");
        e.sendResponseHeaders(code, bytes.length);
        e.getResponseBody().write(bytes);
    }

    static void json(HttpExchange e, int code, String body) throws java.io.IOException {
        send(e, code, "application/json", body);
    }

    static String api(String path, String method, String value) throws Exception {
        if (method.equals("GET")) return switch (path) {
            case "/api/bluetooth/status" -> Bluetooth.status();
            case "/api/bluetooth/devices" -> Bluetooth.devices();
            case "/api/audio/status" -> Audio.status();
            case "/api/audio/volume" -> Audio.volume();
            default -> throw new IllegalArgumentException("Unknown endpoint");
        };
        switch (path) {
            case "/api/bluetooth/scan" -> Bluetooth.scan();
            case "/api/bluetooth/power" -> Bluetooth.power(value);
            case "/api/bluetooth/pair", "/api/bluetooth/connect", "/api/bluetooth/disconnect", "/api/bluetooth/trust",
                 "/api/bluetooth/remove" -> {
                String action = path.substring(path.lastIndexOf('/') + 1);
                Bluetooth.action(action, value);
                if (action.equals("pair") || action.equals("connect")) {
                    try {
                        return "{\"ok\":true,\"routed\":" + Audio.auto(Bluetooth.mac(value)) + "}";
                    } catch (Exception ex) {
                        return "{\"ok\":true,\"routed\":false,\"warning\":" + q(ex.getMessage() == null ? "Routing failed" : ex.getMessage()) + "}";
                    }
                }
            }
            case "/api/audio/default" -> Audio.select(value);
            case "/api/audio/volume" -> Audio.volume(value);
            case "/api/audio/mute" -> Audio.mute(value);
            default -> throw new IllegalArgumentException("Unknown endpoint");
        }
        return "{\"ok\":true}";
    }

    public static void main(String[] args) throws Exception {
        String password = System.getenv("PI_BT_PASSWORD");
        var authNeeded = password != null;
        if (password != null && password.length() < 12)
            throw new IllegalArgumentException("Set PI_BT_PASSWORD (12+ characters)");
        String expected = "Basic " + Base64.getEncoder().encodeToString(("admin:" + password).getBytes(StandardCharsets.UTF_8));
        var server = HttpServer.create(new InetSocketAddress(System.getenv().getOrDefault("PI_BT_BIND", "0.0.0.0"), Integer.parseInt(System.getenv().getOrDefault("PI_BT_PORT", "8080"))), 32);
        server.setExecutor(Executors.newFixedThreadPool(8));
        server.createContext("/", e -> {
            try (e) {
                var h = e.getResponseHeaders();
                h.set("Cache-Control", "no-store");
                h.set("X-Content-Type-Options", "nosniff");
                h.set("Content-Security-Policy", "default-src 'self'; frame-ancestors 'none'; base-uri 'none'");
                if (authNeeded) {
                    String auth = e.getRequestHeaders().getFirst("Authorization");
                    if (auth == null || !MessageDigest.isEqual(auth.getBytes(StandardCharsets.UTF_8), expected.getBytes(StandardCharsets.UTF_8))) {
                        h.set("WWW-Authenticate", "Basic realm=\"Pi Audio\", charset=\"UTF-8\"");
                        json(e, 401, "{\"error\":\"Authentication required\"}");
                        return;
                    }
                }
                String path = e.getRequestURI().getPath(), method = e.getRequestMethod();
                try {
                    if (path.startsWith("/api/")) {
                        if (!List.of("GET", "POST").contains(method)) {
                            json(e, 405, "{\"error\":\"Method not allowed\"}");
                            return;
                        }
                        String value = "";
                        if (method.equals("POST")) {
                            if (!"1".equals(e.getRequestHeaders().getFirst("X-Pi-Control"))) {
                                json(e, 403, "{\"error\":\"Missing control header\"}");
                                return;
                            }
                            byte[] b = e.getRequestBody().readNBytes(257);
                            if (b.length > 256) throw new IllegalArgumentException("Body too large");
                            value = new String(b, StandardCharsets.UTF_8).trim();
                        }
                        String result;
                        synchronized (lock) {
                            result = api(path, method, value);
                        }
                        json(e, 200, result);
                    } else {
                        String file = switch (path) {
                            case "/" -> "index.html";
                            case "/app.js" -> "app.js";
                            case "/style.css" -> "style.css";
                            default -> null;
                        };
                        if (file == null || !method.equals("GET")) {
                            json(e, 404, "{}");
                            return;
                        }
                        try (var in = Main.class.getResourceAsStream("/web/" + file)) {
                            send(e, 200, file.endsWith("js") ? "text/javascript" : file.endsWith("css") ? "text/css" : "text/html", new String(in.readAllBytes(), StandardCharsets.UTF_8));
                        }
                    }
                } catch (IllegalArgumentException ex) {
                    json(e, 400, "{\"error\":" + q(ex.toString()) + "}");
                } catch (Exception ex) {
                    json(e, 502, "{\"error\":" + q(ex.toString()) + "}");
                }
            }
        });
        server.start();
        System.out.println("Pi Bluetooth manager listening on " + server.getAddress());
    }
}
