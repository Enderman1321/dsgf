package pl.visualsy.plus.ext;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.MathHelper;
import pl.visualsy.plus.combat.CombatTracker;
import pl.visualsy.plus.core.Modules;
import pl.visualsy.plus.core.Setting;
import pl.visualsy.plus.core.UI;
import pl.visualsy.plus.gui.HudEditor;
import pl.visualsy.plus.hud.HudModule;

/** Ulepszone okienko celu: HP + absorpcja + zbroja z wytrzymałością + itemy w rękach + ping + Twoje zasoby. */
public class TargetHudPlus extends HudModule {
    private final Setting hold     = num("hold", "Czas wyświetlania (s)", 4, 1, 15, 0.5);
    private final Setting range    = num("range", "Zasięg (m)", 32, 4, 128, 1);
    private final Setting scale    = num("scale", "Skala", 1.0, 0.6, 2.0, 0.05);
    private final Setting onLook   = bool("look", "Pokaż gdy patrzę na gracza", true);
    private final Setting head     = bool("head", "Głowa", true);
    private final Setting armor    = bool("armor", "Zbroja + wytrzymałość", true);
    private final Setting hands    = bool("hands", "Itemy w rękach", true);
    private final Setting ping     = bool("ping", "Ping", true);
    private final Setting dist     = bool("dist", "Dystans", true);
    private final Setting trail    = bool("trail", "Animacja obrażeń", true);
    private final Setting stock    = bool("stock", "Moje zasoby (golda/totemy/perły/splashe)", true);

    private float shownHp = -1, trailHp = -1, appear = 0;
    private LivingEntity last;
    private long lastNs = System.nanoTime();

    public TargetHudPlus() {
        super("targethudplus", "Target HUD+", "HP, absorpcja, zbroja, ręce, ping i Twoje zasoby.", 260, 12);
    }

    private LivingEntity pick(MinecraftClient mc) {
        long now = System.currentTimeMillis();
        LivingEntity t = CombatTracker.target;
        if (t != null && t.isAlive() && !t.isRemoved() && now - CombatTracker.targetTime < hold.n * 1000
                && mc.player.distanceTo(t) <= range.n) return t;
        if (onLook.b && mc.crosshairTarget != null && mc.crosshairTarget.getType() == HitResult.Type.ENTITY
                && ((EntityHitResult) mc.crosshairTarget).getEntity() instanceof PlayerEntity p
                && mc.player.distanceTo(p) <= range.n) return p;
        return null;
    }

    private static int hpRgb(float f) {
        f = MathHelper.clamp(f, 0f, 1f);
        int r = (int) (230 * Math.min(1f, (1f - f) * 2f + 0.15f));
        int g = (int) (220 * Math.min(1f, f * 2f));
        return (r << 16) | (g << 8) | 60;
    }

