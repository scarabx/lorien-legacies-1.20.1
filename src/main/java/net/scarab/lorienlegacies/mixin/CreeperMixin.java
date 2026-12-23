package net.scarab.lorienlegacies.mixin;

import net.minecraft.world.entity.monster.Creeper;
import net.scarab.lorienlegacies.bestowal.Watching;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ximic: a creeper explodes near you (Kinetic Detonation; a charged one, Sturma). */
@Mixin(Creeper.class)
public abstract class CreeperMixin {
    @Inject(method = "explodeCreeper", at = @At("HEAD"))
    private void lorienlegacies$explodes(CallbackInfo ci) {
        Creeper self = (Creeper) (Object) this;
        if (!self.level().isClientSide()) {
            Watching.creeperExploded(self);
        }
    }
}
