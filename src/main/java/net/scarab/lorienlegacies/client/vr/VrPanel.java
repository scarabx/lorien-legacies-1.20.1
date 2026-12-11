package net.scarab.lorienlegacies.client.vr;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;

/**
 * A flat panel hanging in the air in front of a VR player, to draw a menu on and point at with the hand.
 * It opens the way you look and stays in that direction, so you can look round it; it comes along as you move.
 * Its own space is a screen's: x right, y down, the origin in its middle, in the menu's units.
 */
public final class VrPanel {
    /** How far in front of you it hangs (blocks, times your world scale). */
    private static final float DISTANCE = 1.2F;

    private Vector3f forward = new Vector3f(0.0F, 0.0F, -1.0F);
    private Vector3f right = new Vector3f(1.0F, 0.0F, 0.0F);
    private Vector3f up = new Vector3f(0.0F, 1.0F, 0.0F);

    /** Hangs it where the player looks now, upright however the head is tilted. */
    public void placeInFront() {
        VrPose head = Vr.head();
        if (head == null) {
            return;
        }
        forward = new Vector3f(head.forward());
        // looking straight up or down there is no upright: the head's own up then
        right = forward.cross(0.0F, 1.0F, 0.0F, new Vector3f());
        if (right.lengthSquared() < 0.01F) {
            right = head.right();
        }
        right.normalize();
        up = right.cross(forward, new Vector3f()).normalize();
    }

    @Nullable
    private Vec3 middle() {
        VrPose head = Vr.head();
        return head == null ? null : head.position().add(new Vec3(forward).scale(DISTANCE * Vr.scale()));
    }

    /** The panel's space, {@code unit} blocks to a unit, to the world's axes seen from {@code camera}. Null when not in VR. */
    @Nullable
    public Matrix4f matrix(Vec3 camera, float unit) {
        Vec3 middle = middle();
        if (middle == null) {
            return null;
        }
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
        Vec3 middle = middle();
        if (hand == null || middle == null) {
            return null;
        }
        float towards = hand.forward().dot(forward);
        if (towards < 0.05F) {
            return null;
        }
        Vector3f at = hand.position().subtract(middle).toVector3f();
        at.fma(-at.dot(forward) / towards, hand.forward());
        float u = unit * Vr.scale();
        return new Vector2f(at.dot(right) / u, -at.dot(up) / u);
    }
}
