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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.ability.FireballCast;
import net.scarab.lorienlegacies.ability.HandCast;
import net.scarab.lorienlegacies.client.hand.HandEffect;
import net.scarab.lorienlegacies.client.hand.VrHand;
import net.scarab.lorienlegacies.client.body.OwnBody;
import net.scarab.lorienlegacies.client.vr.Vr;
import net.scarab.lorienlegacies.content.LumenFireball;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Lumen's fire on the hand: Pyrokinesis: the fireball (piece 5) and the burning hand (piece 13), for every player the client draws.
 * <ul>
 *   <li>Conjure: the arm in its normal first-person place; fire starts at the wrist and spreads over the
 *   whole hand, one continuous covering of flowing flame (piece 7), then draws together onto the hand.</li>
 *   <li>Pop: the flames gather into the ball, which lifts off the hand; from then on only the ball shows.</li>
 *   <li>Hover: the ball floats just above the hand, alive.</li>
 *   <li>Throw: the hand rises and comes back towards you, then drives forward until it is almost flat,
 *   pointing away; the ball leaves at the end of the drive.</li>
 * </ul>
 * The burning hand: the conjure's start, its fire spreading from the wrist over the whole hand, and there it stays
 * while the hand burns (no ball forms); the hand keeps the game's punch swing.
 * In first person this replaces the main hand's draw while it lasts; in VR (piece 10) the hand is the player's
 * own and only the fire is added to it; in third person the arm is raised and swung (HumanoidModelMixin) and
 * the same fire is drawn on the model's hand (a layer).
 * Positions on the arm are in the arm model's own pixels: the box runs from the shoulder (y -2) to the
 * fingertips (y 10); the wrist is about y 6.
 */
public final class HandFire implements HandEffect {
    /** The fireball's radius while on the hand (blocks). */
    private static final float BALL_RADIUS = 0.15F;
    private static final float WRIST = 5.5F;
    private static final float FINGERTIPS = 10.0F;
    /** How far past the fingertips the ball hovers (pixels), and how high above the hand (blocks). */
    private static final float BALL_PAST = 2.6F;
    private static final float BALL_LIFT = 0.07F;
    /** Sheets of flowing flame laid along the burning part of the hand, overlapping into one covering. */
    private static final int MANTLE_SHEETS = 4;
    /** Frames of their flow per tick. */
    private static final float MANTLE_FLOW = 1.3F;

    private static final Map<Player, Hand> HANDS = new WeakHashMap<>();
    /**
     * How big player models are being drawn, 1 in the world: the tutorial's hologram draws its figure at half
     * size (client/tutorial/Hologram), and the fire on the figure's hand is drawn to match.
     */
    public static float modelSize = 1.0F;
    /**
     * Set while the first-person arm is drawn (here, and by Glacen's client.ice.HandFrost), so the third-person arm pose
     * stays out of it.
     */
    public static boolean drawingFirstPerson;

    /**
     * In VR the hand is drawn at its real size, far smaller than the flat screen's: the ball (and how far from the
     * hand it floats) is this big, and the flames this much bigger than the hand's own shrinking makes them, as
     * the hand is seen from all sides, along its length too.
     */
    private static final float VR_BALL = 0.65F;
    private static final float VR_FLAMES = 1.6F;

    HandFire() {
    }

    private static final class Hand {
        float flash;
        /** This throw's real fireball has appeared: the hand's ball is gone. */
        boolean ballOut;
        /** The burning hand: ticks its fire has grown over the hand (at most FireballCast.HANDS_HOLD_TICKS, then it stays). */
        int lit;
        /** {@link #lit} a tick before: the fire is drawn moving from there to {@code lit} through the tick. */
        int litBefore;
        /** The burning hand burns (its fire grows, or stays); false: it is going out, its growth run backwards. */
        boolean burning;
    }

    /** Where the local player last saw the ball on their first-person hand during a throw (world), and when. */
    private static Vec3 ownBall;
    private static long ownBallTime;

    // ================================================================== tick

