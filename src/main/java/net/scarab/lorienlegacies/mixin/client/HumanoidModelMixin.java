package net.scarab.lorienlegacies.mixin.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.scarab.lorienlegacies.client.fire.HandFire;
import net.scarab.lorienlegacies.client.telekinesis.HoldHand;
import net.scarab.lorienlegacies.data.Legacies;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A player conjuring or throwing Lumen's fireball or Glacen's icicles raises and swings their arm (HandFire.poseArm); one
 * holding something with Telekinesis points that arm at it (HoldHand.poseArm).
 */
@Mixin(HumanoidModel.class)
public abstract class HumanoidModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void lorienlegacies$castingArm(LivingEntity entity, float position, float speed, float age, float headYaw, float pitch,
                                           CallbackInfo ci) {
        if (entity instanceof Player player) {
            HandFire.poseArm(player, (HumanoidModel<?>) (Object) this, age);
            HandFire.poseArm(player, (HumanoidModel<?>) (Object) this, age, Legacies.data(player).icicles);
            HoldHand.poseArm(player, (HumanoidModel<?>) (Object) this, age);
        }
    }
}
