package net.scarab.lorienlegacies.client.fire;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.client.vr.Vr;
import net.scarab.lorienlegacies.client.vr.VrPose;
import net.scarab.lorienlegacies.data.Legacies;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Human Fireball's fire over the whole body (piece 20), for every player the client draws: the look of the burning
 * hand (HandFire's flowing sheets of flame) laid along every part of the body. Lit, it starts at the feet and climbs,
 * growing as it goes: the legs, then the body, then the arms (from the shoulders down to the hands), the head last;
 * going out it runs back the same way. The game's own "on fire" flames stay hidden meanwhile (the body and the
 * screen: client mixins).
 * <ul>
 *   <li>On player models: a layer (third person, other players, the tutorial's hologram figure).</li>
 *   <li>Your own body in first person: while it burns the body is drawn in first person, without the head, in place
 *   of the first-person hands, so looking down you see it all burn; lighting it tilts the camera down to watch the
 *   climb and gives it back.</li>
 *   <li>In VR: the flames are drawn round where your body is (under the headset, the arms out to the controllers);
 *   the view is never moved.</li>
 * </ul>
 */
public final class BodyFire {
    /** Ticks for the flames to climb from the feet over the whole body (and to go out again). */
    public static final int CLIMB_TICKS = 24;
    /** Where each part's fire runs in the climb (0 the feet catching, 1 all of it covered): start, end. */
    private static final float LEGS_FROM = 0.0F, LEGS_TO = 0.35F;
    private static final float BODY_FROM = 0.25F, BODY_TO = 0.6F;
    private static final float ARMS_FROM = 0.5F, ARMS_TO = 0.85F;
    private static final float HEAD_FROM = 0.75F, HEAD_TO = 1.0F;
    private static final float FLOW = 1.3F;
    /**
     * Your own body in first person: a box-shaped body seen from straight above shows only its shoulders, so it is
     * leant back this far about the feet (its front then faces up at the eye) and moved this far forward (blocks),
     * the neck just behind the eye: looking down you see your chest, arms, legs and feet.
     */
    public static final float LEAN_DEGREES = 35.0F;
    public static final float SHIFT_FORWARD = 0.75F;
    /** ...and its flames this much smaller than on a body seen from outside: they are right under the eye. */
    private static final float OWN_FLAMES = 0.55F;

    /** The camera's tilt when lit (flat screen, first person): down over TILT_DOWN, held, back up by TILT_END. */
    private static final float TILT_PITCH = 75.0F;
    private static final int TILT_DOWN = 7;
    private static final int TILT_HOLD = CLIMB_TICKS + 4;
    private static final int TILT_END = TILT_HOLD + 8;

    private static final Map<Player, State> STATES = new WeakHashMap<>();
    private static int tilt = -1;
    private static float tiltFrom;

    private BodyFire() {
    }

    private static final class State {
        int lit;
        int litBefore;
    }

    // ================================================================== state

    /** Every client tick, for every player in the world (and the hologram's figure): the fire climbs or goes out. */
    public static void tick(Player player) {
        boolean on = Legacies.data(player).humanFireball;
        State state = STATES.get(player);
        if (state == null) {
            if (!on) {
                return;
            }
            state = new State();
            STATES.put(player, state);
        }
        state.litBefore = state.lit;
        state.lit = on ? Math.min(state.lit + 1, CLIMB_TICKS) : Math.max(state.lit - 1, 0);
        Minecraft mc = Minecraft.getInstance();
        if (player == mc.player && on && state.litBefore == 0 && !Vr.active() && mc.options.getCameraType().isFirstPerson()) {
            tilt = 0;
            tiltFrom = player.getXRot();
        }
        if (!on && state.lit == 0 && state.litBefore == 0) {
            STATES.remove(player);
        }
    }

    /** Every client tick: the camera's tilt to watch your own body light. */
    public static void tickCamera(Minecraft mc) {
        if (tilt < 0 || mc.player == null) {
            tilt = -1;
            return;
        }
        tilt++;
        float pitch;
        if (tilt <= TILT_DOWN) {
            pitch = Mth.lerp(HandFire.smooth(0.0F, 1.0F, tilt / (float) TILT_DOWN), tiltFrom, TILT_PITCH);
        } else if (tilt <= TILT_HOLD) {
            pitch = TILT_PITCH;
        } else {
            pitch = Mth.lerp(HandFire.smooth(0.0F, 1.0F, (tilt - TILT_HOLD) / (float) (TILT_END - TILT_HOLD)), TILT_PITCH, tiltFrom);
        }
        mc.player.xRotO = mc.player.getXRot();
        mc.player.setXRot(pitch);
        if (tilt >= TILT_END || !mc.options.getCameraType().isFirstPerson()) {
            tilt = -1;
        }
    }

    /** The camera is being tilted to watch the flames climb: the mouse does not turn the view meanwhile. */
    public static boolean tilting() {
        return tilt >= 0;
    }

    /** How far the fire has climbed, 0 (none) to 1 (the whole body). */
    public static float progress(Player player, float partial) {
        State state = STATES.get(player);
        return state == null ? 0.0F : Mth.lerp(partial, state.litBefore, state.lit) / CLIMB_TICKS;
    }

    /** This entity burns all over with Human Fireball, or is going out: the game's own fire is not drawn on it. */
    public static boolean hidesVanillaFire(Entity entity) {
        return entity instanceof Player player && (Legacies.data(player).humanFireball || STATES.containsKey(player));
    }

    /** Your own body is drawn in first person now (flat screen, first person, while it burns). */
    public static boolean ownBodyView() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && hidesVanillaFire(mc.player) && !Vr.active() && mc.options.getCameraType().isFirstPerson();
    }

    /** Where a player's main hand is now, in the world: where the burning hand's fire starts creeping from. */
    public static Vec3 handPosition(Player player, float partial) {
        Minecraft mc = Minecraft.getInstance();
        float side = player.getMainArm() == HumanoidArm.RIGHT ? 1.0F : -1.0F;
        if (player == mc.player && Vr.active()) {
            VrPose hand = Vr.hand(InteractionHand.MAIN_HAND);
            if (hand != null) {
                return hand.position();
            }
        }
        if (player == mc.player && mc.options.getCameraType().isFirstPerson()) {
            Vec3 look = player.getViewVector(partial);
            Vec3 right = look.cross(new Vec3(0.0, 1.0, 0.0));
            right = right.lengthSqr() < 1.0E-6 ? new Vec3(1.0, 0.0, 0.0) : right.normalize();
            Vec3 up = right.cross(look).normalize();
            return player.getEyePosition(partial).add(look.scale(0.7)).add(right.scale(0.3 * side)).add(up.scale(-0.22));
        }
        float yaw = (float) Math.toRadians(Mth.lerp(partial, player.yBodyRotO, player.yBodyRot));
        Vec3 forward = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
        Vec3 right = new Vec3(-Math.cos(yaw), 0.0, -Math.sin(yaw));
        return player.getPosition(partial).add(0.0, 1.25, 0.0).add(forward.scale(0.45)).add(right.scale(0.35 * side));
    }

    // ================================================================== drawing

    /** Which part of a part's own fire is lit at overall climb {@code p}. */
    private static float part(float p, float from, float to) {
        return Mth.clamp((p - from) / (to - from), 0.0F, 1.0F);
    }

    /**
     * Flowing sheets of flame along a part, from {@code a} to {@code b} (positions with the eye at the origin), lit
     * from {@code a} up to {@code lit} (0 to 1) of the way; each sheet grows as the fire reaches it. Brought
     * {@code front} towards the eye, so they lie in front of the faces the camera sees.
     */
    private static void along(VertexConsumer out, Matrix4f view, Vector3f up, Vector3f a, Vector3f b, float width, float lit,
                              float front, float time, int seed) {
        if (lit <= 0.0F) {
            return;
        }
        float length = a.distance(b);
        int sheets = Math.max(2, Mth.ceil(length / (width * 0.5F)));
        Vector3f base = new Vector3f();
        for (int i = 0; i < sheets; i++) {
            float at = (i + 0.5F) / sheets;
            float k = Mth.clamp((lit * 1.3F - at) / 0.3F, 0.0F, 1.0F);
            if (k <= 0.0F) {
                continue;
            }
            a.lerp(b, at, base);
            float towardEye = front / Math.max(0.05F, base.length());
            base.mul(1.0F - Math.min(towardEye, 0.9F));
            float w = width * (0.4F + 0.6F * k);
            float h = w * 0.95F;
            base.fma(0.15F * h, up);
            float c = HandFire.smooth(0.0F, 1.0F, k);
            float roll = 0.12F * Flames.wobble(time * 0.1F, seed * 3.1F + i * 2.7F);
            Flames.flowing(out, view, base, up, roll, w, h, Flames.MANTLE,
                    time * FLOW + Flames.hash(seed * 13 + i) * Flames.FLOW_FRAMES, c, c, c, c);
        }
    }

    /** A glow over the burning body, as the burning hand has over the hand. */
    private static void glow(VertexConsumer out, Matrix4f view, Vector3f up, Vector3f at, float size, float p) {
        Flames.sprite(out, view, at, up, 0.0F, size * (0.5F + 0.5F * p), Flames.GLOW, Flames.BITS, 0.45F * p, 0.22F * p, 0.05F * p, 0.0F);
    }

    /** Draws Human Fireball's fire on a player model (third person, other players, the hologram's figure, your body in first person). */
    public static final class Layer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        public Layer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffers, int light, AbstractClientPlayer player, float position,
                           float speed, float partial, float age, float headYaw, float pitch) {
            float p = progress(player, partial);
            if (p <= 0.0F || player.isInvisible()) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            if (player == mc.player && Vr.ownEyes()) {
                return; // your own body in VR: drawn round where you are (renderVr)
            }
            boolean own = player == mc.player && !mc.gameRenderer.getMainCamera().isDetached();
            PlayerModel<AbstractClientPlayer> model = getParentModel();
            boolean slim = "slim".equals(player.getModelName());
            float size = HandFire.modelSize * (own ? OWN_FLAMES : 1.0F);
            float front = own ? 0.0F : 0.3F * size;
            Vector3f up = HandFire.worldUpInView(mc.gameRenderer.getMainCamera());
            VertexConsumer out = buffers.getBuffer(FireRender.fx(FireRender.SHEET));
            Matrix4f view = new Matrix4f();
            float time = player.tickCount + partial + player.getId() * 5;
            float limb = 0.6F * size;
            float trunk = 1.0F * size;
            float legs = part(p, LEGS_FROM, LEGS_TO);
            float body = part(p, BODY_FROM, BODY_TO);
            float arms = part(p, ARMS_FROM, ARMS_TO);
            float head = part(p, HEAD_FROM, HEAD_TO);
            // the legs from the feet up, the body from the waist up, the arms from the shoulders down, the head from the neck up
            draw(out, view, up, poseStack, model.rightLeg, 0.0F, 12.0F, 0.0F, limb, legs, front, time, 1);
            draw(out, view, up, poseStack, model.leftLeg, 0.0F, 12.0F, 0.0F, limb, legs, front, time, 2);
            draw(out, view, up, poseStack, model.body, 0.0F, 12.0F, 0.0F, trunk, body, front, time, 3);
            float armX = slim ? 0.5F : 1.0F;
            draw(out, view, up, poseStack, model.rightArm, -armX, -2.0F, 10.0F, limb, arms, front, time, 4);
            draw(out, view, up, poseStack, model.leftArm, armX, -2.0F, 10.0F, limb, arms, front, time, 5);
            if (!own) {
                draw(out, view, up, poseStack, model.head, 0.0F, 0.0F, -8.0F, trunk, head, front, time, 6);
            }
            if (!own) {   // right under the eye it would only tint the whole view
                poseStack.pushPose();
                model.body.translateAndRotate(poseStack);
                Vector3f middle = poseStack.last().pose().transformPosition(0.0F, 6.0F / 16.0F, 0.0F, new Vector3f());
                poseStack.popPose();
                glow(out, view, up, middle, 1.4F * size, p);
            }
        }

        /** The fire along one part of the model, at x (its pixels), from y {@code from} to y {@code to}. */
        private static void draw(VertexConsumer out, Matrix4f view, Vector3f up, PoseStack poseStack, ModelPart part, float x, float from,
                                 float to, float width, float lit, float front, float time, int seed) {
            if (lit <= 0.0F) {
                return;
            }
            poseStack.pushPose();
            part.translateAndRotate(poseStack);
            Matrix4f pose = poseStack.last().pose();
            Vector3f a = pose.transformPosition(x / 16.0F, from / 16.0F, 0.0F, new Vector3f());
            Vector3f b = pose.transformPosition(x / 16.0F, to / 16.0F, 0.0F, new Vector3f());
            poseStack.popPose();
            along(out, view, up, a, b, width, lit, front, time, seed);
        }
    }

    /**
     * Your own body in VR: the headset's view is never moved, and the body Vivecraft may or may not draw is not
     * relied on, so the flames are drawn round where your body is: the legs and body under the headset, facing the
     * way it faces, the arms from the shoulders out to the controllers.
     */
    public static void renderVr(WorldRenderContext context) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || !Vr.ownEyes() || player.isInvisible()) {
            return;
        }
        float partial = context.tickDelta();
        float p = progress(player, partial);
        VrPose headPose = Vr.head();
        if (p <= 0.0F || headPose == null) {
            return;
        }
        float s = Vr.scale();
        Vec3 cam = context.camera().getPosition();
        Vector3f facing = new Vector3f(headPose.forward().x, 0.0F, headPose.forward().z);
        if (facing.lengthSquared() < 1.0E-6F) {
            facing.set(0.0F, 0.0F, 1.0F);
        }
        facing.normalize();
        Vector3f right = facing.cross(new Vector3f(0.0F, 1.0F, 0.0F), new Vector3f()).normalize();
        Vec3 feet = new Vec3(headPose.position().x, player.getPosition(partial).y, headPose.position().z);
        Vector3f base = new Vector3f((float) (feet.x - cam.x), (float) (feet.y - cam.y), (float) (feet.z - cam.z)).fma(-0.08F * s, facing);
        Vector3f up = new Vector3f(0.0F, 1.0F, 0.0F);
        Matrix4f view = context.matrixStack().last().pose();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        RenderType type = FireRender.fx(FireRender.SHEET);
        VertexConsumer out = buffers.getBuffer(type);
        float time = player.tickCount + partial;
        float limb = 0.5F * s;
        float legs = part(p, LEGS_FROM, LEGS_TO);
        float body = part(p, BODY_FROM, BODY_TO);
        float arms = part(p, ARMS_FROM, ARMS_TO);
        for (int side = -1; side <= 1; side += 2) {
            Vector3f foot = new Vector3f(base).fma(0.12F * s * side, right);
            Vector3f hip = new Vector3f(foot).fma(0.75F * s, up);
            along(out, view, up, foot, hip, limb, legs, 0.0F, time, side + 2);
        }
        Vector3f waist = new Vector3f(base).fma(0.75F * s, up);
        Vector3f neck = new Vector3f(base).fma(1.38F * s, up);
        along(out, view, up, waist, neck, 0.8F * s, body, 0.0F, time, 3);
        boolean rightMain = player.getMainArm() == HumanoidArm.RIGHT;
        for (InteractionHand hand : InteractionHand.values()) {
            VrPose pose = Vr.hand(hand);
            if (pose == null) {
                continue;
            }
            float side = (hand == InteractionHand.MAIN_HAND) == rightMain ? 1.0F : -1.0F;
            Vector3f shoulder = new Vector3f(neck).fma(-0.05F * s, up).fma(0.32F * s * side, right);
            Vector3f at = new Vector3f((float) (pose.position().x - cam.x), (float) (pose.position().y - cam.y), (float) (pose.position().z - cam.z));
            // smaller than the legs' flames: the arms are right by the eyes
            along(out, view, up, shoulder, at, limb * 0.6F, arms, 0.0F, time, hand.ordinal() + 4);
        }
        glow(out, view, up, new Vector3f(waist).fma(0.3F * s, up), 1.2F * s, p);
        buffers.endBatch(type);
    }
}
