package net.scarab.lorienlegacies.client.fire;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.ability.FireballCast;
import net.scarab.lorienlegacies.content.LumenFireball;
import net.scarab.lorienlegacies.data.Legacies;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Lumen's fireball on the hand (piece 5), for every player the client draws.
 * <ul>
 *   <li>Conjure: the arm in its normal first-person place; fire starts at the wrist and runs over the hand,
 *   tongues licking out and up from every side of it, then draws together onto the hand.</li>
 *   <li>Pop: the flames gather into the ball, which lifts off the hand; from then on only the ball shows.</li>
 *   <li>Hover: the ball floats just above the hand, alive.</li>
 *   <li>Throw: the hand rises and comes back towards you, then drives forward until it is almost flat,
 *   pointing away; the ball leaves at the end of the drive.</li>
 * </ul>
 * In first person this replaces the main hand's draw while it lasts; in third person the arm is raised and
 * swung (HumanoidModelMixin) and the same fire is drawn on the model's hand (a layer).
 * Positions on the arm are in the arm model's own pixels: the box runs from the shoulder (y -2) to the
 * fingertips (y 10); the wrist is about y 6.
 */
public final class HandFire {
    /** The fireball's radius while on the hand (blocks). */
    private static final float BALL_RADIUS = 0.15F;
    private static final float WRIST = 5.5F;
    private static final float FINGERTIPS = 10.0F;
    /** How far past the fingertips the ball hovers (pixels), and how high above the hand (blocks). */
    private static final float BALL_PAST = 2.6F;
    private static final float BALL_LIFT = 0.07F;
    /** Billowing flames laid along the burning part of the hand. */
    private static final int SHEATH = 7;

    private static final RandomSource RANDOM = RandomSource.create();
    private static final Map<Player, Hand> HANDS = new WeakHashMap<>();
    /** Set while this class draws the first-person arm, so the third-person arm pose stays out of it. */
    private static boolean drawingFirstPerson;

    private HandFire() {
    }

    /** One flame on the hand: rooted on the arm's surface, licking outwards and up. */
    private static final class Tongue {
        float x, y, z, nx, ny, nz, size;
        int age, life;
    }

    private static final class Hand {
        final List<Tongue> tongues = new ArrayList<>();
        float flash;
        /** This throw's real fireball has appeared: the hand's ball is gone. */
        boolean ballOut;
    }

    /** Where the local player last saw the ball on their first-person hand during a throw (world), and when. */
    private static Vec3 ownBall;
    private static long ownBallTime;

    // ================================================================== tick

    /** Every client tick, for every player in the world: their cast moves on and their hand fire lives. */
    public static void tick(Player player) {
        FireballCast cast = Legacies.data(player).fireball;
        FireballCast.Event event = cast.tick();
        Hand hand = HANDS.get(player);
        if (!cast.active()) {
            if (hand != null) {
                HANDS.remove(player);
            }
            return;
        }
        if (hand == null) {
            hand = new Hand();
            HANDS.put(player, hand);
        }
        hand.flash = Math.max(0.0F, hand.flash - 0.34F);
        if (cast.phase() != FireballCast.Phase.THROW) {
            hand.ballOut = false;
        }
        if (event == FireballCast.Event.POPPED || (cast.phase() == FireballCast.Phase.POP && cast.age() == 0)) {
            hand.flash = 1.0F;
        }
        Iterator<Tongue> it = hand.tongues.iterator();
        while (it.hasNext()) {
            Tongue t = it.next();
            if (++t.age >= t.life) {
                it.remove();
            }
        }
        switch (cast.phase()) {
            case CONJURE -> {
                float p = Mth.clamp((cast.age() + 1.0F) / FireballCast.CONJURE_TICKS, 0.0F, 1.0F);
                boolean slim = player instanceof AbstractClientPlayer client && "slim".equals(client.getModelName());
                float side = player.getMainArm() == HumanoidArm.RIGHT ? 1.0F : -1.0F;
                int count = Math.round(6 + 7 * p);
                for (int i = 0; i < count; i++) {
                    hand.tongues.add(tongue(p, slim, side));
                }
            }
            case HOVER, THROW -> hand.tongues.clear();
            default -> {
            }
        }
    }

