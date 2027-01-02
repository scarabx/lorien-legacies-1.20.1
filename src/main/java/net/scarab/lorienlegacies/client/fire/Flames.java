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

    // the flowing flames (piece 7): the first frame of each loop on the sheet, and the frames in a loop
    public static final int BALL_FLAME = 0;
    public static final int MANTLE = 16;
    /** A burning block's blaze (piece 28): one wide joined fire breaking into sharp points. */
    public static final int BLAZE = 32;
    public static final int FLOW_FRAMES = 16;

    /** Frames of the fireball's flow per tick (a loop in about 0.9 s). */
    private static final float BALL_FLOW = 0.9F;
    /**
     * The fireball's cell (tools/gen_fire.py flame_ball): its round part is centred 0.3 of a half-cell below
     * the cell's middle, with a radius of half a half-cell; drawn so that round part's radius is 0.9 of the
     * ball's radius.
     */
    private static final float BALL_ROUND_DROP = 0.3F;
    private static final float BALL_HALF = 0.9F / 0.5F;

    private static final Vector3f SIDE = new Vector3f();
    private static final Vector3f UP = new Vector3f();
    private static final Vector3f TMP = new Vector3f();
    private static final Vector3f TMP2 = new Vector3f();
    private static final Vector3f CENTRE = new Vector3f();
    private static final Vector3f WORLD_UP = new Vector3f(0.0F, 1.0F, 0.0F);

    private Flames() {
    }

    /**
     * The two axes of a quad at {@code p} facing the camera (at the origin), its up as close to {@code upDir}
     * as facing the camera allows: {@code side} and {@code up} come back as unit vectors.
     */
    public static void axes(Vector3f p, Vector3f upDir, Vector3f side, Vector3f up) {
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

    /** A cell facing the camera at {@code p}, stretched to {@code width} by {@code height} along {@code upDir} (rain). */
    public static void stretched(VertexConsumer out, Matrix4f pose, Vector3f p, Vector3f upDir, float width, float height,
                                 int col, int row, float r, float g, float b, float a) {
        axes(p, upDir, SIDE, UP);
        roll(0.0F, width * 0.5F, height * 0.5F);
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
     * A flowing-flame cell (the fireball's or the hand's, from {@code first}) at {@code frame} of its looping
     * flow, crossfaded between the two frames it falls between.
     */
    public static void flowing(VertexConsumer out, Matrix4f pose, Vector3f p, Vector3f upDir, float roll, float width,
                               float height, int first, float frame, float r, float g, float b, float a) {
        axes(p, upDir, SIDE, UP);
        roll(roll, width * 0.5F, height * 0.5F);
        frame = ((frame % FLOW_FRAMES) + FLOW_FRAMES) % FLOW_FRAMES;
        int i = (int) frame;
        float f = frame - i;
        int next = (i + 1) % FLOW_FRAMES;
        if (f < 0.98F) {
            float k = 1.0F - f;
            FireRender.flow(out, pose, p, SIDE, UP, first + i, r * k, g * k, b * k, a * k);
        }
        if (f > 0.02F) {
            FireRender.flow(out, pose, p, SIDE, UP, first + next, r * f, g * f, b * f, a * f);
        }
    }

    /**
     * A burning block's blaze (piece 28) standing on {@code base} and facing the camera, {@code width} by
     * {@code height}, at {@code frame} of its loop; {@code mirror} flips it, so blazes side by side differ. The
     * painted root fades in over the cell's lowest tenth, so the cell is dropped that much to put it on the base.
     */
    public static void blaze(VertexConsumer out, Matrix4f pose, Vector3f base, float width, float height, float frame,
                             boolean mirror, float r, float g, float b, float a) {
        axes(base, WORLD_UP, SIDE, UP);
        CENTRE.set(UP).mul(height * 0.4F).add(base);
        blazeQuad(out, pose, CENTRE, width, height, frame, mirror, r, g, b, a);
    }

    /**
     * A blaze lying on a block's side face (piece 28): {@code base} is the middle of its root on the face,
     * {@code along} the face's horizontal (unit); it rises straight up the face, whatever the camera's angle.
     */
    public static void blazeOnFace(VertexConsumer out, Matrix4f pose, Vector3f base, Vector3f along, float width,
                                   float height, float frame, boolean mirror, float r, float g, float b, float a) {
        SIDE.set(along);
        UP.set(WORLD_UP);
        CENTRE.set(UP).mul(height * 0.4F).add(base);
        blazeQuad(out, pose, CENTRE, width, height, frame, mirror, r, g, b, a);
    }

    private static void blazeQuad(VertexConsumer out, Matrix4f pose, Vector3f centre, float width, float height, float frame,
                                  boolean mirror, float r, float g, float b, float a) {
        SIDE.mul(mirror ? -width * 0.5F : width * 0.5F);
        UP.mul(height * 0.5F);
        frame = ((frame % FLOW_FRAMES) + FLOW_FRAMES) % FLOW_FRAMES;
        int i = (int) frame;
        float f = frame - i;
        if (f < 0.98F) {
            float k = 1.0F - f;
            FireRender.flow(out, pose, centre, SIDE, UP, BLAZE + i, r * k, g * k, b * k, a * k);
        }
        if (f > 0.02F) {
            FireRender.flow(out, pose, centre, SIDE, UP, BLAZE + (i + 1) % FLOW_FRAMES, r * f, g * f, b * f, a * f);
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
     * Lumen's fireball (piece 7): one flame, round below and at its sides, rising into a single soft tip that
     * sways, the fire inside it flowing upward, with a hotter heart flowing at its own pace inside it, and the
     * glow it casts. {@code flameUp} is the way its flame rises (the world's up, or leaning back in flight);
     * {@code time} is in ticks; {@code alpha} fades the whole ball (0 to 1).
     */
    public static void ball(VertexConsumer out, Matrix4f pose, Vector3f c, float radius, float time, Vector3f flameUp, float alpha) {
        if (alpha <= 0.0F || radius <= 0.0F) {
            return;
        }
        // the glow it casts: pure light
        sprite(out, pose, c, flameUp, 0.0F, radius * 5.0F, GLOW, BITS, 0.55F * alpha, 0.26F * alpha, 0.07F * alpha, 0.0F);
        float sway = 0.1F * wobble(time * 0.06F, 3.7F);
        flame(out, pose, c, flameUp, sway, radius, time * BALL_FLOW, alpha, alpha, alpha, alpha);
        flame(out, pose, c, flameUp, -0.5F * sway, radius * 0.62F, time * BALL_FLOW * 1.3F + 7.0F,
                0.8F * alpha, 0.75F * alpha, 0.6F * alpha, 0.12F * alpha);
    }

    /** The fireball's flame cell, drawn with its round part centred on {@code c}, {@code radius} across. */
    private static void flame(VertexConsumer out, Matrix4f pose, Vector3f c, Vector3f flameUp, float roll, float radius,
                              float frame, float r, float g, float b, float a) {
        float half = radius * BALL_HALF;
        axes(c, flameUp, SIDE, UP);
        CENTRE.set(UP).mul(BALL_ROUND_DROP * half).add(c);
        flowing(out, pose, CENTRE, flameUp, roll, half * 2.0F, half * 2.0F, BALL_FLAME, frame, r, g, b, a);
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
