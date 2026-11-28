package pl.visualsy.plus.ext;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.option.Perspective;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import pl.visualsy.plus.core.Module;
import pl.visualsy.plus.core.Modules;
import pl.visualsy.plus.core.Setting;

import java.awt.Color;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Nowy ekran wyboru kosmetyków. Świat renderuje się z tyłu w trzeciej osobie,
 * więc skrzydła/peleryny/ogony widać NA ŻYWO na własnej postaci.
 */
public class CosmeticsScreen extends Screen {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("visualsy_plus_cosmetics.json");
    private static final Set<String> EXTRA = Set.of("halo", "chinahat", "trails", "jumpcircles", "jumpparticles");

    private record Hit(int x, int y, int w, int h, Runnable r) {}
    private record Slider(Setting s, int x, int y, int w) {}

    private final List<Hit> hits = new ArrayList<>();
    private final List<Slider> sliders = new ArrayList<>();
    private Slider dragging;
    private final Set<String> favs = new HashSet<>();
    private final JsonObject presets = new JsonObject();
    private Perspective prevPerspective;
    private String query = "";
    private Module selected;
    private double scroll, scrollTarget;
    private String status = ""; private long statusAt;
    private float open;

    public CosmeticsScreen() {
        super(Text.literal("Kosmetyki"));
        loadStore();
        List<Module> mods = mods();
        if (!mods.isEmpty()) selected = mods.get(0);
    }