    /** The burning part of the hand at conjure progress {@code p}: it runs from the wrist up the hand, then draws together. */
    private static float burnTop(float p) {
        return WRIST + (FINGERTIPS + 0.6F - WRIST) * Mth.clamp(p * 1.3F, 0.0F, 1.0F);
    }

    private static float burnBottom(float p) {
        return WRIST + 3.6F * smooth(0.55F, 1.0F, p);
    }

    /** A new flame somewhere on the burning part of the hand at conjure progress {@code p}. */
    private static Tongue tongue(float p, boolean slim, float side) {
        float top = burnTop(p);
        float bottom = burnBottom(p);
        float[] box = box(slim, side);
        Tongue t = new Tongue();
        t.y = Mth.lerp(RANDOM.nextFloat(), bottom, top);
        int face = RANDOM.nextInt(t.y > FINGERTIPS - 1.5F ? 5 : 4);
        switch (face) {
            case 0 -> set(t, box[0] - 0.2F, Mth.lerp(RANDOM.nextFloat(), -2.0F, 2.0F), -1, 0, 0);
            case 1 -> set(t, box[1] + 0.2F, Mth.lerp(RANDOM.nextFloat(), -2.0F, 2.0F), 1, 0, 0);
            case 2 -> set(t, Mth.lerp(RANDOM.nextFloat(), box[0], box[1]), -2.2F, 0, 0, -1);
            case 3 -> set(t, Mth.lerp(RANDOM.nextFloat(), box[0], box[1]), 2.2F, 0, 0, 1);
            default -> {
                set(t, Mth.lerp(RANDOM.nextFloat(), box[0], box[1]), Mth.lerp(RANDOM.nextFloat(), -2.0F, 2.0F), 0, 1, 0);
                t.y = FINGERTIPS + 0.2F;
            }
        }
        // bigger nearer the fingertips, and as the fire takes hold
        float reach = (t.y - WRIST) / (FINGERTIPS - WRIST);
        t.size = (0.05F + 0.08F * p) * (0.7F + 0.5F * reach) * (0.75F + 0.5F * RANDOM.nextFloat());
        t.life = 4 + RANDOM.nextInt(4);
        return t;
    }

    private static void set(Tongue t, float x, float z, float nx, float ny, float nz) {
        t.x = x;
        t.z = z;
        t.nx = nx;
        t.ny = ny;
        t.nz = nz;
    }

    /** The arm box's x extent, in the arm model's pixels: {min, max}. */
    private static float[] box(boolean slim, float side) {
        float width = slim ? 3.0F : 4.0F;
        return side > 0.0F ? new float[]{1.0F - width, 1.0F} : new float[]{-1.0F, width - 1.0F};
    }

    private static float centreX(boolean slim, float side) {
        float[] box = box(slim, side);
        return (box[0] + box[1]) / 2.0F;
    }

    // ================================================================== first person