    @Override
    public void draw(DrawContext ctx, float tickDelta) {
        MinecraftClient mc = mc();
        if (mc.player == null) return;
        boolean editing = mc.currentScreen instanceof HudEditor;
        LivingEntity t = pick(mc);
        if (t == null && editing) t = mc.player;

        long ns = System.nanoTime();
        float dt = Math.min(0.1f, (ns - lastNs) / 1e9f);
        lastNs = ns;
        appear = MathHelper.clamp(appear + (t != null ? dt * 6f : -dt * 6f), 0f, 1f);
        if (t != null) last = t;
        if (appear <= 0.01f || last == null) { w = 170; h = 70; return; }
        LivingEntity e = last;

        float maxHp = Math.max(1f, e.getMaxHealth());
        float hp = Math.max(0f, e.getHealth());
        float abs = e.getAbsorptionAmount();
        if (shownHp < 0) { shownHp = hp; trailHp = hp; }
        shownHp += (hp - shownHp) * Math.min(1f, dt * 12f);
        if (trailHp < shownHp) trailHp = shownHp;
        else trailHp += (shownHp - trailHp) * Math.min(1f, dt * 2.5f);

        int W = 170, H = 34 + (armor.b || hands.b ? 22 : 0) + (stock.b ? 14 : 0);
        w = (int) (W * scale.n); h = (int) (H * scale.n);

        var m = ctx.getMatrices();
        m.push();
        m.translate(x, y, 0);
        m.scale((float) scale.n, (float) scale.n, 1f);
        float pop = UI.easeOutBack(appear);
        m.translate(W / 2f, H / 2f, 0);
        m.scale(0.85f + 0.15f * pop, 0.85f + 0.15f * pop, 1f);
        m.translate(-W / 2f, -H / 2f, 0);

        Modules.style.panel(ctx, 0, 0, W, H);

        int tx = 6;
        if (head.b && e instanceof net.minecraft.client.network.AbstractClientPlayerEntity ap) {
            PlayerSkinDrawer.draw(ctx, ap.getSkinTextures(), 5, 5, 24);
            tx = 34;
        }
        String name = e.getName().getString();
        if (name.length() > 16) name = name.substring(0, 16);
        UI.text(ctx, name, tx, 6, 0xFFFFFFFF, true);

        StringBuilder info = new StringBuilder();
        if (dist.b) info.append(String.format("%.1fm", mc.player.distanceTo(e)));
        if (ping.b && e instanceof PlayerEntity p) {
            PlayerListEntry le = mc.getNetworkHandler() != null ? mc.getNetworkHandler().getPlayerListEntry(p.getUuid()) : null;
            if (le != null) { if (info.length() > 0) info.append("  "); info.append(le.getLatency()).append("ms"); }
        }
        if (info.length() > 0) UI.text(ctx, info.toString(), W - 6 - UI.w(info.toString()), 6, 0xFFAAAAAA, true);

        // pasek HP
        int bx = tx, by = 19, bw = W - tx - 6, bh = 9;
        ctx.fill(bx, by, bx + bw, by + bh, 0x66000000);
        int trailW = (int) (bw * MathHelper.clamp(trailHp / maxHp, 0f, 1f));
        int hpW = (int) (bw * MathHelper.clamp(shownHp / maxHp, 0f, 1f));
        if (trail.b && trailW > hpW) ctx.fill(bx + hpW, by, bx + trailW, by + bh, 0xCCFFFFFF);
        int col = hpRgb(shownHp / maxHp);
        ctx.fillGradient(bx, by, bx + hpW, by + bh, 0xFF000000 | col, 0xFF000000 | (col & 0xFEFEFE) >> 1);
        if (abs > 0) {
            int aw = (int) (bw * MathHelper.clamp(abs / maxHp, 0f, 1f));
            ctx.fill(bx, by + bh - 2, bx + aw, by + bh, 0xFFFFC400);
        }
        String hpTxt = String.format("%.1f", hp) + (abs > 0 ? " +" + String.format("%.0f", abs) : "");
        UI.text(ctx, hpTxt, bx + bw / 2 - UI.w(hpTxt) / 2, by + 1, 0xFFFFFFFF, true);

        int ry = 34;
        if (armor.b || hands.b) {
            int ix = 6;
            if (armor.b) {
                for (EquipmentSlot s : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                    ItemStack st = e.getEquippedStack(s);
                    item(ctx, st, ix, ry);
                    ix += 19;
                }
            }
            if (hands.b) {
                ix = W - 6 - 19 * 2;
                item(ctx, e.getMainHandStack(), ix, ry);
                item(ctx, e.getOffHandStack(), ix + 19, ry);
            }
            ry += 22;
        }
        if (stock.b) {
            PlayerInventory inv = mc.player.getInventory();
            int g = count(inv, Items.GOLDEN_APPLE), eg = count(inv, Items.ENCHANTED_GOLDEN_APPLE),
                tt = count(inv, Items.TOTEM_OF_UNDYING), pr = count(inv, Items.ENDER_PEARL),
                sp = count(inv, Items.SPLASH_POTION);
            String s = "Ty:  gapple " + (g + eg) + "  totem " + tt + "  perły " + pr + "  splash " + sp;
            UI.text(ctx, s, 6, ry, 0xFFBBBBBB, true);
        }
        m.pop();
    }

    private static int count(PlayerInventory inv, Item item) {
        int n = 0;
        for (int i = 0; i < inv.size(); i++) { ItemStack s = inv.getStack(i); if (s.isOf(item)) n += s.getCount(); }
        return n;
    }

    private void item(DrawContext ctx, ItemStack st, int ix, int iy) {
        ctx.fill(ix - 1, iy - 1, ix + 17, iy + 17, 0x33000000);
        if (st.isEmpty()) return;
        ctx.drawItem(st, ix, iy);
        ctx.drawStackOverlay(mc().textRenderer, st, ix, iy);
        if (st.isDamageable() && st.getMaxDamage() > 0) {
            float f = 1f - (float) st.getDamage() / st.getMaxDamage();
            ctx.fill(ix, iy + 16, ix + (int) (16 * f), iy + 17, 0xFF000000 | hpRgb(f));
        }
    }
}
