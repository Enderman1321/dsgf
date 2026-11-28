package pl.visualsy.plus.ext;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.MathHelper;
import pl.visualsy.plus.core.Setting;
import pl.visualsy.plus.hud.HudModule;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

/** Pasek "Now playing" u góry ekranu – pojawia się gdy gra Spotify (Windows / macOS / Linux+playerctl). */
public class MediaHud extends HudModule {
    private static volatile String artist = "", title = "";
    private static volatile boolean playing, present;
    private static volatile long lastPoll;
    private static volatile boolean busy;

    private final Setting center = bool("center", "Wyśrodkuj u góry", true);
    private final Setting eq     = bool("eq", "Animowany equalizer", true);
    private final Setting paused = bool("paused", "Pokaż także gdy pauza", true);
    private final Setting scale  = num("scale", "Skala", 1.0, 0.7, 2.0, 0.05);

    private float appear;
    private long lastNs = System.nanoTime();
    private String shownKey = "";
    private long keyChangedNs = System.nanoTime();

    public MediaHud() {
        super("mediahud", "Spotify", "Pasek z aktualnie granym utworem ze Spotify.", 300, 6);
        enabled = defEnabled = true;
    }

    // ---------- odczyt Spotify ----------
    private static void poll() {
        long now = System.currentTimeMillis();
        if (busy || now - lastPoll < 1500) return;
        busy = true; lastPoll = now;
        CompletableFuture.runAsync(() -> {
            try { query(); } catch (Throwable ignored) { present = false; playing = false; }
            finally { busy = false; }
        });
    }

    private static List<String> run(String... cmd) throws Exception {
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        List<String> out = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            String l; while ((l = r.readLine()) != null) out.add(l);
        }
        p.waitFor();
        return out;
    }

    private static void query() throws Exception {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (os.contains("win")) {
            // tytuł okna Spotify: "Artysta - Utwór" gdy gra, "Spotify Premium/Free" gdy pauza
            boolean found = false;
            for (String line : run("tasklist", "/v", "/fo", "csv", "/nh", "/fi", "IMAGENAME eq Spotify.exe")) {
                if (!line.startsWith("\"Spotify.exe\"")) continue;
                found = true;
                String[] f = line.split("\",\"");
                String t = f[f.length - 1].replace("\"", "").trim();
                if (t.isEmpty() || t.equals("N/A") || t.contains("IME") || t.contains("GDI+")) continue;
                if (t.toLowerCase(Locale.ROOT).startsWith("spotify")) { playing = false; continue; }
                int i = t.indexOf(" - ");
                artist = i > 0 ? t.substring(0, i) : "";
                title = i > 0 ? t.substring(i + 3) : t;
                playing = true; present = true; return;
            }
            present = found; playing = false;
        } else if (os.contains("mac")) {
            if (run("pgrep", "-x", "Spotify").isEmpty()) { present = false; playing = false; return; }
            List<String> o = run("osascript", "-e",
                "tell application \"Spotify\" to if player state is playing then (artist of current track) & \" - \" & (name of current track)");
            present = true;
            if (o.isEmpty() || o.get(0).isBlank()) { playing = false; return; }
            String t = o.get(0); int i = t.indexOf(" - ");
            artist = i > 0 ? t.substring(0, i) : ""; title = i > 0 ? t.substring(i + 3) : t; playing = true;
        } else {
            List<String> st = run("playerctl", "-p", "spotify", "status");
            if (st.isEmpty() || st.get(0).contains("No players")) { present = false; playing = false; return; }
            present = true;
            List<String> md = run("playerctl", "-p", "spotify", "metadata", "--format", "{{artist}} - {{title}}");
            if (!md.isEmpty()) { String t = md.get(0); int i = t.indexOf(" - "); artist = i > 0 ? t.substring(0, i) : ""; title = i > 0 ? t.substring(i + 3) : t; }
            playing = st.get(0).trim().equalsIgnoreCase("Playing");
        }
    }

    // ---------- rysowanie ----------
    @Override
    public void draw(DrawContext c, float td) {
        MinecraftClient mc = mc();
        poll();
        long ns = System.nanoTime();
        float dt = Math.min(0.1f, (ns - lastNs) / 1e9f); lastNs = ns;
        boolean show = present && !title.isEmpty() && (playing || paused.b);
        boolean editing = mc.currentScreen instanceof pl.visualsy.plus.gui.HudEditor;
        appear = MathHelper.clamp(appear + (show || editing ? dt * 5f : -dt * 5f), 0f, 1f);
        String tt = show ? title : "Nazwa utworu", ar = show ? artist : "Wykonawca";
        int textMax = 150;
        String full = ar.isEmpty() ? tt : ar + " – " + tt;
        int tw = mc.textRenderer.getWidth(full);
        int W = 30 + Math.min(tw, textMax) + 12, H = 20;
        w = (int) (W * scale.n); h = (int) (H * scale.n);
        if (appear <= 0.01f) return;

        float e = 1f - (1f - appear) * (1f - appear);
        int px = center.b ? (int) (mc.getWindow().getScaledWidth() / 2f - w / 2f) : x;
        int py = y;
        var m = c.getMatrices();
        m.push();
        m.translate(px, py - (1f - e) * 26f, 0);
        m.scale((float) scale.n, (float) scale.n, 1f);

        int a = (int) (255 * e);
        Glass.rr(c, 0, 0, W, H, 10, (Math.max(0, (int) (0xD0 * e)) << 24) | 0x050608);
        Glass.outline(c, 0, 0, W, H, 10, ((int) (0x30 * e) << 24) | 0xFFFFFF);

        // equalizer
        double t = System.currentTimeMillis() / 1000.0;
        for (int i = 0; i < 3; i++) {
            int bh = playing && eq.b ? 3 + (int) (7 * (0.5 + 0.5 * Math.sin(t * (5 + i * 2.3) + i))) : 3;
            c.fill(10 + i * 4, 15 - bh, 12 + i * 4, 15, (a << 24) | 0x1ED760);
        }
        // tekst (marquee gdy za długi)
        int tx = 26;
        c.enableScissor((int) (px + tx * scale.n), 0, (int) (px + (tx + textMax) * scale.n), 10000);
        int off = 0;
        if (tw > textMax) {
            String key = full;
            if (!key.equals(shownKey)) { shownKey = key; keyChangedNs = ns; }
            double s = ((ns - keyChangedNs) / 1e9 * 25.0) % (tw + 30);
            off = (int) s;
            c.drawText(mc.textRenderer, full, tx - off + tw + 30, 6, (a << 24) | 0xFFFFFF, false);
        }
        c.drawText(mc.textRenderer, full, tx - off, 6, (a << 24) | (playing ? 0xFFFFFF : 0x9A9FAB), false);
        c.disableScissor();
        m.pop();
    }
}
