package pl.visualsy.plus.ext;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import pl.visualsy.plus.core.Module;
import pl.visualsy.plus.core.Modules;
import pl.visualsy.plus.core.Setting;
import pl.visualsy.plus.hud.HudModule;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Lista włączonych modułów (szklane "pigułki", jak na filmiku). */
public class ModuleList extends HudModule {
    private final Setting sort   = mode("sort", "Sortowanie", 0, "Po długości", "Alfabetycznie");
    private final Setting bar    = bool("bar", "Kolorowy pasek z lewej", true);
    private final Setting hud    = bool("hud", "Pokaż moduły HUD", false);
    private final Setting scale  = num("scale", "Skala", 1.0, 0.7, 2.0, 0.05);

    public ModuleList() {
        super("modulelist", "Module List", "Lista włączonych modułów w szklanych panelach.", 6, 40);
        enabled = defEnabled = true;
    }

    @Override
    public void draw(DrawContext c, float td) {
        MinecraftClient mc = mc();
        List<Module> on = new ArrayList<>();
        for (Module m : Modules.ALL) {
            if (!m.enabled || m == this) continue;
            if (m.cat == Module.Category.SETTINGS) continue;
            if (!hud.b && (m.cat == Module.Category.HUD)) continue;
            on.add(m);
        }
        if (sort.mode == 0) on.sort(Comparator.comparingInt((Module m) -> -mc.textRenderer.getWidth(m.name)));
        else on.sort(Comparator.comparing(m -> m.name));

        int maxW = 60;
        for (Module m : on) maxW = Math.max(maxW, mc.textRenderer.getWidth(m.name) + 18);
        int rowH = 15, gap = 2;
        w = (int) (maxW * scale.n);
        h = (int) (Math.max(1, on.size()) * (rowH + gap) * scale.n);

        var mtx = c.getMatrices();
        mtx.push();
        mtx.translate(x, y, 0);
        mtx.scale((float) scale.n, (float) scale.n, 1f);
        int yy = 0;
        for (Module m : on) {
            int rw = mc.textRenderer.getWidth(m.name) + 18;
            Glass.rr(c, 0, yy, rw, rowH, 5, 0xB0000000);
            if (bar.b) Glass.rr(c, 3, yy + 3, 2, rowH - 6, 1, Glass.accent(255));
            c.drawText(mc.textRenderer, m.name, 9, yy + 4, 0xFFFFFFFF, false);
            yy += rowH + gap;
        }
        mtx.pop();
    }
}