    /** Every client tick, for every player in the world: their cast moves on and their hand fire lives. */
    public static void tick(Player player) {
        LegacyData data = Legacies.data(player);
        FireballCast cast = data.fireball;
        FireballCast.Event event = cast.tick();
        Hand hand = HANDS.get(player);
        if (!cast.active() && !data.burningHand && (hand == null || hand.lit <= 0 && hand.litBefore <= 0)) {
            if (hand != null) {
                HANDS.remove(player);
            }
            return;
        }
        if (hand == null) {
            hand = new Hand();
            HANDS.put(player, hand);
        }
        // the burning hand grows as a conjure does and stays; a fireball has the hand while it is on it (its conjure
        // carries on from where this fire is), and after the throw this fire grows again from the wrist; going out,
        // its growth runs backwards, the flames drawing back from the fingertips to the wrist (the user, 23 Dec
        // 2026: "should be the same as envelop with fire when turning on just reversed")
        hand.burning = !cast.active() && data.burningHand;
        hand.litBefore = hand.lit;
        if (cast.active()) {
            hand.lit = 0;
        } else if (hand.burning) {
            hand.lit = Math.min(hand.lit + 1, FireballCast.HANDS_HOLD_TICKS);
        } else {
            hand.lit = Math.max(hand.lit - 1, 0);
        }
        hand.flash = Math.max(0.0F, hand.flash - 0.34F);
        if (cast.phase() != FireballCast.Phase.THROW) {
            hand.ballOut = false;
        }
        if (event == FireballCast.Event.POPPED || (cast.phase() == FireballCast.Phase.POP && cast.age() == 0)) {
            hand.flash = 1.0F;
        }
    }

    /**
     * The burning part of the hand at conjure progress {@code p}: it runs from the wrist up the hand, past the
     * fingertips by two thirds of the way (the burning hand holds at three quarters, the whole hand covered), then
     * draws together off the wrist in the last quarter (the user, 23 Dec 2026: the fire "should completely
     * cover/envelop hand").
     */
    private static float burnTop(float p) {
        return WRIST + (FINGERTIPS + 0.6F - WRIST) * Mth.clamp(p * 1.5F, 0.0F, 1.0F);
    }

    private static float burnBottom(float p) {
        return WRIST + 3.6F * smooth(0.75F, 1.0F, p);
    }

    /** The arm box's x extent, in the arm model's pixels: {min, max}. */
    private static float[] box(boolean slim, float side) {
        float width = slim ? 3.0F : 4.0F;
        return side > 0.0F ? new float[]{1.0F - width, 1.0F} : new float[]{-1.0F, width - 1.0F};
    }

    /** The middle of the arm box across, in the arm model's pixels. */
    public static float centreX(boolean slim, float side) {
        float[] box = box(slim, side);
        return (box[0] + box[1]) / 2.0F;
    }

    // ================================================================== first person

    @Override
    public boolean isOn(AbstractClientPlayer player, InteractionHand hand) {
        return hand == InteractionHand.MAIN_HAND && (Legacies.data(player).fireball.active() || handsShow(player));
    }

    /** A fireball is on {@code player}'s hand: conjured, held, or thrown but not yet let go (its light, LumenLight). */
    public static boolean ballOnHand(Player player) {
        FireballCast cast = Legacies.data(player).fireball;
        return cast.active() && !(cast.phase() == FireballCast.Phase.THROW && cast.time(1.0F) >= FireballCast.RELEASE_TICK);
    }

    /** How far the burning hand's fire has grown over {@code player}'s hand, 0 to 1, going out too (its light, LumenLight). */
    public static float handLit(Player player) {
        Hand hand = HANDS.get(player);
        return hand == null ? 0.0F : Mth.clamp(hand.lit / (float) FireballCast.HANDS_HOLD_TICKS, 0.0F, 1.0F);
    }

    /** The burning hand shows on the player's hand: it burns, or is going out. */
    private static boolean handsShow(Player player) {
        if (Legacies.data(player).burningHand) {
            return true;
        }
        Hand hand = HANDS.get(player);
        return hand != null && (hand.lit > 0 || hand.litBefore > 0);
    }

    /**
     * The burning hand: ticks into the conjure its fire has grown, up to FireballCast.HANDS_HOLD_TICKS, and back down
     * to 0 as it goes out; drawn moving from the last tick's count to this one's, so lighting and going out are the
     * same 6 even ticks, one the other run backwards. (Going out once drew a tick ahead, so it began with a jump from
     * the whole fire to five sixths of it and looked faster than the lighting: the user, 24 Dec 2026.)
     */
    private static float handsTime(@Nullable Hand hand, float partial) {
        if (hand == null) {
            return 0.0F;
        }
        return Mth.lerp(partial, hand.litBefore, hand.lit);
    }

