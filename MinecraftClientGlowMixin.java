package pl.visualsy.plus.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pl.visualsy.plus.ext.PlayerGlow;

@Mixin(MinecraftClient.class)
public class MinecraftClientGlowMixin {
    @Inject(method = "hasOutline", at = @At("HEAD"), cancellable = true)
    private void vp$glow(Entity e, CallbackInfoReturnable<Boolean> cir) {
        PlayerGlow g = PlayerGlow.INSTANCE;
        if (g != null && g.shouldGlow(e)) cir.setReturnValue(true);
    }
}
