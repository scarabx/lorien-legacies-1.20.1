package net.scarab.lorienlegacies.client.fire;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Drawing Lumen's fire from the cells of fire_fx.png, in any space where the camera sits at the origin
 * (the world pass, camera-relative; or the first-person hand's eye space). Every quad faces the camera;
 * flames stand along an "up" the caller gives (the world's up), the way real flames rise.
 */
public final class Flames {
    // rows of the sheet (tools/gen_fire.py)
    public static final int TONGUE = 0;
    public static final int BILLOW = 1;
    public static final int CORE = 2;
    public static final int SMOKE = 3;
    public static final int ASH = 4;
    public static final int STEAM = 5;
    public static final int BITS = 6;
    public static final int WISP = 7;
    // columns of the BITS row
    public static final int EMBER = 0;
    public static final int GLOW = 1;
    public static final int FLAKE = 2;
    public static final int FLAKES = 5;
    public static final int DROP = 7;

    /** Tongues around the fireball, and how long one lick of each lasts (ticks). */
    private static final int BALL_TONGUES = 11;
    private static final float BALL_LICK = 9.0F;

    private static final Vector3f SIDE = new Vector3f();
    private static final Vector3f UP = new Vector3f();
    private static final Vector3f TMP = new Vector3f();
    private static final Vector3f TMP2 = new Vector3f();
    private static final Vector3f BASE = new Vector3f();
    private static final Vector3f DIR = new Vector3f();

    private Flames() {
    }

    /**
     * The two axes of a quad at {@code p} facing the camera (at the origin), its up as close to {@code upDir}
     * as facing the camera allows: {@code side} and {@code up} come back as unit vectors.
     */
    static void axes(Vector3f p, Vector3f upDir, Vector3f side, Vector3f up) {
        Vector3f toCam = TMP.set(p).negate();
        if (toCam.lengthSquared() < 1.0E-8F) {
            toCam.set(0.0F, 0.0F, 1.0F);
        }
        toCam.normalize();
        up.set(upDir).fma(-upDir.dot(toCam), toCam);
        if (up.lengthSquared() < 1.0E-6F) {
            up.set(0.0F, 0.0F, 1.0F).cross(toCam);
            if (up.lengthSquared() < 1.0E-6F) {
                up.set(0.0F, 1.0F, 0.0F);
            }
        }
        up.normalize();
        side.set(up).cross(toCam).normalize();
    }

    /** A cell facing the camera at {@code p}, {@code size} across, turned by {@code roll} radians from {@code upDir}. */
    public static void sprite(VertexConsumer out, Matrix4f pose, Vector3f p, Vector3f upDir, float roll, float size,
                              int col, int row, float r, float g, float b, float a) {
        axes(p, upDir, SIDE, UP);
        roll(roll, size * 0.5F, size * 0.5F);
        FireRender.cell(out, pose, p, SIDE, UP, col, row, r, g, b, a);
    }

    /**
     * A cell of a staged row at {@code stage} (0 to 8): crossfaded between the two stages it falls between,
     * so a flame or a puff ages smoothly. {@code loop} wraps stage 8 back to 0 (the fireball's boil).
     */
    public static void staged(VertexConsumer out, Matrix4f pose, Vector3f p, Vector3f upDir, float roll, float width,
                              float height, int row, float stage, boolean loop, float r, float g, float b, float a) {
        axes(p, upDir, SIDE, UP);
        roll(roll, width * 0.5F, height * 0.5F);
        if (loop) {
            stage = ((stage % 8.0F) + 8.0F) % 8.0F;
        } else {
            stage = Mth.clamp(stage, 0.0F, 7.999F);
        }
        int i = (int) stage;
        float f = stage - i;
        int next = loop ? (i + 1) % 8 : Math.min(i + 1, 7);
        if (f < 0.98F) {
            float k = 1.0F - f;
            FireRender.cell(out, pose, p, SIDE, UP, i, row, r * k, g * k, b * k, a * k);
        }
        if (f > 0.02F && next != i) {
            FireRender.cell(out, pose, p, SIDE, UP, next, row, r * f, g * f, b * f, a * f);
        }
    }

    /**
     * A tongue of flame rooted at {@code base}, licking along {@code dir} (unit), at {@code stage} of its lick.
     * The painted tongue's root sits low in its cell, so the cell is lifted to put the root on the base.
     */
    public static void tongue(VertexConsumer out, Matrix4f pose, Vector3f base, Vector3f dir, float width, float height,
                              float stage, float r, float g, float b, float a) {
        Vector3f centre = TMP2.set(dir).mul(height * 0.38F).add(base);
        staged(out, pose, centre, dir, 0.0F, width, height, TONGUE, stage, false, r, g, b, a);
    }

    /**
     * Lumen's fireball: a living round flame. A boiling white-hot core, a glow around it, and tongues all
     * round its upper side licking upwards, each at its own pace, so the ball never looks the same twice.
     * {@code time} is in ticks; {@code alpha} fades the whole ball (0 to 1).
     */
    public static void ball(VertexConsumer out, Matrix4f pose, Vector3f c, float radius, float time, Vector3f worldUp, float alpha) {
        if (alpha <= 0.0F || radius <= 0.0F) {
            return;
        }
        // the glow it casts: pure light
        sprite(out, pose, c, worldUp, 0.0F, radius * 5.0F, GLOW, BITS, 0.55F * alpha, 0.26F * alpha, 0.07F * alpha, 0.0F);

        axes(c, worldUp, SIDE, UP);
        Vector3f side = new Vector3f(SIDE);
        Vector3f up = new Vector3f(UP);
        // tongues round the upper side, the ones at the back first
        for (int i = 0; i < BALL_TONGUES; i++) {
            float spread = (i / (float) (BALL_TONGUES - 1) - 0.5F) * 2.0F;          // -1 (left) .. 1 (right)
            float angle = spread * 2.1F + 0.25F * wobble(time * 0.07F, i * 7.1F);
            float cos = Mth.cos(angle);
            float sin = Mth.sin(angle);
            BASE.set(up).mul(cos * radius * 0.62F).fma(sin * radius * 0.62F, side).add(c);
            DIR.set(up).mul(1.0F + 0.25F * cos).fma(sin * 0.45F, side).normalize();
            float speed = 8.0F / (BALL_LICK + 3.0F * hash(i));
            float stage = (time * speed + hash(i + 31) * 8.0F) % 8.0F;
            float tall = radius * (1.35F + 0.55F * cos + 0.35F * wobble(time * 0.21F, i * 3.3F));
            tongue(out, pose, BASE, DIR, radius * 1.05F, tall, stage, alpha, alpha, alpha, alpha);
        }
        // the boiling body
        float spin = time * 0.045F;
        staged(out, pose, c, worldUp, spin, radius * 2.35F, radius * 2.35F, CORE, time * 0.55F, true, alpha, alpha, alpha, alpha);
        // a white-hot heart turning inside it
        staged(out, pose, c, worldUp, -spin * 1.7F, radius * 1.45F, radius * 1.45F, BILLOW, 0.6F + 0.5F * (0.5F + 0.5F * Mth.sin(time * 0.37F)),
                false, 0.9F * alpha, 0.9F * alpha, 0.9F * alpha, 0.35F * alpha);
    }

    /** Turns SIDE and UP (unit) by {@code roll} and scales them to the half-extents. */
    private static void roll(float roll, float halfWidth, float halfHeight) {
        if (roll != 0.0F) {
            float cos = Mth.cos(roll);
            float sin = Mth.sin(roll);
            float sx = SIDE.x * cos + UP.x * sin;
            float sy = SIDE.y * cos + UP.y * sin;
            float sz = SIDE.z * cos + UP.z * sin;
            UP.set(UP.x * cos - SIDE.x * sin, UP.y * cos - SIDE.y * sin, UP.z * cos - SIDE.z * sin);
            SIDE.set(sx, sy, sz);
        }
        SIDE.mul(halfWidth);
        UP.mul(halfHeight);
    }

    /** 0 to 1, the same for the same n. */
    public static float hash(int n) {
        int h = n * 0x27d4eb2d;
        h ^= h >>> 15;
        h *= 0x85ebca6b;
        h ^= h >>> 13;
        return (h & 0xFFFFFF) / (float) 0x1000000;
    }

    /** Smooth noise in -1..1 along x, a different curve for each seed. */
    public static float wobble(float x, float seed) {
        int i = Mth.floor(x);
        float f = x - i;
        f = f * f * (3.0F - 2.0F * f);
        int s = (int) (seed * 1013.0F);
        return Mth.lerp(f, hash(i * 31 + s), hash((i + 1) * 31 + s)) * 2.0F - 1.0F;
    }
}
