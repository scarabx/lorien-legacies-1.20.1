package net.scarab.lorienlegacies.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.scarab.lorienlegacies.bestowal.Watching;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ximic: an ocelot starts running from you (Accelix). Goals run on the server only. */
@Mixin(AvoidEntityGoal.class)
public abstract class AvoidEntityGoalMixin {
    @Shadow
    @Final
    protected PathfinderMob mob;
    @Shadow
    protected LivingEntity toAvoid;

    @Inject(method = "start", at = @At("HEAD"))
    private void lorienlegacies$runs(CallbackInfo ci) {
        if (toAvoid != null) {
            Watching.fleesFrom(mob, toAvoid);
        }
    }
}