    /**
     * Draws the main arm in first person while a cast is on it, in place of the game's own draw (with or
     * without an item). True when it drew.
     */
    public static boolean firstPerson(AbstractClientPlayer player, float partial, PoseStack poseStack, MultiBufferSource buffers, int light) {
        FireballCast cast = Legacies.data(player).fireball;
        if (!cast.active()) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        HumanoidArm arm = player.getMainArm();
        float side = arm == HumanoidArm.RIGHT ? 1.0F : -1.0F;
        Hand hand = HANDS.get(player);
        float glow = fireOnHand(cast, partial);

        poseStack.pushPose();
        throwMove(poseStack, cast, partial);
        // the game's own first-person arm place (ItemInHandRenderer.renderPlayerArm, without swing or equip)
        poseStack.translate(side * 0.64F, -0.6F, -0.72F);
        throwTurn(poseStack, cast, partial);
        poseStack.mulPose(Axis.YP.rotationDegrees(side * 45.0F));
        poseStack.translate(side * -1.0F, 3.6F, 3.5F);
        poseStack.mulPose(Axis.ZP.rotationDegrees(side * 120.0F));
        poseStack.mulPose(Axis.XP.rotationDegrees(200.0F));
        poseStack.mulPose(Axis.YP.rotationDegrees(side * -135.0F));
        poseStack.translate(side * 5.6F, 0.0F, 0.0F);

        PlayerRenderer renderer = (PlayerRenderer) mc.getEntityRenderDispatcher().getRenderer(player);
        int lit = glow > 0.05F ? LightTexture.pack(Math.max(LightTexture.block(light), Math.round(15 * glow)), LightTexture.sky(light)) : light;
        drawingFirstPerson = true;
        if (arm == HumanoidArm.RIGHT) {
            renderer.renderRightHand(poseStack, buffers, lit, player);
        } else {
            renderer.renderLeftHand(poseStack, buffers, lit, player);
        }
        drawingFirstPerson = false;
        PlayerModel<AbstractClientPlayer> model = renderer.getModel();
        ModelPart part = arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
        part.translateAndRotate(poseStack);
        Matrix4f armPose = new Matrix4f(poseStack.last().pose());
        poseStack.popPose();

        Vector3f ball = draw(player, cast, hand, partial, armPose, buffers, worldUpInView(mc.gameRenderer.getMainCamera()), side);
        if (ball != null && cast.phase() == FireballCast.Phase.THROW && mc.level != null) {
            ownBall = toWorld(mc, ball);
            ownBallTime = mc.level.getGameTime();
        }
        return true;
    }

    /**
     * A point drawn with the first-person hand, as a place in the world that shows at the same spot on screen.
     * The hand is drawn with its own fixed 70 degree view; the world with the player's field of view.
     */
    private static Vec3 toWorld(Minecraft mc, Vector3f view) {
        Camera camera = mc.gameRenderer.getMainCamera();
        float k = (float) (Math.tan(Math.toRadians(mc.options.fov().get() / 2.0)) / Math.tan(Math.toRadians(35.0)));
        float x = view.x * k, y = view.y * k, z = view.z;
        Vector3f left = camera.getLeftVector();
        Vector3f up = camera.getUpVector();
        Vector3f look = camera.getLookVector();
        return camera.getPosition().add(-left.x() * x + up.x() * y - look.x() * z, -left.y() * x + up.y() * y - look.y() * z,
                -left.z() * x + up.z() * y - look.z() * z);
    }

    /**
     * A fireball appeared on this client: its thrower's hand lets go of the ball it was drawing, and the local
     * player's own fireball leaves from where they saw it on their hand.
     */
    public static void fireballSpawned(LumenFireball ball) {
        if (!(ball.getOwner() instanceof Player owner)) {
            return;
        }
        Hand hand = HANDS.get(owner);
        if (hand != null) {
            hand.ballOut = true;
        }
        Minecraft mc = Minecraft.getInstance();
        if (owner == mc.player && ownBall != null && mc.level != null && mc.level.getGameTime() - ownBallTime <= 4) {
            Vec3 offset = ownBall.subtract(ball.position());
            if (offset.lengthSqr() < 9.0) {
                ball.handOffset = offset;
            }
            ownBall = null;
        }
    }

    /** The throw moves the whole arm: up and back towards you, then forward and away. */
    private static void throwMove(PoseStack poseStack, FireballCast cast, float partial) {
        if (cast.phase() != FireballCast.Phase.THROW) {
            return;
        }
        float[] pose = throwPose(cast.time(partial));
        poseStack.translate(0.0F, pose[0], pose[1]);
    }