    @Override
    public void drawFlat(AbstractClientPlayer player, InteractionHand castingHand, float partial, PoseStack poseStack,
                         MultiBufferSource buffers, int light) {
        FireballCast cast = Legacies.data(player).fireball;
        Minecraft mc = Minecraft.getInstance();
        float side = player.getMainArm() == HumanoidArm.RIGHT ? 1.0F : -1.0F;
        Hand hand = HANDS.get(player);
        float glow = cast.active() ? fireOnHand(cast, partial) : Mth.clamp(handsTime(hand, partial) / 3.0F, 0.0F, 1.0F);
        Matrix4f armPose = drawArm(player, cast, partial, poseStack, buffers, light, glow);

        Vector3f ball = draw(player, cast, hand, partial, Place.firstPerson(armPose, worldUpInView(mc.gameRenderer.getMainCamera())), buffers, side);
        sawOwnBall(cast, ball == null ? null : toWorld(mc, ball));
    }

    /**
     * Draws the first-person main arm as the game places it, moved by {@code cast}'s throw (or, with no cast, swung as
     * the game's bare hand punches), lit up by {@code glow} (0 to 1). Returns the arm's pose: its pixels / 16 to the
     * view. Also Glacen's frost hand (client.ice.HandFrost).
     */
    public static Matrix4f drawArm(AbstractClientPlayer player, HandCast cast, float partial, PoseStack poseStack, MultiBufferSource buffers,
                                   int light, float glow) {
        // the burning hand (Pyrokinesis) punches as the game's bare hand does; a cast moves the arm itself
        float[] pose = cast.phase() == FireballCast.Phase.THROW ? throwPose(cast.time(partial)) : new float[]{0.0F, 0.0F, 0.0F};
        return drawArm(player, 0.0F, pose[0], pose[1], pose[2], !cast.active(), partial, poseStack, buffers, light, glow);
    }

    /**
     * Draws the first-person main arm as the game places it, moved {@code aside} (to the right +), {@code up} and
     * {@code towards} you (+) or away (-), and turned about its lower end by {@code tilt} degrees (+ tipped back, -
     * forward towards flat); when {@code swings}, swung as the game's bare hand punches. Lit up by {@code glow} (0 to 1).
     * Returns the arm's pose: its pixels / 16 to the view. Also Telekinesis's outstretched hand (client.telekinesis.HoldHand).
     */
    public static Matrix4f drawArm(AbstractClientPlayer player, float aside, float up, float towards, float tilt, boolean swings, float partial,
                                   PoseStack poseStack, MultiBufferSource buffers, int light, float glow) {
        Minecraft mc = Minecraft.getInstance();
        HumanoidArm arm = player.getMainArm();
        float side = arm == HumanoidArm.RIGHT ? 1.0F : -1.0F;
        float swing = swings && player.swingingArm == InteractionHand.MAIN_HAND ? player.getAttackAnim(partial) : 0.0F;
        float swingRoot = Mth.sqrt(swing);

        poseStack.pushPose();
        poseStack.translate(aside, up, towards);
        // the game's own first-person arm place (ItemInHandRenderer.renderPlayerArm, with its swing, without equip)
        poseStack.translate(side * (0.64F - 0.3F * Mth.sin(swingRoot * Mth.PI)), -0.6F + 0.4F * Mth.sin(swingRoot * Mth.TWO_PI),
                -0.72F - 0.4F * Mth.sin(swing * Mth.PI));
        poseStack.mulPose(Axis.XP.rotationDegrees(tilt));
        poseStack.mulPose(Axis.YP.rotationDegrees(side * 45.0F));
        poseStack.mulPose(Axis.YP.rotationDegrees(side * Mth.sin(swingRoot * Mth.PI) * 70.0F));
        poseStack.mulPose(Axis.ZP.rotationDegrees(side * Mth.sin(swing * swing * Mth.PI) * -20.0F));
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
        return armPose;
    }

