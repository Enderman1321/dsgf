package pl.visualsy.plus.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import pl.visualsy.plus.ext.GlassGui;
import pl.visualsy.plus.gui.ClickGui;

/** Gdy mod otwiera stary ClickGui, otwórz zamiast niego GlassGui. */
@Mixin(MinecraftClient.class)
public class MinecraftClientScreenMixin {
    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen vp$swap(Screen s) {
        return s instanceof ClickGui ? new GlassGui() : s;
    }
}
