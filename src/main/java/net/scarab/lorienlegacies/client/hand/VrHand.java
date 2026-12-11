package net.scarab.lorienlegacies.client.hand;

import com.mojang.math.Axis;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.client.vr.VrPose;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * A VR player's hand, to draw on. Positions are in the world's axes with the eye being drawn at the origin
 * (so things can face the camera as they do in the world); {@code view} takes them to what is drawn.
 *
 * @param camera the eye, in the world
 * @param view   the matrix every vertex goes through
 * @param arm    the arm model's blocks (its pixels / 16: the shoulder at y -2/16, the fingertips at y 10/16, centred
 *               on x 0) to those positions: the same space the flat screen's and other players' arms are drawn from
 * @param size   how big the hand is drawn next to a flat-screen or third-person arm
 */
public record VrHand(Vec3 camera, Matrix4f view, Matrix4f arm, float size) {
    /** Vivecraft draws the hands at this size, their fingertips at the controller's point. */
    private static final float ARM_SIZE = 0.4F;
    private static final float FINGERTIPS = 10.0F / 16.0F;

    static VrHand of(VrPose hand, float worldScale, Vec3 camera, Matrix4f view) {
        float size = ARM_SIZE * worldScale;
        Matrix4f arm = hand.matrix(camera).scale(size).translate(0.0F, 0.0F, FINGERTIPS).rotate(Axis.XP.rotationDegrees(-90.0F));
        return new VrHand(camera, view, arm, size);
    }

    /** A place among these positions, in the world. */
    public Vec3 inWorld(Vector3f at) {
        return camera.add(at.x, at.y, at.z);
    }
}
