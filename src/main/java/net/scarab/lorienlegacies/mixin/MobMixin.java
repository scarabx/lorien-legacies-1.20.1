package net.scarab.lorienlegacies.mixin;

import net.minecraft.world.entity.Mob;
import net.scarab.lorienlegacies.ability.Freezing;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A mob encased in Glacen's ice does nothing: no goals, no looking about, no steps (Freezing). */
@Mixin(Mob.class)
public abstract class MobMixin {
    @Inject(method = "serverAiStep", at = @At("HEAD"), cancellable = true)
    private void lorienlegacies$encased(CallbackInfo ci) {
        if (Freezing.frozenStill((Mob) (Object) this)) {
            ci.cancel();
        }
    }
}