    /** The real hand keeps still for no animation: the ball rides on it, and is gone when it is thrown. */
    @Override
    public void drawInVr(AbstractClientPlayer player, InteractionHand castingHand, float partial, VrHand where, MultiBufferSource buffers) {
        FireballCast cast = Legacies.data(player).fireball;
        boolean slim = "slim".equals(player.getModelName());
        // the arm model's hand sits beside its shoulder; the real one is centred
        Matrix4f arm = new Matrix4f(where.arm()).translate(-centreX(slim, 1.0F) / 16.0F, 0.0F, 0.0F);
        Place place = new Place(arm, where.view(), new Vector3f(0.0F, 1.0F, 0.0F), where.size(), VR_FLAMES * where.size(), VR_BALL * Vr.scale(),
                0.17F * VR_FLAMES * where.size(), false);
        Vector3f ball = draw(player, cast, HANDS.get(player), partial, place, buffers, 1.0F);
        sawOwnBall(cast, ball == null ? null : where.inWorld(ball));
    }

    /** Remembers where the ball showed as it is thrown: the real one leaves from there. */
    private static void sawOwnBall(FireballCast cast, @Nullable Vec3 at) {
        Minecraft mc = Minecraft.getInstance();
        if (at != null && cast.phase() == FireballCast.Phase.THROW && mc.level != null) {
            ownBall = at;
            ownBallTime = mc.level.getGameTime();
        }
    }

