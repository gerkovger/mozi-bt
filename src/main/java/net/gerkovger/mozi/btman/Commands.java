package net.gerkovger.mozi.btman;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.regex.Pattern;

final class Commands {
    static String run(String... args) throws Exception {
        return execute(false, args);
    }

    static String execute(boolean scan, String... args) throws Exception {
        var pb = new ProcessBuilder(args).redirectErrorStream(true);
        pb.environment().put("LC_ALL", "C");
        pb.environment().put("TERM", "dumb");
        var p = pb.start();
        p.getOutputStream().close();
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var output = pool.submit(() -> new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8));
            try {
                if (!p.waitFor(40, TimeUnit.SECONDS)) throw new IOException("Command timed out: " + args[0]);
                String s = output.get(3, TimeUnit.SECONDS).replaceAll("\\x1B\\[[0-?]*[ -/]*[@-~]", "").replace("\r", "");
                if ((p.exitValue() != 0 && !scan) || Pattern.compile("(?im)failed to|no default controller|could not connect|not available|not ready").matcher(s).find())
                    throw new IOException(s.isBlank() ? "Command failed: " + p.exitValue() : s);
                return s;
            } finally {
                if (p.isAlive()) p.destroyForcibly();
            }
        }
    }
}
