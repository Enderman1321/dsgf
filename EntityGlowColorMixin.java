package pl.visualsy.plus.mixin;

import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pl.visualsy.plus.ext.PlayerGlow;

@Mixin(Entity.class)
public class EntityGlowColorMixin {
    @Inject(method = "getTeamColorValue", at = @At("HEAD"), cancellable = true)
    private void vp$color(CallbackInfoReturnable<Integer> cir) {
        PlayerGlow g = PlayerGlow.INSTANCE;
        Entity self = (Entity) (Object) this;
        if (g != null && g.shouldGlow(self)) cir.setReturnValue(g.colorFor(self));
    }
}
