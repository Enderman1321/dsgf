package pl.visualsy.plus.ext;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import pl.visualsy.plus.core.ConfigManager;
import pl.visualsy.plus.core.Module;
import pl.visualsy.plus.core.Modules;
import pl.visualsy.plus.core.Setting;

import java.awt.Color;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Nowe ClickGUI: czarne, przezroczyste szkło + rozmyte tło, boczny pasek kategorii, siatka kart, strona ustawień. */
public class GlassGui extends Screen {
    private record Hit(int x, int y, int w, int h, boolean scrolled, Runnable r) {}
    private record Slider(Setting s, int x, int y, int w) {}

    private static final Path FAV_FILE = FabricLoader.getInstance().getConfigDir().resolve("visualsy_plus_favs.json");
    private static final Set<String> FAVS = new HashSet<>();
    private static boolean favsLoaded;

    private final List<Hit> hits = new ArrayList<>();
    private final List<Slider> sliders = new ArrayList<>();
    private Slider dragging;
    private final List<Module.Category> cats = Arrays.asList(Module.Category.values());
    private int tab = 0;               // 0 = wszystko, 1..n = kategorie, n+1 = configi
    private boolean favOnly;
    private String query = "";
    private Module openMod;
    private double scroll, scrollTarget;
    private int areaTop, areaBot;
    private float open;
    private String status = ""; private long statusAt;

    public GlassGui() {
        super(Text.literal("Visualsy+"));
        if (!favsLoaded) { favsLoaded = true; try {
            if (Files.exists(FAV_FILE)) new Gson().fromJson(Files.readString(FAV_FILE), JsonArray.class).forEach(e -> FAVS.add(e.getAsString()));
        } catch (Exception ignored) {} }
    }
    private void saveFavs() { try { JsonArray a = new JsonArray(); FAVS.forEach(a::add); Files.writeString(FAV_FILE, a.toString()); } catch (Exception ignored) {} }
    private void say(String s) { status = s; statusAt = System.currentTimeMillis(); }
    private int acc(int a) { return Glass.accent(a); }
    private boolean isConfigTab() { return tab == cats.size() + 1; }

    @Override public boolean shouldPause() { return false; }
    @Override public void renderBackground(DrawContext c, int mx, int my, float d) {
        super.renderBackground(c, mx, my, d);   // rozmycie + lekkie przyciemnienie (opcja "Menu background blur" w Minecraft)
    }
    private void text(DrawContext c, String s, int x, int y, int col) { c.drawText(textRenderer, s, x, y, col, false); }

