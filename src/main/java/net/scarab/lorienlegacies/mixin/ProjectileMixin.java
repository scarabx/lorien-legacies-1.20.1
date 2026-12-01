package net.scarab.lorienlegacies.mixin;

import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.scarab.lorienlegacies.ability.Pondus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Projectiles bounce off Impenetrable Skin (and a Telekinesis deflect) instead of hitting. */
@Mixin(Projectile.class)
public abstract class ProjectileMixin {
    @Inject(method = "onHit", at = @At("HEAD"), cancellable = true)
    private void lorienlegacies$bounce(HitResult result, CallbackInfo ci) {
        Projectile self = (Projectile) (Object) this;
        if (!self.level().isClientSide() && result instanceof EntityHitResult hit && Pondus.bounce(self, hit.getEntity())) {
            ci.cancel();
        }
    }
}
