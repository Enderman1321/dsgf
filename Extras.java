package pl.visualsy.plus.ext;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;
import pl.visualsy.plus.core.Modules;

public final class Extras implements net.fabricmc.api.ClientModInitializer {
    private static KeyBinding cosmeticsKey;

    @Override public void onInitializeClient() { init(); }

    public static void init() {
        Modules.ALL.add(new PlayerGlow());
        Modules.ALL.add(new TargetHudPlus());
        Modules.ALL.add(new MediaHud());
        Modules.ALL.add(new ModuleList());

        cosmeticsKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.visualsy_plus.cosmetics", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_K, "key.categories.visualsy_plus"));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (cosmeticsKey.wasPressed()) {
                if (mc.currentScreen == null && mc.player != null) mc.setScreen(new CosmeticsScreen());
            }
        });
    }
}
