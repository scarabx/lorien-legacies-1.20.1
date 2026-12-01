package net.scarab.lorienlegacies.mixin;

import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.phys.EntityHitResult;
import net.scarab.lorienlegacies.ability.Lumen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lumen's fireballs hit far harder than a blaze's (Lumen.fireballHit). */
@Mixin(SmallFireball.class)
public abstract class SmallFireballMixin {
    @Inject(method = "onHitEntity", at = @At("HEAD"), cancellable = true)
    private void lorienlegacies$lumen(EntityHitResult result, CallbackInfo ci) {
        if (Lumen.fireballHit((SmallFireball) (Object) this, result.getEntity())) {
            ci.cancel();
        }
    }
}