    /**
     * A point drawn with the first-person hand, as a place in the world that shows at the same spot on screen.
     * The hand is drawn with its own fixed 70 degree view; the world with the player's field of view.
     */
    public static Vec3 toWorld(Minecraft mc, Vector3f view) {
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

    /**
     * The end of the throw's drive: the whole arm moved up a little and out, turned forward until the hand is almost
     * flat, pointing away. {up, towards you (+) or away (-), tilt in degrees (+ back)}. Telekinesis's hold too.
     */
    private static final float[] THRUST = {0.04F, -0.42F, -30.0F};

    /** {@link #THRUST}, for the arm out at the end of the throw (a copy). */
    public static float[] thrustPose() {
        return THRUST.clone();
    }

    /**
     * The throw at {@code t} ticks into it, which moves the whole arm and turns it about its lower end: {up, towards you
     * (+) or away (-), tilt in degrees (+ back)}. Wind-up for WINDUP_TICKS (up and back towards you, tipped back), the
     * drive until RELEASE_TICK (forward and away, until almost flat), then the arm settles.
     */
    public static float[] throwPose(float t) {
        float[] rest = {0.0F, 0.0F, 0.0F};
        float[] windup = {0.12F, 0.16F, 32.0F};
        float[] thrust = THRUST;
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
        poseArm(player, model, ageInTicks, Legacies.data(player).fireball);
    }

    /**
     * The arm raised for {@code cast} (a fireball, or Glacen's icicles: client.ice.HandFrost) and swung for its throw.
     * Not while the first-person arm is drawn from the same model.
     */
    public static void poseArm(Player player, HumanoidModel<?> model, float ageInTicks, HandCast cast) {
        if (drawingFirstPerson || !cast.active()) {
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
    public static final class Layer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> implements OwnBody.Shown {
        public Layer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffers, int light, AbstractClientPlayer player, float position,
                           float speed, float partial, float age, float headYaw, float pitch) {
            FireballCast cast = Legacies.data(player).fireball;
            if ((!cast.active() && !handsShow(player)) || player.isInvisible()) {
                return;
            }
            if (player == Minecraft.getInstance().player && Vr.ownEyes()) {
                return; // your own body in VR: the fire is on your real hand (drawInVr)
            }
            if (OwnBody.drawing() && !OwnBody.armsShown()) {
                return; // your own body in first person, looking ahead: the fire is on the first-person hand (HandEffect)
            }
            HumanoidArm arm = player.getMainArm();
            poseStack.pushPose();
            getParentModel().translateToHand(arm, poseStack);
            Matrix4f armPose = new Matrix4f(poseStack.last().pose());
            poseStack.popPose();
            Vector3f worldUp = worldUpInView(Minecraft.getInstance().gameRenderer.getMainCamera());
            draw(player, cast, HANDS.get(player), partial, OwnBody.armsShown() ? Place.ownBody(armPose, worldUp) : Place.model(armPose, worldUp),
                    buffers, arm == HumanoidArm.RIGHT ? 1.0F : -1.0F);
        }
    }

    // ================================================================== the fire

    /** The world's up as seen in the view (the camera looks along -z). */
    public static Vector3f worldUpInView(Camera camera) {
        return new Vector3f(-camera.getLeftVector().y(), camera.getUpVector().y(), -camera.getLookVector().y()).normalize();
    }

    /**
     * Where the fire is drawn: in a space with the camera at the origin ({@code view} takes it to what is drawn).
     *
     * @param arm  the arm's pose: its pixels / 16 to that space
     * @param up   the world's up there
     * @param hand how big the hand is there, 1 on a flat screen and on player models
     * @param flames how big the flames over the hand are there, likewise
     * @param ball how big the ball is there, likewise
     * @param front how far towards the eye the flames over the hand are brought (blocks), so they lie in front of
     *              the faces the camera sees: along the line of sight, so they stay where they are on screen
     * @param overHand the fire is drawn over the hand, not tested against its depth ({@link FireRender#fxOver}): the
     *                 first-person hand, drawn in its own pass, whose edges otherwise cut the flat sheets of flame
     */
    private record Place(Matrix4f arm, Matrix4f view, Vector3f up, float hand, float flames, float ball, float front, boolean overHand) {
        /** In the view itself, at the usual size: the flat screen's hand. */
        static Place firstPerson(Matrix4f arm, Vector3f up) {
            return new Place(arm, new Matrix4f(), up, 1.0F, 1.0F, 1.0F, 0.17F, true);
        }

        /**
         * On a player model (third person, other players): brought further forward, as a hanging hand swings a
         * little behind the body's front, which would hide the flames' inner half (seen from in front).
         */
        static Place model(Matrix4f arm, Vector3f up) {
            float size = modelSize;
            return new Place(arm, new Matrix4f(), up, size, size, size, 0.4F * size, false);
        }

        /**
         * Your own body's hand in first person, looking down (OwnBody): right under the eye, so the flames smaller
         * and not brought towards it (they would fill the view); the ball as big as it is.
         */
        static Place ownBody(Matrix4f arm, Vector3f up) {
            float size = modelSize;
            return new Place(arm, new Matrix4f(), up, 0.55F * size, 0.45F * size, size, 0.0F, false);
        }
    }

    /** The flames and the ball on an arm. Returns where the ball is drawn, if it is. */
    @Nullable
    private static Vector3f draw(Player player, FireballCast cast, @Nullable Hand hand, float partial, Place place, MultiBufferSource buffers,
                                 float side) {
        Matrix4f armPose = place.arm();
        Vector3f up = place.up();
        boolean slim = player instanceof AbstractClientPlayer client && "slim".equals(client.getModelName());
        VertexConsumer out = buffers.getBuffer(place.overHand() ? FireRender.fxOver(FireRender.SHEET) : FireRender.fx(FireRender.SHEET));
        Matrix4f view = place.view();
        float time = player.tickCount + partial;
        FireballCast.Phase phase = cast.phase();
        float t = cast.time(partial);

        // where the ball floats: past the fingertips and a little above the hand
        float cx = centreX(slim, side);
        Vector3f hover = armPose.transformPosition(cx / 16.0F, (FINGERTIPS + BALL_PAST * place.ball() / place.hand()) / 16.0F, 0.0F, new Vector3f())
                .fma(BALL_LIFT * place.ball(), up);
        Vector3f tips = armPose.transformPosition(cx / 16.0F, (FINGERTIPS + 0.5F) / 16.0F, 0.0F, new Vector3f());
        Vector3f middle = armPose.transformPosition(cx / 16.0F, (WRIST + FINGERTIPS) / 32.0F, 0.0F, new Vector3f());

        // the burning hand: the conjure's own fire, up to where it covers the whole hand, kept there: the moment
        // before it would draw together into the ball (no ball forms)
        if (!cast.active()) {
            float p = handsTime(hand, partial) / FireballCast.CONJURE_TICKS;
            mantle(out, view, armPose, up, place, slim, cx, time, middle, hover, p, burnBottom(p), burnTop(p), 0.0F);
            return null;
        }

        // the hand's own fire (conjure, and its last flames drawing into the ball as it pops)
        if (hand != null && (phase == FireballCast.Phase.CONJURE || phase == FireballCast.Phase.POP)) {
            float gather = phase == FireballCast.Phase.POP ? smooth(0.0F, 1.0F, t / (FireballCast.POP_TICKS * 0.6F)) : 0.0F;
            float p = phase == FireballCast.Phase.CONJURE ? Mth.clamp(t / FireballCast.CONJURE_TICKS, 0.0F, 1.0F) : 1.0F;
            mantle(out, view, armPose, up, place, slim, cx, time, middle, hover, p, burnBottom(p), burnTop(p), gather);
        }

        // the ball
        float ballRadius = BALL_RADIUS * place.ball();
        float radius = ballRadius;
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
                at.fma(radius - ballRadius + 0.012F * place.ball() * Mth.sin(time * 0.28F), up);
            }
            case THROW -> {
                // it goes when its real fireball appears (the server lets go at RELEASE_TICK, and that news
                // comes as late as the news that the throw began), a tick later at the latest
                if ((hand != null && hand.ballOut) || t >= FireballCast.RELEASE_TICK + 1) {
                    return null;
                }
                radius *= cast.size(partial);
                at.fma(radius - ballRadius, up);
            }
            default -> {
                return null;
            }
        }
        float flash = hand == null ? 0.0F : Math.max(0.0F, hand.flash - partial * 0.34F);
        if (flash > 0.0F) {
            Flames.sprite(out, view, at, up, 0.0F, radius * 9.0F * flash, Flames.GLOW, Flames.BITS, 0.9F * flash, 0.6F * flash, 0.3F * flash, 0.0F);
        }
        Flames.ball(out, view, at, radius, time + player.getId() * 7, up, alpha);
        return at;
    }

