package net.scarab.lorienlegacies.client.vr;

import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.function.UnaryOperator;

/** Where a tracked thing (the head, a hand) is in the world and which way it faces; both directions are unit vectors. */
public record VrPose(Vec3 position, Vector3f forward, Vector3f up) {
    /** From a position and how the thing is turned ({@code turn} takes its own axes to the world's). */
    static VrPose of(Vec3 position, UnaryOperator<Vector3f> turn) {
        return new VrPose(position, turn.apply(new Vector3f(0.0F, 0.0F, -1.0F)).normalize(), turn.apply(new Vector3f(0.0F, 1.0F, 0.0F)).normalize());
    }

    public Vector3f right() {
        return forward.cross(up, new Vector3f());
    }

    /** This thing's own space (x right, y up, z back towards you) to the world's axes, seen from {@code camera}. */
    public Matrix4f matrix(Vec3 camera) {
        Vector3f right = right();
        return new Matrix4f(
                right.x, right.y, right.z, 0.0F,
                up.x, up.y, up.z, 0.0F,
                -forward.x, -forward.y, -forward.z, 0.0F,
                (float) (position.x - camera.x), (float) (position.y - camera.y), (float) (position.z - camera.z), 1.0F);
    }
}
