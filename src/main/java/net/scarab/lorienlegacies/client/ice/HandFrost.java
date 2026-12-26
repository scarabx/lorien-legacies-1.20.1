package net.scarab.lorienlegacies.client.ice;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.ability.HandCast;
import net.scarab.lorienlegacies.ability.IcicleCast;
import net.scarab.lorienlegacies.client.body.OwnBody;
import net.scarab.lorienlegacies.client.fire.FireRender;
import net.scarab.lorienlegacies.client.fire.HandFire;
import net.scarab.lorienlegacies.client.hand.HandEffect;
import net.scarab.lorienlegacies.client.hand.VrHand;
import net.scarab.lorienlegacies.client.vr.Vr;
import net.scarab.lorienlegacies.content.GlacenIcicle;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Glacen's frost on the hand: Cryokinesis (piece 22), for every player the client draws.
 * <ul>
 *   <li>The frost hand: a cloud of icy air grows from the wrist up over the whole hand (as the burning hand's fire
 *   does) and stays while Cryokinesis is chosen, churning, wrapping the hand from below the wrist to past the
 *   fingertips, the cold air sliding off it and sinking (no glints or stars in it: the user, 26 Dec 2026). Put away,
 *   it draws back down to the wrist. Touching a mob, it surges out at it (the cold reaching to it is
 *   IceFx's).</li>
 *   <li>Icicles: a click forms one in the cloud, a sliver growing to its full length, hovering above the hand and
 *   pointing where you look; held, more form beside it and they spread out into a fan, up to three (IcicleCast).
 *   The throw is the fireball's (HandFire.throwPose); the icicles leave at the end of the drive.</li>
 * </ul>
 * In first person this replaces the main hand's draw while it lasts; in VR (piece 10) only the frost and icicles are
 * added to the real hand; in third person the arm is raised and swung for the throw (HumanoidModelMixin) and the same
 * is drawn on the model's hand (a layer). Positions on the arm are in the arm model's own pixels, as HandFire's.
 */
public final class HandFrost implements HandEffect {
    /** Ticks the frost takes to cover the hand, and to draw back off it. */
    public static final int GROW_TICKS = HandCast.HANDS_HOLD_TICKS;
    private static final float WRIST = 5.5F;
    private static final float FINGERTIPS = 10.0F;
    /** Puffs of cold air over the hand; each lives a cycle and is born again elsewhere in it, two at a time, half a cycle apart. */
    private static final int PUFFS = 20;
    /** The steady heart of the cloud: puffs that stay, turning slowly, so the hand is always covered. */
    private static final int CORE = 6;
    private static final float PUFF_CYCLE = 26.0F;
    private static final int WISPS = 4;
    private static final float WISP_CYCLE = 30.0F;
    /** The icicles over the hand: how long, how thick (blocks, at the flat screen's size), how far above it and past the fingertips. */
    private static final float ICICLE_LENGTH = 0.34F;
    private static final float ICICLE_RADIUS = 0.045F;
    private static final float ICICLE_LIFT = 0.1F;
    private static final float ICICLE_PAST = 0.03F;
    /** How far apart icicles sit, side by side (blocks), and how far each turns out (degrees): the fan the throw spreads into. */
    private static final float ICICLE_GAP = 0.085F;
    private static final float[][] FAN = {{0.0F}, {-6.0F, 6.0F}, {-13.0F, 0.0F, 13.0F}};
    /** In VR the hand is drawn at its real size; the cloud and icicles are this much bigger than the hand's own shrinking makes them. */
    private static final float VR_FROST = 1.6F;
    private static final float VR_ICICLES = 0.7F;

    private static final Map<Player, Hand> HANDS = new WeakHashMap<>();
    /** Where the local player last saw their icicles during a throw (world), and when: the real ones leave from there. */
    private static final List<Vec3> OWN_ICICLES = new ArrayList<>();
    private static long ownIciclesTime;

    HandFrost() {
    }

    private static final class Hand {
        /** Ticks the frost has grown over the hand (0 to GROW_TICKS), and a tick before. */
        int grown, grownBefore;
        /** A touch: the cloud surges out (1, falling away). */
        float surge;
        /** This throw's real icicles have appeared: the hand's are gone. */
        boolean out;
    }

    // ================================================================== tick

    /** Every client tick, for every player in the world: their cast moves on and the frost on their hand lives. */
    public static void tick(Player player) {
        LegacyData data = Legacies.data(player);
        IcicleCast cast = data.icicles;
        cast.tick();
        Hand hand = HANDS.get(player);
        if (!cast.active() && !data.frostHand && (hand == null || hand.grown <= 0 && hand.grownBefore <= 0)) {
            if (hand != null) {
                HANDS.remove(player);
            }
            return;
        }
        if (hand == null) {
            hand = new Hand();
            HANDS.put(player, hand);
        }
        hand.grownBefore = hand.grown;
        hand.grown = data.frostHand || cast.active() ? Math.min(hand.grown + 1, GROW_TICKS) : Math.max(hand.grown - 1, 0);
        hand.surge = Math.max(0.0F, hand.surge - 0.17F);
        if (cast.phase() != HandCast.Phase.THROW) {
            hand.out = false;
        }
    }

    /** This player's frost hand touched a mob (IceFx): its cloud surges out. */
    public static void touched(Player player) {
        Hand hand = HANDS.get(player);
        if (hand != null) {
            hand.surge = 1.0F;
        }
    }

    private static float grown(@Nullable Hand hand, float partial) {
        return hand == null ? 0.0F : Mth.lerp(partial, hand.grownBefore, hand.grown) / GROW_TICKS;
    }

    // ================================================================== first person

    @Override
    public boolean isOn(AbstractClientPlayer player, InteractionHand hand) {
        return hand == InteractionHand.MAIN_HAND && shows(player);
    }

    private static boolean shows(Player player) {
        LegacyData data = Legacies.data(player);
        if (data.frostHand || data.icicles.active()) {
            return true;
        }
        Hand hand = HANDS.get(player);
        return hand != null && (hand.grown > 0 || hand.grownBefore > 0);
    }

    @Override
    public void drawFlat(AbstractClientPlayer player, InteractionHand castingHand, float partial, PoseStack poseStack, MultiBufferSource buffers,
                         int light) {
        IcicleCast cast = Legacies.data(player).icicles;
        Minecraft mc = Minecraft.getInstance();
        float side = player.getMainArm() == HumanoidArm.RIGHT ? 1.0F : -1.0F;
        Matrix4f armPose = HandFire.drawArm(player, cast, partial, poseStack, buffers, light, 0.0F);
        Vector3f up = HandFire.worldUpInView(mc.gameRenderer.getMainCamera());
        Place place = new Place(armPose, new Matrix4f(), up, new Vector3f(0.0F, 0.0F, -1.0F), 1.0F, 1.0F, 1.0F, 0.12F, true);
        List<Vector3f> icicles = draw(player, cast, HANDS.get(player), partial, place, buffers, side);
        sawOwnIcicles(cast, icicles, at -> HandFire.toWorld(mc, at));
    }

    /** The real hand keeps still: the frost and icicles are on it, the icicles pointing where it points. */
    @Override
    public void drawInVr(AbstractClientPlayer player, InteractionHand castingHand, float partial, VrHand where, MultiBufferSource buffers) {
        IcicleCast cast = Legacies.data(player).icicles;
        boolean slim = "slim".equals(player.getModelName());
        Matrix4f arm = new Matrix4f(where.arm()).translate(-centreX(slim, 1.0F) / 16.0F, 0.0F, 0.0F);
        Vector3f aim = arm.transformDirection(new Vector3f(0.0F, 1.0F, 0.0F)).normalize();
        Place place = new Place(arm, where.view(), new Vector3f(0.0F, 1.0F, 0.0F), aim, where.size(), VR_FROST * where.size(),
                VR_ICICLES * Vr.scale(), 0.12F * VR_FROST * where.size(), false);
        List<Vector3f> icicles = draw(player, cast, HANDS.get(player), partial, place, buffers, 1.0F);
        sawOwnIcicles(cast, icicles, where::inWorld);
    }

    private interface ToWorld {
        Vec3 at(Vector3f drawn);
    }

    private static void sawOwnIcicles(IcicleCast cast, List<Vector3f> drawn, ToWorld toWorld) {
        Minecraft mc = Minecraft.getInstance();
        if (!drawn.isEmpty() && cast.phase() == HandCast.Phase.THROW && mc.level != null) {
            OWN_ICICLES.clear();
            for (Vector3f at : drawn) {
                OWN_ICICLES.add(toWorld.at(at));
            }
            ownIciclesTime = mc.level.getGameTime();
        }
    }

    /**
     * An icicle appeared on this client: its thrower's hand lets go of the ones it was drawing, and the local player's
     * own leave from where they saw them (each from the nearest).
     */
    public static void icicleSpawned(GlacenIcicle icicle) {
        if (!(icicle.getOwner() instanceof Player owner)) {
            return;
        }
        Hand hand = HANDS.get(owner);
        if (hand != null) {
            hand.out = true;
        }
        Minecraft mc = Minecraft.getInstance();
        if (owner == mc.player && !OWN_ICICLES.isEmpty() && mc.level != null && mc.level.getGameTime() - ownIciclesTime <= 4) {
            Vec3 nearest = null;
            for (Vec3 seen : OWN_ICICLES) {
                if (nearest == null || seen.distanceToSqr(icicle.position()) < nearest.distanceToSqr(icicle.position())) {
                    nearest = seen;
                }
            }
            OWN_ICICLES.remove(nearest);
            Vec3 offset = nearest.subtract(icicle.position());
            if (offset.lengthSqr() < 9.0) {
                icicle.handOffset = offset;
            }
        }
    }

    // ================================================================== third person

    /** Draws the frost and the icicles on a player model's hand (third person, and other players). */
    public static final class Layer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> implements OwnBody.Shown {
        public Layer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffers, int light, AbstractClientPlayer player, float position,
                           float speed, float partial, float age, float headYaw, float pitch) {
            if (!shows(player) || player.isInvisible()) {
                return;
            }
            if (player == Minecraft.getInstance().player && Vr.ownEyes()) {
                return; // your own body in VR: the frost is on your real hand (drawInVr)
            }
            if (OwnBody.drawing() && !OwnBody.armsShown()) {
                return; // your own body in first person, looking ahead: the frost is on the first-person hand (HandEffect)
            }
            HumanoidArm arm = player.getMainArm();
            poseStack.pushPose();
            getParentModel().translateToHand(arm, poseStack);
            Matrix4f armPose = new Matrix4f(poseStack.last().pose());
            poseStack.popPose();
            Vector3f worldUp = HandFire.worldUpInView(Minecraft.getInstance().gameRenderer.getMainCamera());
            // the icicles point where the body faces, levelled: the arm raised for the cast points there too
            float yaw = Mth.lerp(partial, player.yBodyRotO, player.yBodyRot) * Mth.DEG_TO_RAD;
            Vector3f facing = new Vector3f(-Mth.sin(yaw), 0.0F, Mth.cos(yaw));
            Vector3f aim = viewDirection(facing, Minecraft.getInstance().gameRenderer.getMainCamera());
            float size = HandFire.modelSize;
            boolean own = OwnBody.armsShown();
            Place place = new Place(armPose, new Matrix4f(), worldUp, aim, own ? 0.55F * size : size, own ? 0.45F * size : size, size,
                    own ? 0.0F : 0.3F * size, false);
            draw(player, Legacies.data(player).icicles, HANDS.get(player), partial, place, buffers, arm == HumanoidArm.RIGHT ? 1.0F : -1.0F);
        }
    }

    /** A direction in the world, as seen in the view (the camera looks along -z). */
    private static Vector3f viewDirection(Vector3f world, net.minecraft.client.Camera camera) {
        Vector3f left = camera.getLeftVector(), up = camera.getUpVector(), look = camera.getLookVector();
        return new Vector3f(-world.dot(left), world.dot(up), -world.dot(look)).normalize();
    }

    // ================================================================== the frost

    /**
     * Where it is drawn, in a space with the camera at the origin ({@code view} takes it to what is drawn), as HandFire's.
     *
     * @param aim      where the icicles point, there
     * @param hand     how big the hand is there (1 on a flat screen and on player models)
     * @param frost    how big the cloud over it is there
     * @param icicles  how big the icicles are there
     * @param front    how far towards the eye the cloud is brought, so it lies in front of the hand's faces
     * @param overHand drawn over the hand, not tested against its depth: the first-person hand, drawn in its own pass
     */
    private record Place(Matrix4f arm, Matrix4f view, Vector3f up, Vector3f aim, float hand, float frost, float icicles, float front,
                         boolean overHand) {
    }

    private static float[] box(boolean slim, float side) {
        float width = slim ? 3.0F : 4.0F;
        return side > 0.0F ? new float[]{1.0F - width, 1.0F} : new float[]{-1.0F, width - 1.0F};
    }

    private static float centreX(boolean slim, float side) {
        float[] box = box(slim, side);
        return (box[0] + box[1]) / 2.0F;
    }

    /** The frost and the icicles on an arm. Returns where the icicles are drawn (none while there are none). */
    private static List<Vector3f> draw(Player player, IcicleCast cast, @Nullable Hand hand, float partial, Place place, MultiBufferSource buffers,
                                       float side) {
        List<Vector3f> drawn = new ArrayList<>();
        boolean slim = player instanceof AbstractClientPlayer client && "slim".equals(client.getModelName());
        float cx = centreX(slim, side);
        float halfWidth = (slim ? 3.0F : 4.0F) / 2.0F;
        float time = player.tickCount + partial + player.getId() * 37;
        float grown = Frost.smooth(0.0F, 1.0F, grown(hand, partial));
        float surge = hand == null ? 0.0F : Math.max(0.0F, hand.surge - partial * 0.17F);
        float light = IceFx.lightAt(player);
        Matrix4f arm = place.arm();
        Matrix4f view = place.view();
        Vector3f up = place.up();

        VertexConsumer out = buffers.getBuffer(place.overHand() ? FireRender.fxOver(Frost.SHEET) : FireRender.fx(Frost.SHEET));
        Vector3f p = new Vector3f();
        Vector3f middle = arm.transformPosition(cx / 16.0F, (WRIST + FINGERTIPS) / 32.0F, 0.0F, new Vector3f());
        if (grown > 0.0F) {
            // how far up the hand it has grown: from the wrist to past the fingertips
            float top = WRIST - 0.8F + (FINGERTIPS + 2.2F - WRIST) * grown;
            for (int i = 0; i < CORE; i++) {
                float along = Mth.lerp((i + 0.5F) / CORE, WRIST - 0.5F, FINGERTIPS + 1.2F);
                float shown = Frost.smooth(0.0F, 1.5F, top - along);
                if (shown <= 0.0F) {
                    continue;
                }
                float around = i * 2.4F + time * 0.02F;
                arm.transformPosition((cx + Mth.cos(around) * halfWidth * 0.7F) / 16.0F, along / 16.0F, Mth.sin(around) * 1.6F / 16.0F, p);
                toward(p, place.front());
                float breathe = 1.0F + 0.08F * Mth.sin(time * 0.11F + i * 1.7F);
                float size = place.frost() * (0.34F + 0.04F * (i % 3)) * breathe * (0.55F + 0.45F * shown) * (1.0F + 0.5F * surge);
                float a = 0.55F * shown;
                float k = a * light;
                Frost.sprite(out, view, p, up, i * 1.3F + time * (i % 2 == 0 ? 0.012F : -0.01F), size, (i * 3) % 8, Frost.MIST,
                        0.6F * k, 0.8F * k, k, a);
            }
            for (int i = 0; i < PUFFS; i++) {
                for (int layer = 0; layer < 2; layer++) {
                    float phase = time / PUFF_CYCLE + Frost.hash(i * 7 + 1) + layer * 0.5F;
                    int life = Mth.floor(phase);
                    float f = phase - life;
                    int seed = i * 131 + life * 17 + layer * 5;
                    float along = Mth.lerp(Frost.hash(seed), WRIST - 1.0F, FINGERTIPS + 1.8F);
                    float shown = Frost.smooth(0.0F, 1.2F, top - along);
                    if (shown <= 0.0F) {
                        continue;
                    }
                    float around = Frost.hash(seed + 3) * Mth.TWO_PI;
                    float x = cx + Mth.cos(around) * (halfWidth + 1.0F);
                    float z = Mth.sin(around) * 3.2F;
                    arm.transformPosition(x / 16.0F, along / 16.0F, z / 16.0F, p);
                    toward(p, place.front());
                    // each puff sinks a little and spreads as it lives; a touch sends them out where the hand points
                    p.fma(-0.025F * f * place.frost(), up).fma(surge * (0.06F + 0.1F * f) * place.frost(), place.aim());
                    float size = place.frost() * (0.23F + 0.1F * Frost.hash(seed + 5)) * (0.75F + 0.5F * f) * (1.0F + 0.8F * surge) * (0.6F + 0.4F * shown);
                    float a = Mth.sin(f * Mth.PI) * shown * 0.85F;
                    float k = a * light;
                    // bluish where it is thick, whiter at its fringes
                    float white = Frost.hash(seed + 13) * 0.25F;
                    Frost.sprite(out, view, p, up, Frost.hash(seed + 9) * Mth.TWO_PI + f * 0.6F, size, (int) (Frost.hash(seed + 11) * 8), Frost.MIST,
                            (0.66F + white) * k, (0.85F + white * 0.5F) * k, k, a);
                }
            }
            // cold air sliding off the hand and sinking: soft puffs (no streaks, the user)
            Vector3f down = new Vector3f(up).negate();
            for (int i = 0; i < WISPS; i++) {
                float phase = time / WISP_CYCLE + Frost.hash(i * 19 + 4);
                int life = Mth.floor(phase);
                float f = phase - life;
                int seed = i * 71 + life * 29;
                float along = Mth.lerp(Frost.hash(seed), WRIST, FINGERTIPS);
                float shown = Frost.smooth(0.0F, 1.0F, top - along) * grown;
                if (shown <= 0.0F) {
                    continue;
                }
                arm.transformPosition((cx + (Frost.hash(seed + 1) - 0.5F) * halfWidth * 2.0F) / 16.0F, along / 16.0F, (Frost.hash(seed + 2) - 0.5F) * 3.0F / 16.0F, p);
                toward(p, place.front());
                float size = place.frost() * (0.12F + 0.06F * Frost.hash(seed + 3)) * (0.8F + 0.5F * f);
                p.fma((0.04F + 0.18F * f) * place.frost(), down);
                float a = Mth.sin(f * Mth.PI) * shown * 0.5F;
                float k = a * light;
                Frost.sprite(out, view, p, up, Frost.hash(seed + 5) * Mth.TWO_PI, size, (int) (Frost.hash(seed + 4) * 8), Frost.MIST, 0.7F * k, 0.87F * k, k, a);
            }
            if (surge > 0.0F) {
                Vector3f tips = arm.transformPosition(cx / 16.0F, (FINGERTIPS + 1.0F) / 16.0F, 0.0F, new Vector3f());
                toward(tips, place.front());
                tips.fma(0.12F * (1.0F - surge) * place.frost(), place.aim());
                float a = surge * 0.7F;
                Frost.sprite(out, view, tips, up, time * 0.1F, place.frost() * 0.45F * (1.6F - surge), 3, Frost.MIST, a * light, a * light, a * light, a);
            }
        }

        // the icicles over the hand
        int count = cast.count();
        HandCast.Phase phase = cast.phase();
        float t = cast.time(partial);
        boolean gone = phase == HandCast.Phase.THROW && ((hand != null && hand.out) || t >= HandCast.RELEASE_TICK + 1);
        if (count == 0 || gone) {
            return drawn;
        }
        Vector3f aim = new Vector3f(place.aim());
        Vector3f across = new Vector3f(aim).cross(up);
        if (across.lengthSquared() < 1.0E-4F) {
            across.set(1.0F, 0.0F, 0.0F);
        }
        across.normalize();
        Vector3f lift = new Vector3f(across).cross(aim).normalize();
        Vector3f hover = arm.transformPosition(cx / 16.0F, (FINGERTIPS - 1.0F) / 16.0F, 0.0F, new Vector3f())
                .fma(ICICLE_LIFT * place.icicles(), lift).fma(ICICLE_PAST * place.icicles(), aim);
        // the fan the icicles spread into: from the places for one fewer to the places for all of them, as the newest forms
        float newest = cast.formed(count - 1, partial);
        float bob = 0.006F * place.icicles() * Mth.sin(time * 0.25F);
        List<float[]> poses = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            float[] now = slot(count, i);
            float[] before = count > 1 && i < count - 1 ? slot(count - 1, i) : now;
            float k = count > 1 ? Frost.smooth(0.0F, 1.0F, newest) : 1.0F;
            poses.add(new float[]{Mth.lerp(k, before[0], now[0]), Mth.lerp(k, before[1], now[1])});
        }
        VertexConsumer ice = buffers.getBuffer(place.overHand() ? FireRender.fxOver(Frost.ICE) : FireRender.fx(Frost.ICE));
        Vector3f shine = new Vector3f(up).mul(1.0F).add(new Vector3f(across).mul(0.3F)).normalize();
        for (int i = 0; i < count; i++) {
            float form = cast.formed(i, partial);
            if (form <= 0.0F) {
                continue;
            }
            float[] pose = poses.get(i);
            Vector3f centre = new Vector3f(hover).fma(pose[0] * ICICLE_GAP * place.icicles(), across)
                    .fma(bob * Mth.sin(time * 0.21F + i * 2.1F), lift);
            // turned out into the fan about the hand's up, and drooping a little at the ends of it
            Vector3f dir = turn(aim, lift, pose[1] * Mth.DEG_TO_RAD);
            float length = ICICLE_LENGTH * place.icicles() * (0.15F + 0.85F * Frost.smooth(0.0F, 1.0F, form));
            float radius = ICICLE_RADIUS * place.icicles() * (0.35F + 0.65F * Frost.smooth(0.0F, 0.7F, form));
            // it forms out of the cloud from its back: the point first, the body growing behind it
            Vector3f tip = new Vector3f(centre).fma(ICICLE_LENGTH * place.icicles() * 0.55F, dir);
            Vector3f back = new Vector3f(tip).fma(-length, dir);
            Frost.cone(ice, view, back, tip, radius, 7, player.getId() * 11 + i, true, shine, 0.85F + 0.4F * light, 0.55F + 0.4F * form, 0.0F);
            drawn.add(new Vector3f(centre));
        }
        return drawn;
    }

    /** Icicle {@code i} of {@code count}: {sideways, in gaps; turned out, degrees}. */
    private static float[] slot(int count, int i) {
        float[] fan = FAN[Mth.clamp(count, 1, FAN.length) - 1];
        float offset = i - (count - 1) / 2.0F;
        return new float[]{offset, fan[Math.min(i, fan.length - 1)]};
    }

    /** {@code v} turned by {@code angle} radians about {@code axis} (a unit vector). */
    private static Vector3f turn(Vector3f v, Vector3f axis, float angle) {
        float c = Mth.cos(angle), s = Mth.sin(angle);
        Vector3f cross = new Vector3f(axis).cross(v);
        float dot = axis.dot(v);
        return new Vector3f(v).mul(c).add(cross.mul(s)).add(new Vector3f(axis).mul(dot * (1.0F - c))).normalize();
    }

    /** Brought {@code front} blocks towards the eye, along the line of sight, so it stays where it is on screen. */
    private static void toward(Vector3f p, float front) {
        float length = p.length();
        if (front > 0.0F && length > 0.05F) {
            p.mul(1.0F - front / length);
        }
    }
}
