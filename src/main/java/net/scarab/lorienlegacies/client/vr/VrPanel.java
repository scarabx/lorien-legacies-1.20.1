package net.scarab.lorienlegacies.client.vr;

import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;

/**
 * A flat panel hanging in the air in front of a VR player, to draw a menu on and point at with the hand
 * (REBORN_PLAN.md, pieces 10 and 11). It opens where the player looks and follows the look smoothly; it comes
 * along as they move. Its own space is a screen's: x right, y down, the origin in its middle, in the menu's units.
 *
 * <p>Following: a small look aside leaves it where it is ({@link #STILL}), so the eyes can look over it; past that
 * it follows like a weight on a soft spring, setting off gently and slowing down again without overshooting, and
 * keeps following until the head and the panel have both come to rest. It moves once a frame ({@link #follow}),
 * so every draw of one frame (each eye, the mirror) sees it in the same place.
 */
public final class VrPanel {
    /** How far in front of the eyes it hangs (blocks, times the world scale). */
    private static final float DISTANCE = 1.2F;
    /** Looking less far than this from its middle leaves it where it is (radians). */
    private static final float STILL = (float) Math.toRadians(10.0);
    /** It stops following once this close to the look (radians) and moving slower than {@link #RESTING}. */
    private static final float SETTLED = (float) Math.toRadians(1.0);
    /** Turning slower than this (radians a second) it is at rest. */
    private static final float RESTING = (float) Math.toRadians(3.0);
    /** The spring's briskness (per second): in front again in about a third of a second. */
    private static final float BRISKNESS = 15.0F;

    /** Which way it faces from the eyes: the spring's end, kept near unit length. */
    private final Vector3f facing = new Vector3f(0.0F, 0.0F, -1.0F);
    private final Vector3f speed = new Vector3f();
    /** Where the spring pulls it: the look, while it follows. */
    private final Vector3f goal = new Vector3f(0.0F, 0.0F, -1.0F);
    private final Vector3f lastRight = new Vector3f(1.0F, 0.0F, 0.0F);
    private boolean following;
    private double lastTime = Double.NaN;

    /** Hangs it where the eyes look now, at rest. */
    public void placeInFront() {
        VrPose head = Vr.head();
        if (head != null) {
            facing.set(head.forward());
            goal.set(facing);
            speed.zero();
            following = false;
            lastTime = Double.NaN;
        }
    }

    /**
     * Once a frame, before it is drawn: moves it after the look. {@code time} is in game ticks (the tick count plus
     * the partial tick): every draw of one frame passes the same time, and only the first one moves it.
     */
    public void follow(double time) {
        if (time == lastTime) {
            return;
        }
        float seconds = Double.isNaN(lastTime) ? 0.0F : (float) Mth.clamp((time - lastTime) / 20.0, 0.0, 0.1);
        lastTime = time;
        VrPose head = Vr.head();
        if (head == null) {
            return;
        }
        Vector3f look = head.forward();
        float off = facing().angle(look);
        if (off > STILL) {
            following = true;
        }
        if (following) {
            goal.set(look);
            following = off > SETTLED || speed.length() > RESTING;
        }
        // a critically damped spring towards the goal, worked out exactly for this frame's time
        Vector3f away = new Vector3f(facing).sub(goal);
        Vector3f push = new Vector3f(away).mul(BRISKNESS).add(speed).mul(seconds);
        float fade = (float) Math.exp(-BRISKNESS * seconds);
        speed.sub(new Vector3f(push).mul(BRISKNESS)).mul(fade);
        facing.set(goal).add(away.add(push).mul(fade));
        if (facing.lengthSquared() < 0.04F) {
            facing.set(goal); // turned right round at once
            speed.zero();
        }
    }

    /** Which way it faces from the eyes now (unit length). */
    public Vector3f facing() {
        return new Vector3f(facing).normalize();
    }

    /** Its right and up, upright however the head is tilted; looking straight up or down, the last right. */
    private Vector3f[] axes(Vector3f forward) {
        Vector3f right = forward.cross(0.0F, 1.0F, 0.0F, new Vector3f());
        if (right.lengthSquared() < 0.01F) {
            right.set(lastRight);
        }
        right.normalize();
        lastRight.set(right);
        return new Vector3f[]{right, right.cross(forward, new Vector3f()).normalize()};
    }

    @Nullable
    private Vec3 middle(Vector3f forward) {
        VrPose head = Vr.head();
        return head == null ? null : head.position().add(new Vec3(forward).scale(DISTANCE * Vr.scale()));
    }

    /** The panel's space, {@code unit} blocks to a unit, to the world's axes seen from {@code camera}. Null when not in VR. */
    @Nullable
    public Matrix4f matrix(Vec3 camera, float unit) {
        Vector3f forward = facing();
        Vec3 middle = middle(forward);
        if (middle == null) {
            return null;
        }
        Vector3f[] axes = axes(forward);
        Vector3f right = axes[0];
        Vector3f up = axes[1];
        // depth is all but flattened: what a screen draws "in front" must not come out at your face
        float u = unit * Vr.scale();
        float flat = u * 0.001F;
        return new Matrix4f(
                right.x * u, right.y * u, right.z * u, 0.0F,
                -up.x * u, -up.y * u, -up.z * u, 0.0F,
                -forward.x * flat, -forward.y * flat, -forward.z * flat, 0.0F,
                (float) (middle.x - camera.x), (float) (middle.y - camera.y), (float) (middle.z - camera.z), 1.0F);
    }

    /** Where the main hand points on it, in its units; null when it points past or away from it. */
    @Nullable
    public Vector2f pointedAt(float unit) {
        VrPose hand = Vr.hand(InteractionHand.MAIN_HAND);
        Vector3f forward = facing();
        Vec3 middle = middle(forward);
        if (hand == null || middle == null) {
            return null;
        }
        float towards = hand.forward().dot(forward);
        if (towards < 0.05F) {
            return null;
        }
        Vector3f[] axes = axes(forward);
        Vector3f at = hand.position().subtract(middle).toVector3f();
        at.fma(-at.dot(forward) / towards, hand.forward());
        float u = unit * Vr.scale();
        return new Vector2f(at.dot(axes[0]) / u, -at.dot(axes[1]) / u);
    }
}