    /** ...and turns it about its lower end: tipped back for the wind-up, then forward until almost flat. */
    private static void throwTurn(PoseStack poseStack, FireballCast cast, float partial) {
        if (cast.phase() != FireballCast.Phase.THROW) {
            return;
        }
        float[] pose = throwPose(cast.time(partial));
        poseStack.mulPose(Axis.XP.rotationDegrees(pose[2]));
    }

    /**
     * The throw at {@code t} ticks into it: {up, towards you (+) or away (-), tilt in degrees (+ back)}.
     * Wind-up for WINDUP_TICKS, the drive until RELEASE_TICK, then the arm settles.
     */
    static float[] throwPose(float t) {
        float[] rest = {0.0F, 0.0F, 0.0F};
        float[] windup = {0.12F, 0.16F, 32.0F};
        float[] thrust = {0.04F, -0.42F, -30.0F};
        if (t < FireballCast.WINDUP_TICKS) {
            return lerp(rest, windup, smooth(0.0F, 1.0F, t / FireballCast.WINDUP_TICKS));
        }
        if (t < FireballCast.RELEASE_TICK) {
            float k = (t - FireballCast.WINDUP_TICKS) / FireballCast.THRUST_TICKS;
            return lerp(windup, thrust, 1.0F - (1.0F - k) * (1.0F - k) * (1.0F - k));
        }
        return lerp(thrust, rest, smooth(0.0F, 1.0F, (t - FireballCast.RELEASE_TICK) / FireballCast.FOLLOW_TICKS));
    }

    private static float[] lerp(float[] a, float[] b, float k) {
        return new float[]{Mth.lerp(k, a[0], b[0]), Mth.lerp(k, a[1], b[1]), Mth.lerp(k, a[2], b[2])};
    }

    /** How strongly the fire lights the hand (0 to 1). */
    private static float fireOnHand(FireballCast cast, float partial) {
        return switch (cast.phase()) {
            case CONJURE -> Mth.clamp(cast.time(partial) / 3.0F, 0.0F, 1.0F);
            case POP -> 1.0F;
            case HOVER -> 0.6F;
            case THROW -> cast.time(partial) < FireballCast.RELEASE_TICK ? 0.6F : 0.0F;
            default -> 0.0F;
        };
    }

    // ================================================================== third person

    /** The arm raised for the cast and swung for the throw, on every humanoid player model. */
    public static void poseArm(Player player, HumanoidModel<?> model, float ageInTicks) {
        if (drawingFirstPerson) {
            return;
        }
        FireballCast cast = Legacies.data(player).fireball;
        if (!cast.active()) {
            return;
        }
        float partial = ageInTicks - player.tickCount;
        partial = Mth.clamp(partial, 0.0F, 1.0F);
        boolean right = player.getMainArm() == HumanoidArm.RIGHT;
        ModelPart arm = right ? model.rightArm : model.leftArm;
        float side = right ? 1.0F : -1.0F;
        float lift;
        float weight;
        float t = cast.time(partial);
        switch (cast.phase()) {
            case CONJURE -> {
                lift = -1.3F;
                weight = Mth.clamp(t / 2.0F, 0.0F, 1.0F);
            }
            case POP, HOVER -> {
                lift = -1.3F;
                weight = 1.0F;
            }
            case THROW -> {
                float[] pose = throwPose(t);
                // the wind-up raises the arm high and back; the drive brings it forward and level
                lift = pose[2] >= 0.0F ? Mth.lerp(pose[2] / 32.0F, -1.3F, -2.75F) : Mth.lerp(-pose[2] / 30.0F, -1.3F, -1.6F);
                weight = t < FireballCast.RELEASE_TICK ? 1.0F
                        : 1.0F - smooth(0.0F, 1.0F, (t - FireballCast.RELEASE_TICK) / FireballCast.FOLLOW_TICKS);
            }
            default -> {
                return;
            }
        }
        arm.xRot = Mth.lerp(weight, arm.xRot, lift);
        arm.yRot = Mth.lerp(weight, arm.yRot, -0.3F * side);
        arm.zRot = Mth.lerp(weight, arm.zRot, 0.0F);
    }