    private List<Module> filtered() {
        List<Module> out = new ArrayList<>();
        String q = query.toLowerCase(Locale.ROOT);
        for (Module m : Modules.ALL) {
            if (tab >= 1 && tab <= cats.size() && m.cat != cats.get(tab - 1)) continue;
            if (favOnly && !FAVS.contains(m.id)) continue;
            if (!q.isEmpty() && !(m.name.toLowerCase(Locale.ROOT).contains(q) || m.desc.toLowerCase(Locale.ROOT).contains(q))) continue;
            out.add(m);
        }
        out.sort(Comparator.<Module>comparingInt(m -> FAVS.contains(m.id) ? 0 : 1).thenComparing(m -> m.name));
        return out;
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        renderBackground(c, mx, my, delta);
        open = Math.min(1f, open + delta * 0.14f);
        float e = 1f - (1f - open) * (1f - open);
        scroll += (scrollTarget - scroll) * Math.min(1f, delta * 0.35f);
        hits.clear(); sliders.clear();

        int ww = Math.min(width - 40, 640), wh = Math.min(height - 40, 350);
        int wx = (width - ww) / 2, wy = (height - wh) / 2 + (int) ((1f - e) * 14);
        Glass.panel(c, wx, wy, ww, wh, 12);

        // ===== pasek boczny =====
        int sw = 42;
        c.fill(wx + sw, wy + 10, wx + sw + 1, wy + wh - 10, 0x1FFFFFFF);
        text(c, "V+", wx + 13, wy + 12, acc(255));
        List<String> labels = new ArrayList<>();
        labels.add("Wszystko");
        for (Module.Category k : cats) labels.add(k.label);
        labels.add("Configi");
        int iy = wy + 36;
        for (int i = 0; i < labels.size(); i++) {
            boolean sel = i == tab;
            boolean hov = mx >= wx + 6 && mx < wx + sw - 6 && my >= iy && my < iy + 24;
            if (sel) Glass.rr(c, wx + 7, iy, sw - 14, 24, 6, 0x33FFFFFF);
            else if (hov) Glass.rr(c, wx + 7, iy, sw - 14, 24, 6, 0x18FFFFFF);
            String l = labels.get(i).substring(0, 1).toUpperCase(Locale.ROOT);
            text(c, l, wx + sw / 2 - textRenderer.getWidth(l) / 2, iy + 8, sel ? 0xFFFFFFFF : 0xFF8D93A1);
            final int idx = i;
            hits.add(new Hit(wx + 6, iy, sw - 12, 24, false, () -> { tab = idx; openMod = null; scroll = scrollTarget = 0; }));
            iy += 28;
            if (iy > wy + wh - 30) break;
        }

        int cx = wx + sw + 14, cw = ww - sw - 28;

        // ===== nagłówek =====
        String title = openMod != null ? openMod.name : labels.get(tab);
        List<Module> mods = filtered();
        int onCount = 0; for (Module m : mods) if (m.enabled) onCount++;
        if (openMod != null) {
            text(c, "‹", cx, wy + 17, 0xFFFFFFFF);
            hits.add(new Hit(cx - 4, wy + 10, 60, 22, false, () -> { openMod = null; scroll = scrollTarget = 0; }));
            text(c, title, cx + 10, wy + 17, 0xFFFFFFFF);
        } else {
            text(c, title, cx, wy + 17, 0xFFFFFFFF);
            if (!isConfigTab()) {
                String cnt = onCount + "/" + mods.size();
                int cwid = textRenderer.getWidth(cnt) + 10;
                int tw = textRenderer.getWidth(title);
                Glass.rr(c, cx + tw + 8, wy + 14, cwid, 14, 7, 0x33FFFFFF);
                text(c, cnt, cx + tw + 13, wy + 17, 0xFFB5B9C4);
            }
        }
        // wyszukiwarka
        int sx = wx + ww - 250, sy = wy + 10, sW = 190;
        Glass.rr(c, sx, sy, sW, 20, 10, 0x40FFFFFF);
        boolean caret = System.currentTimeMillis() / 500 % 2 == 0;
        String q = query.isEmpty() ? (isConfigTab() ? "Nazwa configu…" : "Szukaj…") : query + (caret ? "_" : "");
        text(c, q, sx + 10, sy + 6, query.isEmpty() ? 0xFF8D93A1 : 0xFFFFFFFF);
        // gwiazdka (ulubione) i X
        Glass.rr(c, sx + sW + 6, sy, 20, 20, 10, favOnly ? acc(140) : 0x40FFFFFF);
        text(c, favOnly ? "★" : "☆", sx + sW + 12, sy + 6, favOnly ? 0xFFFFD34D : 0xFFFFFFFF);
        hits.add(new Hit(sx + sW + 6, sy, 20, 20, false, () -> { favOnly = !favOnly; scroll = scrollTarget = 0; }));
        Glass.rr(c, sx + sW + 30, sy, 20, 20, 10, 0x40FFFFFF);
        text(c, "x", sx + sW + 37, sy + 6, 0xFFFFFFFF);
        hits.add(new Hit(sx + sW + 30, sy, 20, 20, false, this::close));

        areaTop = wy + 42; areaBot = wy + wh - 22;
        c.enableScissor(cx - 6, areaTop, cx + cw + 6, areaBot);
        int total;
        if (isConfigTab()) total = configs(c, cx, areaTop - (int) scroll, cw, mx, my);
        else if (openMod != null) total = settingsPage(c, openMod, cx, areaTop - (int) scroll, cw, mx, my);
        else total = grid(c, mods, cx, areaTop - (int) scroll, cw, mx, my);
        c.disableScissor();

        double max = Math.max(0, total - (areaBot - areaTop));
        scrollTarget = MathHelper.clamp(scrollTarget, 0, max);
        if (max > 0) {
            int th = Math.max(16, (int) ((areaBot - areaTop) * (areaBot - areaTop) / (double) total));
            int ty = areaTop + (int) ((areaBot - areaTop - th) * (scroll / max));
            Glass.rr(c, wx + ww - 10, ty, 3, th, 1, 0x66FFFFFF);
        }
        boolean showStatus = System.currentTimeMillis() - statusAt < 2500;
        text(c, showStatus ? status : "RShift / ESC – zamknij   •   Pisz, aby szukać", cx, wy + wh - 16, showStatus ? acc(255) : 0xFF5E6371);
    }

