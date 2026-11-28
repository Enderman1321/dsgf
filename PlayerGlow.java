package pl.visualsy.plus.ext;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import pl.visualsy.plus.combat.CombatTracker;
import pl.visualsy.plus.core.ColorSet;
import pl.visualsy.plus.core.Module;
import pl.visualsy.plus.core.Setting;

/** Podświetla (outline) graczy. Używane przez MinecraftClientMixin / EntityMixin. */
public class PlayerGlow extends Module {
    public static PlayerGlow INSTANCE;

    public final Setting who    = mode("who", "Kogo świecić", 0, "Wszyscy", "Tylko cel", "Tylko w zasięgu");
    public final Setting range  = num("range", "Zasięg (m)", 64, 8, 256, 1);
    public final Setting self   = bool("self", "Świeć też mnie", false);
    public final Setting hpTint = bool("hptint", "Kolor wg HP", false);
    public final ColorSet color = color("color", "Kolor", 0.55, 0.9);

    public PlayerGlow() {
        super("playerglow", "Player Glow", "Podświetla graczy konturem (widocznym przez ściany).", Category.WORLD);
        INSTANCE = this;
    }

    public boolean shouldGlow(Entity e) {
        if (!enabled || !(e instanceof PlayerEntity p)) return false;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return false;
        if (p == mc.player) return self.b;
        switch (who.mode) {
            case 1: return p == CombatTracker.target;
            case 2: return mc.player.distanceTo(p) <= range.n;
            default: return true;
        }
    }

    public int colorFor(Entity e) {
        if (hpTint.b && e instanceof PlayerEntity p) {
            float f = Math.max(0f, Math.min(1f, p.getHealth() / Math.max(1f, p.getMaxHealth())));
            int r = (int) (255 * (1f - f)), g = (int) (255 * f);
            return (r << 16) | (g << 8) | 40;
        }
        return color.rgb() & 0xFFFFFF;
    }
}