    /** Draws the fire and the ball on a player model's hand (third person, and other players). */
    public static final class Layer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        public Layer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffers, int light, AbstractClientPlayer player, float position,
                           float speed, float partial, float age, float headYaw, float pitch) {
            FireballCast cast = Legacies.data(player).fireball;
            if (!cast.active() || player.isInvisible()) {
                return;
            }
            HumanoidArm arm = player.getMainArm();
            poseStack.pushPose();
            getParentModel().translateToHand(arm, poseStack);
            Matrix4f armPose = new Matrix4f(poseStack.last().pose());
            poseStack.popPose();
            draw(player, cast, HANDS.get(player), partial, armPose, buffers, worldUpInView(Minecraft.getInstance().gameRenderer.getMainCamera()),
                    arm == HumanoidArm.RIGHT ? 1.0F : -1.0F);
        }
    }

    // ================================================================== the fire

    /** The world's up as seen in the view (the camera looks along -z). */
    static Vector3f worldUpInView(Camera camera) {
        return new Vector3f(-camera.getLeftVector().y(), camera.getUpVector().y(), -camera.getLookVector().y()).normalize();
    }

    /** The flames and the ball, given the arm's pose (its pixels to the view). Returns where the ball is drawn (view), if it is. */
    private static Vector3f draw(Player player, FireballCast cast, Hand hand, float partial, Matrix4f armPose, MultiBufferSource buffers,
                             Vector3f up, float side) {
        boolean slim = player instanceof AbstractClientPlayer client && "slim".equals(client.getModelName());
        VertexConsumer out = buffers.getBuffer(FireRender.fx(FireRender.SHEET));
        Matrix4f none = new Matrix4f();
        float time = player.tickCount + partial;
        FireballCast.Phase phase = cast.phase();
        float t = cast.time(partial);

        // where the ball floats: past the fingertips and a little above the hand
        float cx = centreX(slim, side);
        Vector3f hover = armPose.transformPosition(cx / 16.0F, (FINGERTIPS + BALL_PAST) / 16.0F, 0.0F, new Vector3f()).fma(BALL_LIFT, up);
        Vector3f tips = armPose.transformPosition(cx / 16.0F, (FINGERTIPS + 0.5F) / 16.0F, 0.0F, new Vector3f());
        Vector3f middle = armPose.transformPosition(cx / 16.0F, (WRIST + FINGERTIPS) / 32.0F, 0.0F, new Vector3f());

        // the hand's own fire (conjure, and its last flames drawing into the ball as it pops)
        if (hand != null && (phase == FireballCast.Phase.CONJURE || phase == FireballCast.Phase.POP)) {
            float gather = phase == FireballCast.Phase.POP ? smooth(0.0F, 1.0F, t / (FireballCast.POP_TICKS * 0.6F)) : 0.0F;
            float p = phase == FireballCast.Phase.CONJURE ? Mth.clamp(t / FireballCast.CONJURE_TICKS, 0.0F, 1.0F) : 1.0F;
            Flames.sprite(out, none, middle, up, 0.0F, 0.55F * (0.4F + 0.6F * p) * (1.0F - gather),
                    Flames.GLOW, Flames.BITS, 0.5F * p, 0.24F * p, 0.06F * p, 0.0F);
            Vector3f base = new Vector3f();
            Vector3f normal = new Vector3f();
            Vector3f dir = new Vector3f();
            // the sheath: billowing flame laid over the burning part of the hand, just in front of the faces
            // the camera sees, so the hand is engulfed and the tongues lick out of it
            float bottom = burnBottom(p) - 0.6F;
            float top = burnTop(p);
            float width = ((slim ? 3.0F : 4.0F) + 2.6F) / 16.0F;
            for (int i = 0; i < SHEATH; i++) {
                float y = Mth.lerp((i + 0.5F) / SHEATH, bottom, top);
                armPose.transformPosition(cx / 16.0F, y / 16.0F, 0.0F, base);
                float towardEye = 0.17F / Math.max(0.05F, base.length());
                base.mul(1.0F - towardEye);
                float size = width * (0.55F + 0.45F * p) * (0.85F + 0.3F * Flames.hash(i * 5 + 1));
                if (gather > 0.0F) {
                    base.lerp(hover, gather);
                    size *= 1.0F - 0.8F * gather;
                }
                // mostly light: it glows over the hand rather than darkening it like smoke
                float c = 0.95F * (1.0F - 0.6F * gather);
                float roll = 0.35F * Flames.wobble(time * 0.13F, i * 2.7F);
                Flames.staged(out, none, base, up, roll, size, size * 1.45F, Flames.BILLOW, time * 0.65F + Flames.hash(i) * 8.0F, true,
                        c, c, c, 0.3F * c);
            }
            for (Tongue tongue : hand.tongues) {
                float life = Mth.clamp((tongue.age + partial) / tongue.life, 0.0F, 1.0F);
                armPose.transformPosition(tongue.x / 16.0F, tongue.y / 16.0F, tongue.z / 16.0F, base);
                armPose.transformDirection(tongue.nx, tongue.ny, tongue.nz, normal).normalize();
                dir.set(up).fma(0.7F, normal).normalize();
                float size = tongue.size;
                if (gather > 0.0F) {
                    base.lerp(hover, gather);
                    size *= 1.0F - 0.8F * gather;
                }
                Flames.tongue(out, none, base, dir, size * 1.15F, size * 1.8F, life * 8.0F, 1.0F, 1.0F, 1.0F, 1.0F);
            }
        }

        // the ball
        float radius = BALL_RADIUS;
        Vector3f at = new Vector3f(hover);
        float alpha = 1.0F;
        switch (phase) {
            case CONJURE -> {
                float p = t / FireballCast.CONJURE_TICKS;
                float form = smooth(0.7F, 1.0F, p);
                if (form <= 0.0F) {
                    return null;
                }
                at.set(tips);
                radius *= 0.45F * form;
                alpha = form;
            }
            case POP -> {
                float q = Mth.clamp(t / FireballCast.POP_TICKS, 0.0F, 1.0F);
                float lift = backOut(q);
                at.set(tips).lerp(hover, lift);
                radius *= 0.45F + 0.55F * Math.min(1.0F, q * 1.4F);
            }
            case HOVER -> {
                // held, it grows (piece 6), its bottom staying just above the hand
                radius *= cast.size(partial);
                at.fma(radius - BALL_RADIUS + 0.012F * Mth.sin(time * 0.28F), up);
            }
            case THROW -> {
                // it goes when its real fireball appears (the server lets go at RELEASE_TICK, and that news
                // comes as late as the news that the throw began), a tick later at the latest
                if ((hand != null && hand.ballOut) || t >= FireballCast.RELEASE_TICK + 1) {
                    return null;
                }
                radius *= cast.size(partial);
                at.fma(radius - BALL_RADIUS, up);
            }
            default -> {
                return null;
            }
        }
        float flash = hand == null ? 0.0F : Math.max(0.0F, hand.flash - partial * 0.34F);
        if (flash > 0.0F) {
            Flames.sprite(out, none, at, up, 0.0F, radius * 9.0F * flash, Flames.GLOW, Flames.BITS, 0.9F * flash, 0.6F * flash, 0.3F * flash, 0.0F);
        }
        Flames.ball(out, none, at, radius, time + player.getId() * 7, up, alpha);
        return at;
    }

    /** Ease out with a little overshoot: the ball pops up past its place and settles. */
    private static float backOut(float x) {
        float c = 1.9F;
        float k = x - 1.0F;
        return 1.0F + (c + 1.0F) * k * k * k + c * k * k;
    }

    static float smooth(float edge0, float edge1, float x) {
        float t = Mth.clamp((x - edge0) / (edge1 - edge0), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }
}