    // ---------- siatka kart ----------
    private int grid(DrawContext c, List<Module> mods, int cx, int y0, int cw, int mx, int my) {
        int cardW = (cw - 8) / 2, cardH = 38, gap = 6;
        for (int i = 0; i < mods.size(); i++) {
            Module m = mods.get(i);
            int x = cx + (i % 2) * (cardW + 8), y = y0 + (i / 2) * (cardH + gap);
            boolean hov = mx >= x && mx < x + cardW && my >= y && my < y + cardH && my > areaTop && my < areaBot;
            Glass.rr(c, x, y, cardW, cardH, 8, hov ? 0x70202228 : Glass.BG_CARD);
            Glass.outline(c, x, y, cardW, cardH, 8, hov ? 0x40FFFFFF : 0x18FFFFFF);
            // ikona (4 rombowe kropki jak na wzorze)
            int ix = x + 12, iy = y + 15;
            int ic = m.enabled ? 0xFFFFFFFF : 0xFF9AA0AE;
            c.fill(ix + 3, iy, ix + 7, iy + 4, ic); c.fill(ix, iy + 3, ix + 4, iy + 7, ic);
            c.fill(ix + 6, iy + 3, ix + 10, iy + 7, ic); c.fill(ix + 3, iy + 6, ix + 7, iy + 10, ic);
            text(c, textRenderer.trimToWidth(m.name, cardW - 100), x + 30, y + 9, 0xFFFFFFFF);
            text(c, textRenderer.trimToWidth(m.desc, cardW - 90), x + 30, y + 21, 0xFF8D93A1);
            // gwiazdka, strzałka, przełącznik
            boolean fav = FAVS.contains(m.id);
            int rx = x + cardW - 10;
            Glass.toggle(c, rx - 22, y + 13, m.enabled);
            hits.add(new Hit(rx - 24, y + 10, 26, 18, true, m::toggle));
            text(c, ">", rx - 38, y + 15, 0xFFB5B9C4);
            hits.add(new Hit(rx - 44, y + 8, 18, 22, true, () -> { openMod = m; scroll = scrollTarget = 0; }));
            if (fav || hov) text(c, fav ? "★" : "☆", rx - 54, y + 15, fav ? 0xFFFFD34D : 0xFF6E7380);
            hits.add(new Hit(rx - 58, y + 8, 14, 22, true, () -> { if (!FAVS.remove(m.id)) FAVS.add(m.id); saveFavs(); }));
            hits.add(new Hit(x, y, cardW - 60, cardH, true, m::toggle));
        }
        if (mods.isEmpty()) text(c, favOnly ? "Brak ulubionych – kliknij ☆ przy module." : "Nic nie znaleziono.", cx, y0 + 6, 0xFF8D93A1);
        return ((mods.size() + 1) / 2) * (cardH + gap);
    }

