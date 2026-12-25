package net.scarab.lorienlegacies.client.fire;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.client.body.OwnBody;
import net.scarab.lorienlegacies.client.vr.Vr;
import net.scarab.lorienlegacies.client.vr.VrPose;
import net.scarab.lorienlegacies.data.Legacies;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Human Fireball's fire over the whole body (piece 20), for every player the client draws: a skin of fire wrapped
 * close round every part of the body, hugging its shape, with licks of flame rising from it (piece 21). Lit, it starts
 * at the feet and climbs: the legs, then the body, then the arms (from the shoulders down to the hands), the head last;
 * going out it runs back the same way. The game's own "on fire" flames stay hidden meanwhile (the body and the
 * screen: client mixins).
 * <ul>
 *   <li>On player models: a layer (third person, other players, the tutorial's hologram figure).</li>
 *   <li>Your own body in first person (OwnBody, piece 21): looking down you see your legs, body and arms burn,
 *   the flames smaller near the eye; lighting it tilts the view down to watch (flat screen).</li>
 *   <li>In VR: on the body Vivecraft draws for you (OwnBody has it shown), its arms at the controllers; the view is
 *   never moved.</li>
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
    /** Your own body in first person: its flames this much smaller than on a body seen from outside, being right under the eye. */
    private static final float OWN_FLAMES = 0.8F;
    /** ...and nearer the eye than this (blocks) smaller still, down to a quarter: the flames by your chest would fill the view. */
    private static final float OWN_NEAR = 0.9F;

    /**
     * Lighting it with your own body seen (flat screen, first person) tilts the view down to watch the flames climb
     * your body: down over TILT_DOWN, held while they climb, then back where it was by TILT_END; the mouse does not
     * turn the view meanwhile (piece 20; gone in piece 21 and back: the user, "it doesnt force me to look down").
     */
    private static final float TILT_PITCH = 82.0F;
    private static final int TILT_DOWN = 7;
    private static final int TILT_HOLD = CLIMB_TICKS + 4;
    private static final int TILT_END = TILT_HOLD + 8;
    private static int tilt = -1;
    private static float tiltFrom;

    private static final Map<Player, State> STATES = new WeakHashMap<>();
    /** While your own first-person body's flames are drawn: OWN_NEAR, else 0. */
    private static float near;
    /** How many of your own body's parts its skin of fire was last drawn on (the tests). */
    private static int ownSkinned;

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
        if (player == Minecraft.getInstance().player && on && state.litBefore == 0 && OwnBody.shown()) {
            tilt = 0;
            tiltFrom = player.getXRot();
        }
        if (!on && state.lit == 0 && state.litBefore == 0) {
            STATES.remove(player);
        }
    }

    /** Every client tick: the view's tilt down to watch your own body light, and back. */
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
        if (tilt >= TILT_END || !OwnBody.shown()) {
            tilt = -1;
        }
    }

    /** The view is being tilted to watch the flames climb: the mouse does not turn it meanwhile. */
    public static boolean tilting() {
        return tilt >= 0;
    }

    /** How far the fire has climbed, 0 (none) to 1 (the whole body). */
    public static float progress(Player player, float partial) {
        State state = STATES.get(player);
        return state == null ? 0.0F : Mth.lerp(partial, state.litBefore, state.lit) / CLIMB_TICKS;
    }

    /** How many of your own body's parts (of the legs, body, arms and head) the skin of fire was last drawn on. */
    public static int skinnedParts() {
        return ownSkinned;
    }

    /** This entity burns all over with Human Fireball, or is going out: the game's own fire is not drawn on it. */
    public static boolean hidesVanillaFire(Entity entity) {
        return entity instanceof Player player && (Legacies.data(player).humanFireball || STATES.containsKey(player));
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

    /** A glow over the burning body, as the burning hand has over the hand. */
    private static void glow(VertexConsumer out, Matrix4f view, Vector3f up, Vector3f at, float size, float p) {
        Flames.sprite(out, view, at, up, 0.0F, size * (0.5F + 0.5F * p), Flames.GLOW, Flames.BITS, 0.45F * p, 0.22F * p, 0.05F * p, 0.0F);
    }

    /**
     * Draws Human Fireball's fire on a player model (third person, other players, the hologram's figure, your body in
     * first person). The fire hugs the body's shape (the user, piece 21: "follow your shape", then "must body shape
     * hug ... uniform and natural and covering"): every part's box (each leg, the body, each arm, the head) is wrapped
     * in a skin of fire lying close on it, two layers deep like an armour layer, one seamless sheet of flame on each
     * face streaming upward, moving with the part. Nothing stands off the body: rows of flame sheets on the sides
     * showed as stacked tiles ("wrapped in toilet paper") and the ones on the sides of the head and arms stuck out
     * edge-on. Licks of flame rise from the top of the head and the shoulders, and from the edge of the fire while it
     * climbs; they face the camera, so they are never seen edge-on.
     */
    public static final class Layer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> implements OwnBody.Shown {
        /** The skin's two layers: how far out from the part's box (pixels: over the skin's outer layer; over armour). */
        private static final float INNER = 0.75F, OUTER = 1.1F;
        /** How fast each layer's flames stream up (tiles a tick), and how bright the outer one is. */
        private static final float INNER_RISE = 0.05F, OUTER_RISE = 0.085F;
        private static final float OUTER_BRIGHT = 0.5F;
        /** The flames' tile (body_fire.png) on the model, in pixels: a body's front (8 by 12) shows a little over one. */
        private static final float TILE = 10.0F;
        /** The climbing fire's edge fades out over this many pixels. */
        private static final float EDGE = 3.0F;
        /** A lick of flame: width and height (pixels), and one lick's life (ticks), from rising to dying down. */
        private static final float LICK_W = 8.0F, LICK_H = 10.0F, LICK_TICKS = 14.0F;
        private static final Matrix4f NONE = new Matrix4f();

        /**
         * A part's box in the model's pixels (y down: {@code top} is the smaller y). {@code dy} puts its y on the
         * body's, so the flames run on across the joints standing still. Its fire climbs from the bottom, or from the
         * top ({@code fromTop}: an arm, from the shoulder down). {@code capTop}, {@code capBottom}: the skin closes over
         * that end too, standing out from it (the head's crown, an arm's shoulder and hand); elsewhere it ends flush,
         * so the skins of two parts meet without a seam. {@code licks}: licks of flame rising from its top.
         */
        private record Box(float x0, float x1, float top, float bottom, float z0, float z1, float dy, boolean fromTop,
                           boolean capTop, boolean capBottom, int licks) {
        }

        private static final Box LEG = new Box(-2.0F, 2.0F, 0.0F, 12.0F, -2.0F, 2.0F, 12.0F, false, false, false, 0);
        private static final Box BODY = new Box(-4.0F, 4.0F, 0.0F, 12.0F, -2.0F, 2.0F, 0.0F, false, false, false, 0);
        private static final Box HEAD = new Box(-4.0F, 4.0F, -8.0F, 0.0F, -4.0F, 4.0F, 0.0F, false, true, false, 4);
        private static final Box RIGHT_ARM = new Box(-3.0F, 1.0F, -2.0F, 10.0F, -2.0F, 2.0F, 2.0F, true, true, true, 2);
        private static final Box LEFT_ARM = new Box(-1.0F, 3.0F, -2.0F, 10.0F, -2.0F, 2.0F, 2.0F, true, true, true, 2);
        private static final Box RIGHT_ARM_SLIM = new Box(-2.0F, 1.0F, -2.0F, 10.0F, -2.0F, 2.0F, 2.0F, true, true, true, 2);
        private static final Box LEFT_ARM_SLIM = new Box(-1.0F, 2.0F, -2.0F, 10.0F, -2.0F, 2.0F, 2.0F, true, true, true, 2);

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
            // your own body in VR: Vivecraft draws and poses it (asked by OwnBody), its arms at the controllers
            boolean vrOwn = player == mc.player && Vr.ownEyes();
            boolean own = OwnBody.drawing() || vrOwn;   // your own body in first person: no head, the arms only looking down
            PlayerModel<AbstractClientPlayer> model = getParentModel();
            boolean slim = "slim".equals(player.getModelName());
            float size = HandFire.modelSize * (own ? OWN_FLAMES : 1.0F);
            float time = player.tickCount + partial + player.getId() * 5;
            // the legs from the feet up, the body from the waist up, the arms from the shoulders down, the head from the neck up
            Parts parts = new Parts();
            parts.add(poseStack, model.rightLeg, LEG, part(p, LEGS_FROM, LEGS_TO));
            parts.add(poseStack, model.leftLeg, LEG, part(p, LEGS_FROM, LEGS_TO));
            parts.add(poseStack, model.body, BODY, part(p, BODY_FROM, BODY_TO));
            if (!own || OwnBody.armsShown() || vrOwn) {   // your own arms burn on the body when it shows them, else on the first-person hands
                float arms = part(p, ARMS_FROM, ARMS_TO);
                parts.add(poseStack, model.rightArm, slim ? RIGHT_ARM_SLIM : RIGHT_ARM, arms);
                parts.add(poseStack, model.leftArm, slim ? LEFT_ARM_SLIM : LEFT_ARM, arms);
            }
            if (!own) {
                parts.add(poseStack, model.head, HEAD, part(p, HEAD_FROM, HEAD_TO));
            }
            if (player == mc.player) {
                ownSkinned = parts.count;
            }
            // all the skins first, then the licks and the glow: asking for the next buffer finishes the one before
            VertexConsumer skin = buffers.getBuffer(FireRender.fx(FireRender.BODY_FIRE));
            for (int i = 0; i < parts.count; i++) {
                skin(skin, parts.pose[i], parts.box[i], parts.lit[i], time);
            }
            VertexConsumer flames = buffers.getBuffer(FireRender.fx(FireRender.SHEET));
            Vector3f up = HandFire.worldUpInView(mc.gameRenderer.getMainCamera());
            near = own ? OWN_NEAR : 0.0F;
            for (int i = 0; i < parts.count; i++) {
                licks(flames, parts.pose[i], parts.box[i], parts.lit[i], up, size, time, i + 1);
            }
            near = 0.0F;
            if (!own) {
                poseStack.pushPose();
                model.body.translateAndRotate(poseStack);
                Vector3f middle = poseStack.last().pose().transformPosition(0.0F, 6.0F / 16.0F, 0.0F, new Vector3f());
                poseStack.popPose();
                glow(flames, NONE, up, middle, 0.9F * size, p);
            }
        }

        /** The burning parts this frame: where each is (its pose, from the model's pixels to the camera's space), its box, how lit. */
        private static final class Parts {
            final Matrix4f[] pose = new Matrix4f[6];
            final Box[] box = new Box[6];
            final float[] lit = new float[6];
            int count;

            void add(PoseStack poseStack, ModelPart part, Box box, float lit) {
                if (lit <= 0.0F || !part.visible) {
                    return;
                }
                poseStack.pushPose();
                part.translateAndRotate(poseStack);
                pose[count] = new Matrix4f(poseStack.last().pose());
                poseStack.popPose();
                this.box[count] = box;
                this.lit[count] = lit;
                count++;
            }
        }

        /** How far (pixels) from where a part catches its fire has spread, lit {@code lit} of the way. */
        private static float reach(Box b, float lit) {
            return lit * (b.bottom - b.top + EDGE);
        }

        /** How lit the skin is {@code s} pixels from where the part catches: fully behind the climbing edge, fading over EDGE. */
        private static float cover(float reach, float s) {
            return Mth.clamp((reach - s) / EDGE, 0.0F, 1.0F);
        }

        /** The skin of fire on one part: its two layers. */
        private static void skin(VertexConsumer out, Matrix4f pose, Box b, float lit, float time) {
            float reach = reach(b, lit);
            layer(out, pose, b, reach, INNER, time * INNER_RISE, 0.0F, 1.0F, 1.0F);
            layer(out, pose, b, reach, OUTER, time * OUTER_RISE, 0.43F, -1.0F, OUTER_BRIGHT);   // mirrored: other flames
        }

        /**
         * One layer of the skin, {@code out} pixels off the box: its four sides, its top and its bottom, the flames
         * scrolled up by {@code rise} tiles, the tile shifted by {@code shift} and turned by {@code flip} (1 or -1).
         */
        private static void layer(VertexConsumer out, Matrix4f pose, Box b, float reach, float off, float rise, float shift,
                                  float flip, float bright) {
            float x0 = b.x0 - off, x1 = b.x1 + off, z0 = b.z0 - off, z1 = b.z1 + off;
            float top = b.top - (b.capTop ? off : 0.0F);
            float bottom = b.bottom + (b.capBottom ? off : 0.0F);
            float w = x1 - x0, d = z1 - z0;
            // round the box: the front, the left of the model, the back, the right; the tile runs on round the corners
            side(out, pose, b, reach, x0, z0, x1, z0, 0.0F, top, bottom, rise, shift, flip, bright);
            side(out, pose, b, reach, x1, z0, x1, z1, w, top, bottom, rise, shift, flip, bright);
            side(out, pose, b, reach, x1, z1, x0, z1, w + d, top, bottom, rise, shift, flip, bright);
            side(out, pose, b, reach, x0, z1, x0, z0, w + d + w, top, bottom, rise, shift, flip, bright);
            float height = b.bottom - b.top;
            cap(out, pose, top, x0, x1, z0, z1, rise, shift, flip, bright * cover(reach, b.fromTop ? 0.0F : height));
            cap(out, pose, bottom, x0, x1, z0, z1, rise, shift, flip, bright * cover(reach, b.fromTop ? height : 0.0F));
        }

        /**
         * One side, from ({@code ax}, {@code az}) to ({@code bx}, {@code bz}), {@code along} pixels round the box from the
         * front's left edge, from {@code top} to {@code bottom}: lit behind the climbing edge, fading over it, so cut
         * into bands where the light changes (each band's light runs evenly from its top to its bottom).
         */
        private static void side(VertexConsumer out, Matrix4f pose, Box b, float reach, float ax, float az, float bx, float bz,
                                 float along, float top, float bottom, float rise, float shift, float flip, float bright) {
            float length = Math.abs(bx - ax) + Math.abs(bz - az);
            float u0 = shift + flip * along / TILE;
            float u1 = shift + flip * (along + length) / TILE;
            // where the light changes: the climbing edge's two sides, as heights on the part
            float edgeIn = b.fromTop ? b.top + reach - EDGE : b.bottom - reach + EDGE;
            float edgeOut = b.fromTop ? b.top + reach : b.bottom - reach;
            float[] ys = {top, Math.min(edgeIn, edgeOut), Math.max(edgeIn, edgeOut), bottom};
            for (int i = 0; i < 3; i++) {
                float ya = Mth.clamp(ys[i], top, bottom);
                float yb = Mth.clamp(ys[i + 1], top, bottom);
                if (yb - ya < 0.01F) {
                    continue;
                }
                float la = bright * cover(reach, b.fromTop ? ya - b.top : b.bottom - ya);
                float lb = bright * cover(reach, b.fromTop ? yb - b.top : b.bottom - yb);
                if (la < 0.01F && lb < 0.01F) {
                    continue;
                }
                float va = (ya + b.dy) / TILE + rise;
                float vb = (yb + b.dy) / TILE + rise;
                corner(out, pose, ax, yb, az, u0, vb, lb);
                corner(out, pose, bx, yb, bz, u1, vb, lb);
                corner(out, pose, bx, ya, bz, u1, va, la);
                corner(out, pose, ax, ya, az, u0, va, la);
            }
        }

        /** The skin over an end of the box (at height {@code y}), its flames streaming back across it. */
        private static void cap(VertexConsumer out, Matrix4f pose, float y, float x0, float x1, float z0, float z1,
                                float rise, float shift, float flip, float light) {
            if (light < 0.01F) {
                return;
            }
            float u0 = shift + flip * x0 / TILE, u1 = shift + flip * x1 / TILE;
            float v0 = z0 / TILE + rise, v1 = z1 / TILE + rise;
            corner(out, pose, x0, y, z0, u0, v0, light);
            corner(out, pose, x1, y, z0, u1, v0, light);
            corner(out, pose, x1, y, z1, u1, v1, light);
            corner(out, pose, x0, y, z1, u0, v1, light);
        }

        private static void corner(VertexConsumer out, Matrix4f pose, float x, float y, float z, float u, float v, float light) {
            FireRender.vertex(out, pose, x / 16.0F, y / 16.0F, z / 16.0F, u, v, light, light, light, light);
        }

        /**
         * Licks of flame on one part, rising the world's way up: from its top once the fire has reached it (the head's
         * crown, the shoulders), and all round the climbing edge while it climbs (or runs back going out). Each lick
         * lives LICK_TICKS, from born to burnt out, and the next rises from a new place.
         */
        private static void licks(VertexConsumer out, Matrix4f pose, Box b, float lit, Vector3f up, float size, float time, int seed) {
            float height = b.bottom - b.top;
            float reach = reach(b, lit);
            Vector3f base = new Vector3f();
            if (b.licks > 0) {
                float light = cover(reach, b.fromTop ? 0.0F : height);
                float crown = b.top - (b.capTop ? OUTER : 0.0F);
                for (int i = 0; i < b.licks; i++) {
                    float life = time / LICK_TICKS + Flames.hash(seed * 31 + i);
                    int n = seed * 131 + i * 17 + Mth.floor(life) * 7;
                    float x = Mth.lerp((i + 0.2F + 0.6F * Flames.hash(n)) / b.licks, b.x0, b.x1);
                    float z = Mth.lerp(0.2F + 0.6F * Flames.hash(n + 1), b.z0, b.z1);
                    lick(out, pose.transformPosition(x / 16.0F, crown / 16.0F, z / 16.0F, base), up, life, n, size, light);
                }
            }
            // the climbing edge, while the part is catching (or going out): one lick every four pixels round it
            float light = Math.min(1.0F, lit * 5.0F) * Math.min(1.0F, (1.0F - lit) * 5.0F);
            float s = reach - EDGE * 0.5F;
            if (light < 0.01F || s < 0.0F || s > height) {
                return;
            }
            float y = b.fromTop ? b.top + s : b.bottom - s;
            float x0 = b.x0 - OUTER, x1 = b.x1 + OUTER, z0 = b.z0 - OUTER, z1 = b.z1 + OUTER;
            int across = Math.max(1, Math.round((b.x1 - b.x0) / 4.0F));
            int deep = Math.max(1, Math.round((b.z1 - b.z0) / 4.0F));
            int k = 0;
            for (int i = 0; i < across; i++) {
                float x = Mth.lerp((i + 0.5F) / across, x0, x1);
                k = edgeLick(out, pose, base, x, y, z0, up, time, seed, k, size, light);
                k = edgeLick(out, pose, base, x, y, z1, up, time, seed, k, size, light);
            }
            for (int i = 0; i < deep; i++) {
                float z = Mth.lerp((i + 0.5F) / deep, z0, z1);
                k = edgeLick(out, pose, base, x0, y, z, up, time, seed, k, size, light);
                k = edgeLick(out, pose, base, x1, y, z, up, time, seed, k, size, light);
            }
        }

        private static int edgeLick(VertexConsumer out, Matrix4f pose, Vector3f base, float x, float y, float z, Vector3f up,
                                    float time, int seed, int k, float size, float light) {
            float life = time / LICK_TICKS + Flames.hash(seed * 53 + k * 11 + 5);
            int n = seed * 211 + k * 23 + Mth.floor(life) * 13;
            lick(out, pose.transformPosition(x / 16.0F, y / 16.0F, z / 16.0F, base), up, life, n, size, light);
            return k + 1;
        }

        /**
         * One lick of flame rooted at {@code base} (the camera's space), at {@code life} (its fraction is how far it has
         * lived): the fireball's flowing flame, small, its round foot sunk into the part, rising and dying down again.
         */
        private static void lick(VertexConsumer out, Vector3f base, Vector3f up, float life, int n, float size, float light) {
            float lived = life - Mth.floor(life);
            float grow = (0.45F + 0.55F * Mth.sin(lived * Mth.PI)) * (0.8F + 0.4F * Flames.hash(n + 2)) * size;
            if (near > 0.0F) {
                grow *= Mth.clamp(base.length() / near, 0.25F, 1.0F);   // smaller near your own eye
            }
            light *= Math.min(1.0F, grow * 3.0F);
            if (light < 0.01F) {
                return;
            }
            float w = LICK_W / 16.0F * grow, h = LICK_H / 16.0F * grow;
            // the flame's round part (0.3 of its half-height below its middle) on the root
            Vector3f middle = new Vector3f(up).mul(0.3F * h * 0.5F).add(base);
            Flames.flowing(out, NONE, middle, up, 0.0F, w, h, Flames.BALL_FLAME, life * 9.0F + Flames.hash(n + 3) * Flames.FLOW_FRAMES,
                    light, light, light, light);
        }
    }
}