    /**
     * The fire covering the hand at conjure progress {@code p}, from {@code bottom} to {@code top} along it (the
     * arm model's pixels), drawing into the ball at {@code hover} as it {@code gather}s.
     * A glow, and sheets of flowing flame laid along the burning part of the hand, from below the wrist, overlapping
     * so they read as one, wide enough that the flame in them (which fills under half of a sheet's width) covers the
     * hand all round, just in front of the faces the camera sees; their flames rise with the world, whichever way
     * the hand points.
     */
    private static void mantle(VertexConsumer out, Matrix4f view, Matrix4f armPose, Vector3f up, Place place, boolean slim, float cx, float time,
                               Vector3f middle, Vector3f hover, float p, float bottomEdge, float top, float gather) {
        if (p <= 0.0F) {
            return;
        }
        float glow = p;
        Flames.sprite(out, view, middle, up, 0.0F, place.ball() * 0.55F * (0.4F + 0.6F * p) * (1.0F - gather),
                Flames.GLOW, Flames.BITS, 0.5F * glow, 0.24F * glow, 0.06F * glow, 0.0F);
        Vector3f base = new Vector3f();
        float bottom = bottomEdge - 2.0F;
        // small at the wrist at first, growing as it spreads (and back, as the burning hand goes out)
        float width = ((slim ? 3.0F : 4.0F) * 2.1F + 4.2F) / 16.0F * (0.35F + 0.65F * p) * place.flames();
        for (int i = 0; i < MANTLE_SHEETS; i++) {
            float along = (i + 0.5F) / MANTLE_SHEETS;
            float y = Mth.lerp(along, bottom, top);
            armPose.transformPosition(cx / 16.0F, y / 16.0F, 0.0F, base);
            float towardEye = place.front() / Math.max(0.05F, base.length());
            base.mul(1.0F - towardEye);
            float size = width;
            // the top sheet rises higher: the flames streaming up off the hand (wide sheets, but not much taller)
            float height = width * (i == MANTLE_SHEETS - 1 ? 1.0F : 0.85F);
            // each sheet's dense lower part lies on the hand, its flames above
            base.fma(0.3F * height * 0.5F, up);
            if (gather > 0.0F) {
                base.lerp(hover, gather);
                size *= 1.0F - 0.8F * gather;
                height *= 1.0F - 0.8F * gather;
            }
            float c = smooth(0.0F, 0.3F, p) * (1.0F - 0.5F * gather);
            float roll = 0.12F * Flames.wobble(time * 0.1F, i * 2.7F);
            Flames.flowing(out, view, base, up, roll, size, height, Flames.MANTLE,
                    time * MANTLE_FLOW + Flames.hash(i) * Flames.FLOW_FRAMES, c, c, c, c);
        }
    }

    /** Ease out with a little overshoot: the ball pops up past its place and settles. */
    private static float backOut(float x) {
        float c = 1.9F;
        float k = x - 1.0F;
        return 1.0F + (c + 1.0F) * k * k * k + c * k * k;
    }

    public static float smooth(float edge0, float edge1, float x) {
        float t = Mth.clamp((x - edge0) / (edge1 - edge0), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

}