    // ---------- ustawienia modułu ----------
    private int settingsPage(DrawContext c, Module m, int x, int y0, int w, int mx, int my) {
        int y = y0;
        text(c, textRenderer.trimToWidth(m.desc, w), x, y, 0xFF8D93A1); y += 16;
        // włącznik modułu
        Glass.rr(c, x, y, w, 26, 8, Glass.BG_CARD); Glass.outline(c, x, y, w, 26, 8, 0x18FFFFFF);
        text(c, "Włączony", x + 10, y + 9, 0xFFFFFFFF);
        Glass.toggle(c, x + w - 32, y + 7, m.enabled);
        hits.add(new Hit(x, y, w, 26, true, m::toggle));
        y += 34;
        for (Setting s : m.settings) {
            switch (s.type) {
                case BOOL -> {
                    text(c, s.label, x + 4, y + 3, 0xFFDDDDDD);
                    Glass.toggle(c, x + w - 26, y + 1, s.b);
                    hits.add(new Hit(x, y, w, 16, true, () -> s.b = !s.b));
                    y += 20;
                }
                case NUM -> {
                    text(c, s.label, x + 4, y, 0xFFDDDDDD);
                    String v = s.display();
                    text(c, v, x + w - 4 - textRenderer.getWidth(v), y, 0xFF9AA0B0);
                    int by = y + 13, bw = w - 8;
                    String lb = s.label.toLowerCase(Locale.ROOT);
                    boolean hue = lb.contains("hue") || lb.contains("odcie");
                    if (hue) for (int k = 0; k < bw; k++) c.fill(x + 4 + k, by, x + 5 + k, by + 5, 0xFF000000 | Color.HSBtoRGB(k / (float) bw, 0.85f, 1f));
                    else { Glass.rr(c, x + 4, by, bw, 5, 2, 0x55FFFFFF); Glass.rr(c, x + 4, by, Math.max(4, (int) (bw * s.fraction())), 5, 2, 0xFFFFFFFF); }
                    int kx = x + 4 + (int) (bw * s.fraction());
                    Glass.rr(c, MathHelper.clamp(kx - 3, x + 4, x + 4 + bw - 6), by - 2, 6, 9, 3, 0xFFFFFFFF);
                    sliders.add(new Slider(s, x + 4, by, bw));
                    y += 26;
                }
                case MODE -> {
                    text(c, s.label, x + 4, y, 0xFFDDDDDD); y += 13;
                    int cols = 3, tw = (w - 8 - (cols - 1) * 4) / cols, th = 18;
                    for (int k = 0; k < s.modes.length; k++) {
                        int tx = x + 4 + (k % cols) * (tw + 4), ty = y + (k / cols) * (th + 4);
                        boolean on = s.mode == k;
                        Glass.rr(c, tx, ty, tw, th, 6, on ? 0x55FFFFFF : 0x22FFFFFF);
                        if (on) Glass.outline(c, tx, ty, tw, th, 6, 0xAAFFFFFF);
                        String n = textRenderer.trimToWidth(s.modes[k], tw - 8);
                        text(c, n, tx + (tw - textRenderer.getWidth(n)) / 2, ty + 5, on ? 0xFFFFFFFF : 0xFFB0B5C2);
                        final int kk = k;
                        hits.add(new Hit(tx, ty, tw, th, true, () -> s.mode = kk));
                    }
                    y += ((s.modes.length + cols - 1) / cols) * (th + 4) + 4;
                }
            }
        }
        return y - y0;
    }

