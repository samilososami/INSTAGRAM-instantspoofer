package com.samilososami.instantspoofer.util;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.concurrent.TimeUnit;

/** Runs shell commands as root through `su`. */
public final class Root {

    public static final class Result {
        public final int code;
        public final String out;

        Result(int code, String out) {
            this.code = code;
            this.out = out;
        }

        public boolean ok() {
            return code == 0;
        }
    }

    private Root() {}

    public static Result run(String script, long timeoutSec) {
        Process p = null;
        try {
            p = new ProcessBuilder("su", "-M", "-c", script).redirectErrorStream(true).start();
            p.getOutputStream().close();
            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                String line;
                while ((line = br.readLine()) != null) sb.append(line).append('\n');
            }
            boolean done = p.waitFor(timeoutSec, TimeUnit.SECONDS);
            if (!done) {
                p.destroyForcibly();
                return new Result(-1, sb + "\n(timeout)");
            }
            return new Result(p.exitValue(), sb.toString().trim());
        } catch (Exception e) {
            if (p != null) try { p.destroyForcibly(); } catch (Throwable ignored) {}
            return new Result(-1, String.valueOf(e.getMessage()));
        }
    }

    public static Result run(String script) {
        return run(script, 25);
    }

    public static boolean isRoot() {
        Result r = run("id -u");
        return r.out.trim().contains("0");
    }

    public static boolean exists(String path) {
        return run("[ -e " + shQuote(path) + " ] && echo YES").out.contains("YES");
    }

    public static String shQuote(String s) {
        return "'" + s.replace("'", "'\\''") + "'";
    }
}
