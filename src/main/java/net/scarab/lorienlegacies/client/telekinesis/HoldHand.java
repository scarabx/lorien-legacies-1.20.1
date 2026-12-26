package net.scarab.lorienlegacies.client.telekinesis;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.client.fire.HandFire;
import net.scarab.lorienlegacies.client.hand.HandEffect;
import net.scarab.lorienlegacies.client.hand.VrHand;
import net.scarab.lorienlegacies.client.vr.Vr;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Telekinesis's hand (the user, 26 Dec 2026: "you extend your hand and you make your hand flat, straight, forward way.
 * Like when you throw a Lumen fireball ... and actually make it so that your hand moves in the direction you move it").
 * While you hold something your main arm is out, the hand almost flat, as at the end of Lumen's throw (HandFire's
 * thrust), and it leads the way the held thing goes: further out as you push it away, back as you pull it in, up and
 * down as you lift and lower it (tipping with it), aside as you swing it round. It reaches out in a few ticks as you
 * grab, and comes back as you let go. The haze starts at its palm.
 * <p>
 * Flat screen only: in VR the hand is your own, and nothing moves it or hides what it holds (the haze starts at your
 * controller). Other players holding something, and you in third person, point that arm at what is held
 * ({@link #poseArm}).
 */
public final class HoldHand implements HandEffect {
    private static final int REACH_TICKS = 4;
    private static final int DROP_TICKS = 5;
    /** The most the hand goes aside, up and down, and out or back (view units) for the held thing's speed. */
    private static final float ASIDE = 0.12F;
    private static final float UP = 0.1F;
    private static final float OUT = 0.16F;
    /** At this speed (blocks a tick) the hand has gone half of that. */
    private static final float HALF_SPEED = 0.25F;
    /** Degrees the hand tips up as it lifts, down as it lowers, at most. */
    private static final float TIP = 14.0F;
    /** Each tick the hand takes up this share of how the held thing moves now. */
    private static final float FOLLOW = 0.5F;
    /** The palm, along the arm model (pixels from the shoulder): between the wrist and the fingertips. */
    private static final float PALM = 8.0F;
    /** The third-person hand: from the shoulder this far (blocks) along the arm. */
    static final double ARM = 0.55;

    /** How far out the hand is, 0 (its usual place) to 1 (out), this tick and the last. */
    private static float reach;
    private static float reachBefore;
    /** How the held thing moves relative to you, smoothed: {aside (to your right +), up, out (away +)}, blocks a tick. */
    private static final Vector3f MOTION = new Vector3f();
    private static final Vector3f MOTION_BEFORE = new Vector3f();
    /** Where the palm was last drawn, in the view (the camera at the origin, looking along -z). */
    @Nullable
    private static Vector3f palm;

    HoldHand() {
    }

    static void clear() {
        reach = 0.0F;
        reachBefore = 0.0F;
        MOTION.zero();
        MOTION_BEFORE.zero();
        palm = null;
    }

    /** Every client tick: the hand reaches out or comes back, and takes up how the held thing moves. */
    static void tick(Minecraft mc) {
        reachBefore = reach;
        MOTION_BEFORE.set(MOTION);
        Entity held = ClientTelekinesis.holding();
        LocalPlayer player = mc.player;
        if (held == null || player == null) {
            reach = Math.max(0.0F, reach - 1.0F / DROP_TICKS);
            MOTION.mul(1.0F - FOLLOW);
        } else {
            reach = Math.min(1.0F, reach + 1.0F / REACH_TICKS);
            // its move this tick less yours: walking with it is no push
            Vec3 moved = held.position().subtract(held.xo, held.yo, held.zo).subtract(player.position().subtract(player.xo, player.yo, player.zo));
            Vec3 out = held.position().subtract(player.position()).multiply(1.0, 0.0, 1.0);
            out = out.lengthSqr() < 1.0E-4 ? Vec3.directionFromRotation(0.0F, player.getYRot()) : out.normalize();
            Vec3 right = new Vec3(-out.z, 0.0, out.x);
            MOTION.lerp(new Vector3f((float) moved.dot(right), (float) moved.y, (float) moved.dot(out)), FOLLOW);
        }
        if (reach == 0.0F && reachBefore == 0.0F) {
            palm = null;
        }
    }

    /** How far the hand is off its hold place now: {aside (right +), up, out (away +)}, view units. Also for the autotest. */
    public static Vector3f offset(float partial) {
        Vector3f motion = new Vector3f(MOTION_BEFORE).lerp(MOTION, partial);
        return new Vector3f(ASIDE * soft(motion.x), UP * soft(motion.y), OUT * soft(motion.z));
    }

    /** -1 to 1: half way at HALF_SPEED, and never further however fast. */
    private static float soft(float speed) {
        return speed / (Math.abs(speed) + HALF_SPEED);
    }

    /** How far out the hand is, 0 to 1 (for the autotest). */
    public static float reach() {
        return reach;
    }

    /** Where the palm was last drawn (the view, as HandFire.toWorld takes it), while the hand is out. */
    @Nullable
    public static Vector3f palm() {
        return palm;
    }

    // ================================================================== first person, flat

    @Override
    public boolean isOn(AbstractClientPlayer player, InteractionHand hand) {
        return hand == InteractionHand.MAIN_HAND && player == Minecraft.getInstance().player && !Vr.active() && (reach > 0.0F || reachBefore > 0.0F);
    }

    @Override
    public void drawFlat(AbstractClientPlayer player, InteractionHand hand, float partial, PoseStack poseStack, MultiBufferSource buffers, int light) {
        float r = Mth.lerp(partial, reachBefore, reach);
        // out quickly and easing in at the end, as the throw's drive; back smoothly
        float k = reach >= reachBefore ? 1.0F - (1.0F - r) * (1.0F - r) * (1.0F - r) : r * r * (3.0F - 2.0F * r);
        float[] thrust = HandFire.thrustPose();
        Vector3f off = offset(partial).mul(k);
        float tip = TIP * off.y / UP;
        Matrix4f arm = HandFire.drawArm(player, off.x, thrust[0] * k + off.y, thrust[1] * k - off.z, thrust[2] * k + tip, false, partial,
                poseStack, buffers, light, 0.0F);
        float side = player.getMainArm() == HumanoidArm.RIGHT ? 1.0F : -1.0F;
        palm = arm.transformPosition(HandFire.centreX("slim".equals(player.getModelName()), side) / 16.0F, PALM / 16.0F, 0.0F, new Vector3f());
    }

    /** VR: the hand is your own, as you hold it. */
    @Override
    public void drawInVr(AbstractClientPlayer player, InteractionHand hand, float partial, VrHand where, MultiBufferSource buffers) {
    }

    // ================================================================== third person

    /**
     * Third person (HumanoidModelMixin): a player holding something points that arm at it, as with a bow, following it
     * wherever it goes. Not while the first-person arm is drawn from the same model.
     */
    public static void poseArm(Player player, HumanoidModel<?> model, float ageInTicks) {
        Entity held = HandFire.drawingFirstPerson ? null : ClientTelekinesis.heldBy(player);
        if (held == null) {
            return;
        }
        float partial = Mth.clamp(ageInTicks - player.tickCount, 0.0F, 1.0F);
        float weight = ClientTelekinesis.faded(held.getId(), partial);
        Vec3 to = ClientTelekinesis.centre(held, partial).subtract(ClientTelekinesis.shoulder(player, partial));
        float body = Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot);
        float yaw = Mth.clamp(Mth.wrapDegrees((float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90.0F - body), -70.0F, 70.0F);
        float pitch = Mth.clamp((float) (Mth.atan2(to.y, to.horizontalDistance()) * Mth.RAD_TO_DEG), -80.0F, 80.0F);
        ModelPart arm = player.getMainArm() == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
        arm.xRot = Mth.lerp(weight, arm.xRot, (-90.0F - pitch) * Mth.DEG_TO_RAD);
        arm.yRot = Mth.lerp(weight, arm.yRot, yaw * Mth.DEG_TO_RAD);
        arm.zRot = Mth.lerp(weight, arm.zRot, 0.0F);
    }
}
