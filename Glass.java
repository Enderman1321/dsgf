package pl.visualsy.plus.ext;

import net.minecraft.client.gui.DrawContext;
import pl.visualsy.plus.core.Modules;

/** Własne rysowanie "szklanych" paneli (czarne, półprzezroczyste) – bez zależności od UI.* */
public final class Glass {
    public static final int BG = 0xA8050608, BG_HI = 0xB8161A20, BG_CARD = 0x90000000, BORDER = 0x2EFFFFFF, TEXT = 0xFFFFFFFF, DIM = 0xFF8D93A1;

    public static void rr(DrawContext c, int x, int y, int w, int h, int r, int col) {
        if (w <= 0 || h <= 0) return;
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
        if (r == 0) { c.fill(x, y, x + w, y + h, col); return; }
        for (int i = 0; i < r; i++) {
            double d = r - i - 0.5;
            int off = r - (int) Math.round(Math.sqrt(r * r - d * d));
            c.fill(x + off, y + i, x + w - off, y + i + 1, col);
            c.fill(x + off, y + h - i - 1, x + w - off, y + h - i, col);
        }
        c.fill(x, y + r, x + w, y + h - r, col);
    }

    public static void outline(DrawContext c, int x, int y, int w, int h, int r, int col) {
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
        c.fill(x + r, y, x + w - r, y + 1, col);
        c.fill(x + r, y + h - 1, x + w - r, y + h, col);
        c.fill(x, y + r, x + 1, y + h - r, col);
        c.fill(x + w - 1, y + r, x + w, y + h - r, col);
    }

    public static void panel(DrawContext c, int x, int y, int w, int h, int r) {
        rr(c, x, y, w, h, r, BG);
        outline(c, x, y, w, h, r, BORDER);
    }

    public static int accent(int a) { return Modules.gui.accent.argb(a); }

    public static void toggle(DrawContext c, int x, int y, boolean on) {
        rr(c, x, y, 22, 11, 5, on ? 0xFFFFFFFF : 0xFF3A3D45);
        rr(c, x + (on ? 12 : 2), y + 2, 7, 7, 3, on ? 0xFF000000 : 0xFFB5B9C4);
    }
    private Glass() {}
}