    // ---------- dane ----------
    private List<Module> mods() {
        List<Module> out = new ArrayList<>();
        for (Module m : Modules.ALL)
            if (m.cat == Module.Category.COSMETICS || EXTRA.contains(m.id.toLowerCase(Locale.ROOT)))
                if (query.isEmpty() || m.name.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT))
                        || m.desc.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT))) out.add(m);
        out.sort(Comparator.<Module>comparingInt(m -> favs.contains(m.id) ? 0 : 1).thenComparing(m -> m.name));
        return out;
    }

    private void loadStore() {
        try {
            if (!Files.exists(FILE)) return;
            JsonObject o = GSON.fromJson(Files.readString(FILE), JsonObject.class);
            if (o.has("fav")) o.getAsJsonArray("fav").forEach(e -> favs.add(e.getAsString()));
            if (o.has("presets")) for (var en : o.getAsJsonObject("presets").entrySet()) presets.add(en.getKey(), en.getValue());
        } catch (Exception ignored) {}
    }
    private void saveStore() {
        try {
            JsonObject o = new JsonObject();
            JsonArray a = new JsonArray(); favs.forEach(a::add);
            o.add("fav", a); o.add("presets", presets);
            Files.writeString(FILE, GSON.toJson(o));
        } catch (Exception ignored) {}
    }
    private void say(String s) { status = s; statusAt = System.currentTimeMillis(); }

    private List<Module> cosmetics() {
        List<Module> l = new ArrayList<>();
        for (Module m : Modules.ALL)
            if (m.cat == Module.Category.COSMETICS || EXTRA.contains(m.id.toLowerCase(Locale.ROOT))) l.add(m);
        return l;
    }
    private void savePreset(int i) {
        JsonObject o = new JsonObject();
        for (Module m : cosmetics()) o.add(m.id, m.save(false));
        presets.add("slot" + i, o); saveStore(); say("Zapisano preset " + i);
    }
    private void loadPreset(int i) {
        if (!presets.has("slot" + i)) { say("Preset " + i + " jest pusty (Shift+klik = zapisz)"); return; }
        JsonObject o = presets.getAsJsonObject("slot" + i);
        for (Module m : cosmetics()) if (o.has(m.id)) m.load(o.getAsJsonObject(m.id));
        say("Wczytano preset " + i);
    }
    private void randomize(Module m) {
        Random r = new Random();
        for (Setting s : m.settings) {
            switch (s.type) {
                case BOOL -> { if (!s.label.toLowerCase().contains("rainbow")) s.b = r.nextBoolean(); }
                case NUM -> s.setFraction(r.nextDouble());
                case MODE -> s.mode = r.nextInt(s.modes.length);
            }
        }
        say("Wylosowano: " + m.name);
    }

    // ---------- cykl życia ----------
    @Override protected void init() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (prevPerspective == null) {
            prevPerspective = mc.options.getPerspective();
            mc.options.setPerspective(Perspective.THIRD_PERSON_BACK);
        }
    }
    @Override public void removed() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (prevPerspective != null) mc.options.setPerspective(prevPerspective);
        saveStore();
    }
    @Override public boolean shouldPause() { return false; }
    @Override public void renderBackground(DrawContext ctx, int mx, int my, float d) { /* bez rozmycia – widać postać */ }

    // ---------- render ----------
    private void text(DrawContext c, String s, int x, int y, int col) { c.drawText(textRenderer, s, x, y, col, true); }
    private int acc(int a) { return Modules.gui.accent.argb(a); }

    private void button(DrawContext c, String label, int x, int y, int w, int h, int mx, int my, Runnable r) {
        boolean hov = mx >= x && mx < x + w && my >= y && my < y + h;
        Glass.rr(c, x, y, w, h, 3, hov ? 0xFF3A3F4B : 0xFF272B34);
        text(c, label, x + (w - textRenderer.getWidth(label)) / 2, y + (h - 8) / 2, 0xFFFFFFFF);
        hits.add(new Hit(x, y, w, h, r));
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        open = Math.min(1f, open + delta * 0.12f);
        scroll += (scrollTarget - scroll) * Math.min(1f, delta * 0.35f);
        hits.clear(); sliders.clear();

        int PW = 310, px = width - PW - 10 + (int) ((1f - (1f - (1f - open) * (1f - open) * (1f - open))) * 40), py = 10, ph = height - 20;
        Glass.rr(c, px, py, PW, ph, 8, 0xB0050608);
        Glass.rr(c, px, py, PW, 3, 2, acc(255));

        text(c, "Kosmetyki", px + 12, py + 12, 0xFFFFFFFF);
        // wyszukiwarka
        int sx = px + 90, sw = PW - 102;
        Glass.rr(c, sx, py + 8, sw, 16, 3, 0xFF1D2027);
        text(c, query.isEmpty() ? "Szukaj… (pisz)" : query + (System.currentTimeMillis() / 500 % 2 == 0 ? "_" : ""),
             sx + 6, py + 12, query.isEmpty() ? 0xFF6E7380 : 0xFFFFFFFF);

        // karty modułów (kafelki 2 kolumny)
        List<Module> mods = mods();
        int cy = py + 34, cw = (PW - 30) / 2, chh = 34;
        for (int i = 0; i < mods.size(); i++) {
            Module m = mods.get(i);
            int cx = px + 12 + (i % 2) * (cw + 6), yy = cy + (i / 2) * (chh + 6);
            boolean sel = m == selected;
            boolean hov = mx >= cx && mx < cx + cw && my >= yy && my < yy + chh;
            Glass.rr(c, cx, yy, cw, chh, 5, sel ? 0xFF262B36 : hov ? 0xFF20242C : 0xFF1A1D24);
            if (sel) Glass.outline(c, cx, yy, cw, chh, 5, acc(255));
            text(c, m.name, cx + 7, yy + 6, 0xFFFFFFFF);
            text(c, m.enabled ? "WŁĄCZONY" : "wyłączony", cx + 7, yy + 19, m.enabled ? acc(255) : 0xFF7B8090);
            // gwiazdka
            boolean fav = favs.contains(m.id);
            text(c, fav ? "★" : "☆", cx + cw - 13, yy + 5, fav ? 0xFFFFC400 : 0xFF6E7380);
            hits.add(new Hit(cx + cw - 16, yy, 16, 16, () -> { if (!favs.remove(m.id)) favs.add(m.id); saveStore(); }));
            // przełącznik
            int tx = cx + cw - 26, ty = yy + 19;
            Glass.rr(c, tx, ty, 20, 9, 4, m.enabled ? acc(255) : 0xFF3A3F4B);
            Glass.rr(c, tx + (m.enabled ? 12 : 2), ty + 1, 7, 7, 3, 0xFFFFFFFF);
            hits.add(new Hit(tx - 2, ty - 2, 24, 13, m::toggle));
            hits.add(new Hit(cx, yy, cw - 26, chh, () -> { selected = m; scroll = scrollTarget = 0; }));
        }
        int rows = (mods.size() + 1) / 2;
        int top = cy + rows * (chh + 6) + 4;

        // panel ustawień wybranego kosmetyku
        int bottom = py + ph - 58;
        if (selected != null) {
            Glass.rr(c, px + 12, top, PW - 24, bottom - top, 5, 0xFF191C22);
            text(c, selected.name, px + 20, top + 6, 0xFFFFFFFF);
            text(c, textRenderer.trimToWidth(selected.desc, PW - 50), px + 20, top + 17, 0xFF7B8090);

            int ix = px + 20, iw = PW - 40, areaTop = top + 30, areaBot = bottom - 4;
            c.enableScissor(px + 12, areaTop, px + PW - 12, areaBot);
            int y = areaTop - (int) scroll;
            int total = 0;
            for (Setting s : selected.settings) {
                int used;
                switch (s.type) {
                    case BOOL -> {
                        used = 18;
                        boolean on = s.b;
                        text(c, s.label, ix, y + 3, 0xFFDDDDDD);
                        Glass.rr(c, ix + iw - 22, y + 2, 22, 11, 5, on ? acc(255) : 0xFF3A3F4B);
                        Glass.rr(c, ix + iw - 22 + (on ? 12 : 2), y + 3, 9, 9, 4, 0xFFFFFFFF);
                        if (y + 15 > areaTop && y < areaBot) hits.add(new Hit(ix, y, iw, 15, () -> s.b = !s.b));
                    }
                    case NUM -> {
                        used = 26;
                        text(c, s.label, ix, y + 1, 0xFFDDDDDD);
                        String v = s.display();
                        text(c, v, ix + iw - textRenderer.getWidth(v), y + 1, 0xFF9AA0B0);
                        int by = y + 14;
                        boolean hue = s.label.toLowerCase().contains("hue") || s.label.toLowerCase().contains("odcie");
                        if (hue) for (int k = 0; k < iw; k++) c.fill(ix + k, by, ix + k + 1, by + 6, 0xFF000000 | Color.HSBtoRGB(k / (float) iw, 0.9f, 1f));
                        else Glass.rr(c, ix, by, iw, 6, 3, 0xFF2A2E38);
                        int fw = (int) (iw * s.fraction());
                        if (!hue) Glass.rr(c, ix, by, Math.max(4, fw), 6, 3, acc(255));
                        Glass.rr(c, ix + MathHelper.clamp(fw - 3, 0, iw - 6), by - 2, 6, 10, 3, 0xFFFFFFFF);
                        if (y + 24 > areaTop && y < areaBot) sliders.add(new Slider(s, ix, by, iw));
                    }
                    case MODE -> {
                        // kafelki wyboru stylu
                        text(c, s.label, ix, y + 1, 0xFFDDDDDD);
                        int cols = 2, tw = (iw - 4) / cols, th = 18, ty0 = y + 13;
                        for (int k = 0; k < s.modes.length; k++) {
                            int tx = ix + (k % cols) * (tw + 4), ty = ty0 + (k / cols) * (th + 4);
                            boolean on = s.mode == k;
                            boolean hov = mx >= tx && mx < tx + tw && my >= ty && my < ty + th && my > areaTop && my < areaBot;
                            Glass.rr(c, tx, ty, tw, th, 4, on ? acc(110) : hov ? 0xFF2D323D : 0xFF22262E);
                            if (on) Glass.outline(c, tx, ty, tw, th, 4, acc(255));
                            String n = textRenderer.trimToWidth(s.modes[k], tw - 8);
                            text(c, n, tx + (tw - textRenderer.getWidth(n)) / 2, ty + 5, on ? 0xFFFFFFFF : 0xFFB0B5C2);
                            final int kk = k;
                            if (ty + th > areaTop && ty < areaBot) hits.add(new Hit(tx, ty, tw, th, () -> s.mode = kk));
                        }
                        used = 13 + ((s.modes.length + cols - 1) / cols) * (th + 4) + 4;
                    }
                    default -> used = 0;
                }
                y += used; total += used;
            }
            c.disableScissor();
            double maxScroll = Math.max(0, total - (areaBot - areaTop));
            scrollTarget = MathHelper.clamp(scrollTarget, 0, maxScroll);
            if (maxScroll > 0) {
                int th2 = Math.max(14, (int) ((areaBot - areaTop) * (areaBot - areaTop) / (double) total));
                int ty2 = areaTop + (int) ((areaBot - areaTop - th2) * (scroll / maxScroll));
                Glass.rr(c, px + PW - 16, ty2, 3, th2, 1, 0x66FFFFFF);
            }
        }

        // przyciski dołu
        int by = py + ph - 50, bw = (PW - 36) / 3;
        button(c, "Losuj", px + 12, by, bw, 16, mx, my, () -> { if (selected != null) randomize(selected); });
        button(c, "Reset", px + 18 + bw, by, bw, 16, mx, my, () -> { if (selected != null) { selected.resetAll(); say("Zresetowano " + selected.name); } });
        button(c, "Wyłącz wszystko", px + 24 + 2 * bw, by, bw, 16, mx, my, () -> { for (Module m : cosmetics()) if (m.enabled) m.toggle(); say("Wyłączono kosmetyki"); });
        text(c, "Presety:", px + 12, by + 24, 0xFF9AA0B0);
        for (int i = 1; i <= 3; i++) {
            final int slot = i;
            button(c, String.valueOf(i), px + 60 + (i - 1) * 30, by + 20, 26, 16, mx, my,
                   () -> { if (hasShiftDown()) savePreset(slot); else loadPreset(slot); });
        }
        text(c, "Shift+klik = zapisz", px + 156, by + 24, 0xFF6E7380);
        if (System.currentTimeMillis() - statusAt < 2500) text(c, status, px + 12, py + ph - 12, acc(255));
        else text(c, "K / ESC – zamknij", px + 12, py + ph - 12, 0xFF5A5F6C);
    }

    // ---------- wejście ----------
    @Override public boolean mouseClicked(double mx, double my, int btn) {
        for (Slider s : sliders)
            if (mx >= s.x - 2 && mx <= s.x + s.w + 2 && my >= s.y - 4 && my <= s.y + 10) {
                dragging = s; s.s.setFraction((mx - s.x) / s.w); return true;
            }
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (mx >= h.x && mx < h.x + h.w && my >= h.y && my < h.y + h.h) { h.r.run(); return true; }
        }
        return super.mouseClicked(mx, my, btn);
    }
    @Override public boolean mouseDragged(double mx, double my, int btn, double dx, double dy) {
        if (dragging != null) { dragging.s.setFraction((mx - dragging.x) / dragging.w); return true; }
        return super.mouseDragged(mx, my, btn, dx, dy);
    }
    @Override public boolean mouseReleased(double mx, double my, int btn) { dragging = null; return super.mouseReleased(mx, my, btn); }
    @Override public boolean mouseScrolled(double mx, double my, double h, double v) { scrollTarget -= v * 24; return true; }
    @Override public boolean charTyped(char ch, int mods) { if (ch >= 32) { query += ch; scroll = scrollTarget = 0; return true; } return false; }
    @Override public boolean keyPressed(int key, int sc, int mods) {
        if (key == 259 && !query.isEmpty()) { query = query.substring(0, query.length() - 1); return true; } // backspace
        return super.keyPressed(key, sc, mods);
    }
}
