package net.scarab.lorienlegacies.client.body;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.scarab.lorienlegacies.client.fire.BodyRender;
import net.scarab.lorienlegacies.client.ice.IceFx;
import org.jetbrains.annotations.Nullable;

/**
 * A body held in the pose it had at a moment (LivingEntityRendererMixin): its limbs, head and age stop there, and it
 * never tips over. A mob Lumen's fire burned (client.fire.FireFx.Body), and one Glacen's ice encased or impaled
 * (client.ice.IceFx).
 */
public class HeldPose {
    public final float walkPosition, walkSpeed, age, headYaw, pitch;

    public HeldPose(LivingEntity entity) {
        walkPosition = entity.walkAnimation.position();
        walkSpeed = Math.min(entity.walkAnimation.speed(), 1.0F);
        age = entity.tickCount;
        headYaw = Mth.wrapDegrees(entity.getYHeadRot() - entity.yBodyRot);
        pitch = entity.getXRot();
    }

    /** The pose {@code entity} is held in, if it is. */
    @Nullable
    public static HeldPose of(LivingEntity entity) {
        HeldPose burned = BodyRender.current(entity);
        return burned != null ? burned : IceFx.pose(entity);
    }
}