    // ---------- configi ----------
    private int configs(DrawContext c, int x, int y0, int w, int mx, int my) {
        int y = y0, bw = (w - 12) / 3;
        btn(c, "Zapisz jako \"" + (query.isEmpty() ? "…" : query) + "\"", x, y, bw, mx, my, () -> {
            if (query.isBlank()) say("Wpisz nazwę w polu wyszukiwania"); else say(ConfigManager.saveNamed(query.trim()) ? "Zapisano: " + query.trim() : "Błąd zapisu"); });
        btn(c, "Eksport → schowek", x + bw + 6, y, bw, mx, my, () -> { MinecraftClient.getInstance().keyboard.setClipboard(ConfigManager.export()); say("Skopiowano kod do schowka"); });
        btn(c, "Import ← schowek", x + 2 * (bw + 6), y, bw, mx, my, () -> say(ConfigManager.importCode(MinecraftClient.getInstance().keyboard.getClipboard()) ? "Zaimportowano config" : "Nieprawidłowy kod"));
        y += 30;
        for (String name : ConfigManager.list()) {
            if (!query.isEmpty() && !name.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT))) continue;
            Glass.rr(c, x, y, w, 26, 8, Glass.BG_CARD); Glass.outline(c, x, y, w, 26, 8, 0x18FFFFFF);
            text(c, name, x + 12, y + 9, 0xFFFFFFFF);
            btn(c, "Wczytaj", x + w - 124, y + 4, 56, 18, mx, my, () -> say(ConfigManager.loadNamed(name) ? "Wczytano: " + name : "Błąd"));
            btn(c, "Usuń", x + w - 64, y + 4, 54, 18, mx, my, () -> say(ConfigManager.deleteNamed(name) ? "Usunięto: " + name : "Błąd"));
            y += 32;
        }
        return y - y0;
    }
    private void btn(DrawContext c, String l, int x, int y, int w, int mx, int my, Runnable r) { btn(c, l, x, y, w, 22, mx, my, r); }
    private void btn(DrawContext c, String l, int x, int y, int w, int h, int mx, int my, Runnable r) {
        boolean hov = mx >= x && mx < x + w && my >= y && my < y + h && my > areaTop && my < areaBot;
        Glass.rr(c, x, y, w, h, 7, hov ? 0x55FFFFFF : 0x30FFFFFF);
        String t = textRenderer.trimToWidth(l, w - 6);
        text(c, t, x + (w - textRenderer.getWidth(t)) / 2, y + (h - 8) / 2, 0xFFFFFFFF);
        hits.add(new Hit(x, y, w, h, true, r));
    }

    // ---------- wejście ----------
    @Override public boolean mouseClicked(double mx, double my, int btn) {
        for (Slider s : sliders)
            if (my > areaTop && my < areaBot && mx >= s.x - 2 && mx <= s.x + s.w + 2 && my >= s.y - 4 && my <= s.y + 10) {
                dragging = s; s.s.setFraction((mx - s.x) / s.w); return true;
            }
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (h.scrolled && (my <= areaTop || my >= areaBot)) continue;
            if (mx >= h.x && mx < h.x + h.w && my >= h.y && my < h.y + h.h) { h.r.run(); return true; }
        }
        return super.mouseClicked(mx, my, btn);
    }
    @Override public boolean mouseDragged(double mx, double my, int b, double dx, double dy) {
        if (dragging != null) { dragging.s.setFraction((mx - dragging.x) / dragging.w); return true; }
        return super.mouseDragged(mx, my, b, dx, dy);
    }
    @Override public boolean mouseReleased(double mx, double my, int b) { dragging = null; return super.mouseReleased(mx, my, b); }
    @Override public boolean mouseScrolled(double mx, double my, double h, double v) { scrollTarget -= v * 26; return true; }
    @Override public boolean charTyped(char ch, int m) { if (ch >= 32) { query += ch; scroll = scrollTarget = 0; return true; } return false; }
    @Override public boolean keyPressed(int key, int sc, int mods) {
        if (key == 259 && !query.isEmpty()) { query = query.substring(0, query.length() - 1); return true; }
        if (key == 344 /* RShift */) { close(); return true; }
        return super.keyPressed(key, sc, mods);
    }
}
