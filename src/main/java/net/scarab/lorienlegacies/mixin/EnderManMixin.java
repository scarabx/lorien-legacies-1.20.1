package net.scarab.lorienlegacies.mixin;

import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.bestowal.Watching;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Ximic: an enderman fighting you teleports (Teletras). */
@Mixin(EnderMan.class)
public abstract class EnderManMixin {
    @Unique
    private Vec3 lorienlegacies$from;

    @Inject(method = "teleport(DDD)Z", at = @At("HEAD"))
    private void lorienlegacies$before(double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
        lorienlegacies$from = ((EnderMan) (Object) this).position();
    }

    @Inject(method = "teleport(DDD)Z", at = @At("RETURN"))
    private void lorienlegacies$teleported(double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
        EnderMan self = (EnderMan) (Object) this;
        if (cir.getReturnValueZ() && !self.level().isClientSide() && lorienlegacies$from != null) {
            Watching.endermanTeleported(self, lorienlegacies$from);
        }
    }
}
