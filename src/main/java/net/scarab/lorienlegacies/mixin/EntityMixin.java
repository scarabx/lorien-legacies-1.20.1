package net.scarab.lorienlegacies.mixin;

import net.minecraft.world.entity.Entity;
import net.scarab.lorienlegacies.ability.Pondus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** An intangible player neither bumps into entities nor is bumped into. */
@Mixin(Entity.class)
public abstract class EntityMixin {
    @Inject(method = {"canCollideWith", "canBeCollidedWith"}, at = @At("HEAD"), cancellable = true)
    private void lorienlegacies$intangible(CallbackInfoReturnable<Boolean> cir) {
        if (Pondus.intangible((Entity) (Object) this)) {
            cir.setReturnValue(false);
        }
    }
}
