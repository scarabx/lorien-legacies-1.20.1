package net.scarab.lorienlegacies.client.ice;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.scarab.lorienlegacies.LorienLegacies;
import net.scarab.lorienlegacies.client.fire.FireRender;
import net.scarab.lorienlegacies.client.fire.Flames;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Drawing Glacen's ice (Cryokinesis, piece 22) in any space with the camera at the origin (the world pass,
 * camera-relative, or the first-person hand's eye space), with Lumen's own fx render type (FireRender.fx: premultiplied
 * colour, no depth writing). Everything was painted from scratch (tools/gen_frost.py):
 * <ul>
 *   <li>{@link #SHEET}: cells of cold air, frost, shards, blood and marks on the ground, drawn facing the camera or
 *   lying on the ground;</li>
 *   <li>{@link #ICE}: the surface of ice, wrapped round real shapes: faceted icicles ({@link #cone}), jagged spears
 *   ({@link #spear}), an
 *   irregular block ({@link #block}), chunks ({@link #chunk}). Ice is lit as ice is: brighter where the light falls,
 *   and bright and less clear at its edges, where the eye looks along its surface;</li>
 *   <li>{@link #CRACKS} over ice as it breaks, and {@link #BLOOD} in streaks over a spike's bloodied tip.</li>
 * </ul>
 */
public final class Frost {
    public static final ResourceLocation SHEET = texture("frost_fx");
    public static final ResourceLocation ICE = texture("ice");
    public static final ResourceLocation CRACKS = texture("ice_cracks");
    public static final ResourceLocation BLOOD = texture("blood_run");

    // rows of the sheet
    public static final int MIST = 0;
    public static final int WISP = 1;
    public static final int BITS = 2;
    public static final int GROUND = 3;
    public static final int PLAIN = 4;
    // columns of BITS
    public static final int GLINT = 0;
    public static final int CRYSTAL = 1;
    public static final int SHARD = 2;
    public static final int DROP = 5;
    public static final int DRIP = 6;
    public static final int POWDER = 7;
    // columns of GROUND
    public static final int SPLAT = 0;
    public static final int FROST = 4;
    public static final int CRACK = 6;
    // columns of PLAIN
    public static final int SOLID = 0;
    public static final int FACET = 1;
    public static final int RING = 2;

    private static final float SHEET_PX = 512.0F;
    private static final int CELL_PX = 64;

    private static final Vector3f SIDE = new Vector3f();
    private static final Vector3f UP = new Vector3f();
    private static final Vector3f A = new Vector3f();
    private static final Vector3f B = new Vector3f();
    private static final Vector3f N = new Vector3f();

    private Frost() {
    }

    private static ResourceLocation texture(String name) {
        return new ResourceLocation(LorienLegacies.MOD_ID, "textures/effect/" + name + ".png");
    }

    public static float smooth(float edge0, float edge1, float x) {
        float t = Mth.clamp((x - edge0) / (edge1 - edge0), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    /** 0..1 from an integer, the same every time. */
    public static float hash(int n) {
        int h = n * 0x27D4EB2D;
        h ^= h >>> 15;
        h *= 0x85EBCA6B;
        h ^= h >>> 13;
        return (h & 0xFFFFFF) / (float) 0x1000000;
    }

    // ================================================================== cells

    /** A cell of the sheet: centre {@code c}, half-extents along {@code side} and {@code up} (already scaled); premultiplied colour. */
    public static void cell(VertexConsumer out, Matrix4f pose, Vector3f c, Vector3f side, Vector3f up, int col, int row,
                            float r, float g, float b, float a) {
        float inset = 0.5F / SHEET_PX;
        float u0 = col * CELL_PX / SHEET_PX + inset, v0 = row * CELL_PX / SHEET_PX + inset;
        float u1 = (col + 1) * CELL_PX / SHEET_PX - inset, v1 = (row + 1) * CELL_PX / SHEET_PX - inset;
        FireRender.quad(out, pose, c, side, up, u0, v0, u1, v1, r, g, b, a);
    }

    /** A cell facing the camera at {@code p}, {@code size} across, its up turned by {@code roll} radians from {@code upDir}. */
    public static void sprite(VertexConsumer out, Matrix4f pose, Vector3f p, Vector3f upDir, float roll, float size, int col, int row,
                              float r, float g, float b, float a) {
        sprite(out, pose, p, upDir, roll, size, size, col, row, r, g, b, a);
    }

    /** As {@link #sprite}, {@code width} across and {@code height} high. */
    public static void sprite(VertexConsumer out, Matrix4f pose, Vector3f p, Vector3f upDir, float roll, float width, float height, int col,
                              int row, float r, float g, float b, float a) {
        Flames.axes(p, upDir, SIDE, UP);
        if (roll != 0.0F) {
            float c = Mth.cos(roll), s = Mth.sin(roll);
            A.set(SIDE).mul(c).fma(s, UP);
            UP.mul(c).fma(-s, SIDE);
            SIDE.set(A);
        }
        SIDE.mul(width * 0.5F);
        UP.mul(height * 0.5F);
        cell(out, pose, p, SIDE, UP, col, row, r, g, b, a);
    }

    /** A cell lying flat on the ground (the world's up is +y), {@code size} across, turned {@code turn} radians. */
    public static void ground(VertexConsumer out, Matrix4f pose, Vector3f c, float size, float turn, int col, int row,
                              float r, float g, float b, float a) {
        float h = size * 0.5F;
        SIDE.set(Mth.cos(turn) * h, 0.0F, Mth.sin(turn) * h);
        UP.set(-Mth.sin(turn) * h, 0.0F, Mth.cos(turn) * h);
        cell(out, pose, c, SIDE, UP, col, row, r, g, b, a);
    }

    // ================================================================== ice in the round

    /**
     * How ice at a face with normal {@code n} at {@code p} is lit (premultiplied brightness, cover): the light from
     * {@code light}, and, where the eye looks along the surface, brighter and less clear, as the edge of ice is.
     */
    static float shade(Vector3f n, Vector3f p, Vector3f light) {
        return 0.5F + 0.38F * Math.max(0.0F, n.dot(light)) + 0.12F * Math.max(0.0F, -n.dot(light));
    }

    static float fresnel(Vector3f n, Vector3f p) {
        float len = p.length();
        float facing = len < 1.0E-5F ? 1.0F : Math.abs(n.dot(p)) / len;
        float f = 1.0F - facing;
        return f * f;
    }

    /**
     * A faceted spike of ice from {@code base} to {@code tip} ({@code radius} thick at its foot): {@code sides} facets,
     * a little uneven ({@code seed}), thickest at the foot and tapering to a sharp point, as icicles and ice spikes
     * grow. {@code cap}: its foot is closed (an icicle in the air; a spike's foot is in the ground). {@code v0}: where
     * its texture starts along it. Colour: brightness {@code bright}, clarity {@code alpha} (premultiplied by the texture).
     */
    public static void cone(VertexConsumer out, Matrix4f pose, Vector3f base, Vector3f tip, float radius, int sides, int seed, boolean cap,
                            Vector3f light, float bright, float alpha, float v0) {
        Vector3f axis = new Vector3f(tip).sub(base);
        float length = axis.length();
        if (length < 1.0E-4F || radius <= 0.0F) {
            return;
        }
        axis.div(length);
        Vector3f e1 = new Vector3f(Math.abs(axis.y) < 0.9F ? 0.0F : 1.0F, Math.abs(axis.y) < 0.9F ? 1.0F : 0.0F, 0.0F).cross(axis).normalize();
        Vector3f e2 = new Vector3f(axis).cross(e1);
        float[] rings = {0.0F, 0.32F, 0.62F, 0.86F};
        Vector3f[][] at = new Vector3f[rings.length][sides];
        for (int k = 0; k < rings.length; k++) {
            float t = rings[k];
            float profile = (float) Math.pow(1.0F - t, 0.9F);
            for (int i = 0; i < sides; i++) {
                float a = (i + 0.3F * (hash(seed * 31 + i) - 0.5F)) / sides * Mth.TWO_PI;
                float r = radius * profile * (0.82F + 0.36F * hash(seed * 131 + i * 7 + k * 3));
                at[k][i] = new Vector3f(base).fma(t * length, axis).fma(Mth.cos(a) * r, e1).fma(Mth.sin(a) * r, e2);
            }
        }
        Vector3f point = new Vector3f(tip);
        float vScale = 1.4F;
        for (int i = 0; i < sides; i++) {
            int j = (i + 1) % sides;
            float u0 = i / (float) sides, u1 = (i + 1) / (float) sides;
            for (int k = 0; k < rings.length; k++) {
                Vector3f a0 = at[k][i], a1 = at[k][j];
                Vector3f b0 = k + 1 < rings.length ? at[k + 1][i] : point;
                Vector3f b1 = k + 1 < rings.length ? at[k + 1][j] : point;
                float va = v0 + rings[k] * length * vScale;
                float vb = v0 + (k + 1 < rings.length ? rings[k + 1] : 1.0F) * length * vScale;
                face(out, pose, a0, a1, b1, b0, u0, u1, va, vb, light, bright, alpha);
            }
        }
        if (cap) {
            Vector3f centre = new Vector3f(base).fma(-radius * 0.25F, axis);
            for (int i = 0; i < sides; i++) {
                int j = (i + 1) % sides;
                face(out, pose, at[0][j], at[0][i], centre, centre, 0.0F, 0.2F, v0, v0 + 0.2F, light, bright, alpha);
            }
        }
    }

    /**
     * One face of ice, corners {@code a b c d} (going round), its texture's u from {@code u0} to {@code u1} along a-b,
     * v from {@code va} (a-b) to {@code vb} (d-c).
     */
    static void face(VertexConsumer out, Matrix4f pose, Vector3f a, Vector3f b, Vector3f c, Vector3f d, float u0, float u1, float va, float vb,
                     Vector3f light, float bright, float alpha) {
        A.set(b).sub(a);
        B.set(d).sub(a);
        if (A.lengthSquared() < 1.0E-10F) {
            A.set(c).sub(d);
        }
        N.set(A).cross(B);
        if (N.lengthSquared() < 1.0E-12F) {
            N.set(c).sub(a).cross(B);
            if (N.lengthSquared() < 1.0E-12F) {
                return;
            }
        }
        N.normalize();
        Vector3f mid = new Vector3f(a).add(b).add(c).add(d).mul(0.25F);
        float f = fresnel(N, mid);
        float k = (shade(N, mid, light) + 0.55F * f) * bright;
        float cover = alpha * (0.7F + 0.5F * f);
        FireRender.vertex(out, pose, a.x, a.y, a.z, u0, va, k, k, k, cover);
        FireRender.vertex(out, pose, b.x, b.y, b.z, u1, va, k, k, k, cover);
        FireRender.vertex(out, pose, c.x, c.y, c.z, u1, vb, k, k, k, cover);
        FireRender.vertex(out, pose, d.x, d.y, d.z, u0, vb, k, k, k, cover);
    }

    /**
     * A box of ice round {@code min..max}, its faces a 3 x 3 grid of facets pushed out unevenly ({@code seed}), so it reads
     * as ice that froze round something, not a cube. {@code grow} (0 to 1 for each corner, from its place): how far the ice
     * has grown out from {@code from} to there; {@code texture}: whether this is the ice itself or its cracks.
     */
    public static void block(VertexConsumer out, Matrix4f pose, Vector3f min, Vector3f max, int seed, Vector3f from, Grow grow, Vector3f light,
                             float bright, float alpha) {
        block(out, pose, min, max, seed, from, grow, light, bright, alpha, p -> p);
    }

    /** Takes a point to the space drawn in (the camera at its origin), from the box's own. */
    public interface Space {
        Vector3f map(Vector3f p);
    }

    /** As {@link #block}, the box (and {@code from}, and what {@code grow} is asked) in a space of its own, taken by {@code space}. */
    public static void block(VertexConsumer out, Matrix4f pose, Vector3f min, Vector3f max, int seed, Vector3f from, Grow grow, Vector3f light,
                             float bright, float alpha, Space space) {
        int n = 3;
        Vector3f size = new Vector3f(max).sub(min);
        for (int faceIndex = 0; faceIndex < 6; faceIndex++) {
            int axis = faceIndex / 2;
            boolean high = (faceIndex & 1) == 1;
            int ua = (axis + 1) % 3, va = (axis + 2) % 3;
            Vector3f[][] grid = new Vector3f[n + 1][n + 1];
            for (int i = 0; i <= n; i++) {
                for (int j = 0; j <= n; j++) {
                    Vector3f p = new Vector3f(min);
                    set(p, axis, high ? max.get(axis) : min.get(axis));
                    set(p, ua, min.get(ua) + size.get(ua) * i / n);
                    set(p, va, min.get(va) + size.get(va) * j / n);
                    // corners and edges pushed out less than the middles: a rounded, lumpy block
                    float edge = (i == 0 || i == n ? 0.4F : 1.0F) * (j == 0 || j == n ? 0.4F : 1.0F);
                    int key = Float.floatToIntBits(p.x * 7.1F + p.y * 3.3F + p.z * 5.7F) ^ seed;
                    float push = (0.03F + 0.08F * hash(key)) * edge;
                    for (int c = 0; c < 3; c++) {
                        float centre = (min.get(c) + max.get(c)) * 0.5F;
                        float half = Math.max(0.05F, size.get(c) * 0.5F);
                        set(p, c, p.get(c) + (p.get(c) - centre) / half * push);
                    }
                    float g = grow.at(p);
                    grid[i][j] = space.map(new Vector3f(from).lerp(p, g));
                }
            }
            for (int i = 0; i < n; i++) {
                for (int j = 0; j < n; j++) {
                    Vector3f a = grid[i][j], b = grid[i + 1][j], c = grid[i + 1][j + 1], d = grid[i][j + 1];
                    float u0 = (float) i / n * size.get(ua), u1 = (float) (i + 1) / n * size.get(ua);
                    float v0 = (float) j / n * size.get(va), v1 = (float) (j + 1) / n * size.get(va);
                    if (high) {
                        face(out, pose, a, b, c, d, u0, u1, v0, v1, light, bright, alpha);
                    } else {
                        face(out, pose, d, c, b, a, u0, u1, v1, v0, light, bright, alpha);
                    }
                }
            }
        }
    }

    /** What a coat on a spike is at {@code k} along it (0 its foot, 1 its tip): {v of its texture, how much covers}. */
    public interface Along {
        float[] at(float k);
    }

    /**
     * Blood on a spike that went through a body at {@code pierceAt} along it (the user: a bloodied tip, the spike not
     * all red): streaks of it over the part that came out, thinning towards the point; none below the wound.
     */
    public static Along bloodied(float pierceAt) {
        return k -> {
            if (k < pierceAt) {
                return new float[]{0.5F, 0.0F};
            }
            float out = (k - pierceAt) / Math.max(0.05F, 1.0F - pierceAt);
            return new float[]{0.2F + 0.6F * out, 0.8F - 0.35F * out};
        };
    }

    /** Where a spear's rings are along it (0 its foot); its point is at 1. */
    private static final float[] SPEAR_RINGS = {0.0F, 0.15F, 0.29F, 0.42F, 0.55F, 0.67F, 0.78F, 0.87F, 0.94F};

    /**
     * A jagged spear's corners: rings of {@code sides} round its line from {@code base} to {@code tip}, then its point.
     * Each ring is broken unevenly (corners in and out, turned from the ring below), thick and thin by turns where the
     * ice grew in fits, and pushed a little off the line (not at the foot), so it is kinked; {@code inflate} makes it
     * that much fatter about the same middles (a coat over it).
     */
    private static Vector3f[][] spearShape(Vector3f base, Vector3f tip, float radius, int sides, int seed, float inflate) {
        Vector3f axis = new Vector3f(tip).sub(base);
        float length = axis.length();
        axis.div(length);
        Vector3f e1 = new Vector3f(Math.abs(axis.y) < 0.9F ? 0.0F : 1.0F, Math.abs(axis.y) < 0.9F ? 1.0F : 0.0F, 0.0F).cross(axis).normalize();
        Vector3f e2 = new Vector3f(axis).cross(e1);
        int n = SPEAR_RINGS.length;
        Vector3f[][] at = new Vector3f[n + 1][sides];
        for (int k = 0; k < n; k++) {
            float t = SPEAR_RINGS[k];
            float profile = (float) Math.pow(1.0F - t, 0.8F);
            float girth = 0.78F + 0.44F * hash(seed * 17 + k * 5);
            float kink = k == 0 ? 0.0F : radius * 0.4F * profile;
            Vector3f middle = new Vector3f(base).fma(t * length, axis)
                    .fma((hash(seed * 53 + k * 11) - 0.5F) * 2.0F * kink, e1).fma((hash(seed * 59 + k * 13) - 0.5F) * 2.0F * kink, e2);
            float turn = hash(seed * 7 + k) * 0.5F;
            for (int i = 0; i < sides; i++) {
                float a = (i + turn + 0.4F * (hash(seed * 31 + i * 3 + k * 17) - 0.5F)) / sides * Mth.TWO_PI;
                float r = radius * profile * girth * (0.66F + 0.68F * hash(seed * 131 + i * 7 + k * 3)) * inflate;
                at[k][i] = new Vector3f(middle).fma(Mth.cos(a) * r, e1).fma(Mth.sin(a) * r, e2);
            }
        }
        for (int i = 0; i < sides; i++) {
            at[n][i] = new Vector3f(tip);
        }
        return at;
    }

    /**
     * A jagged spear of ice from {@code base} to {@code tip}, sharp at its point (the impale's spikes): see
     * {@link #spearShape}. Lit as {@link #cone} is.
     */
    public static void spear(VertexConsumer out, Matrix4f pose, Vector3f base, Vector3f tip, float radius, int sides, int seed,
                             Vector3f light, float bright, float alpha) {
        if (base.distanceSquared(tip) < 1.0E-8F || radius <= 0.0F) {
            return;
        }
        Vector3f[][] at = spearShape(base, tip, radius, sides, seed, 1.0F);
        float length = base.distance(tip);
        int n = SPEAR_RINGS.length;
        for (int i = 0; i < sides; i++) {
            int j = (i + 1) % sides;
            float u0 = i / (float) sides, u1 = (i + 1) / (float) sides;
            for (int k = 0; k < n; k++) {
                float va = SPEAR_RINGS[k] * length * 1.4F;
                float vb = (k + 1 < n ? SPEAR_RINGS[k + 1] : 1.0F) * length * 1.4F;
                face(out, pose, at[k][i], at[k][j], at[k + 1][j], at[k + 1][i], u0, u1, va, vb, light, bright, alpha);
            }
        }
    }

    /**
     * A coat over a {@link #spear} (blood on the ice), the same jagged shape a little fatter; {@code along} says what it
     * is at each ring. Dulled as a wet surface is, not lit as ice; darkened by {@code bright} (the world's light there).
     */
    public static void spearCoat(VertexConsumer out, Matrix4f pose, Vector3f base, Vector3f tip, float radius, int sides, int seed,
                                 Along along, Vector3f light, float bright, float alpha) {
        if (base.distanceSquared(tip) < 1.0E-8F || radius <= 0.0F) {
            return;
        }
        Vector3f[][] at = spearShape(base, tip, radius, sides, seed, 1.05F);
        int n = SPEAR_RINGS.length;
        float[][] coat = new float[n + 1][];
        for (int k = 0; k <= n; k++) {
            coat[k] = along.at(k < n ? SPEAR_RINGS[k] : 1.0F);
        }
        for (int i = 0; i < sides; i++) {
            int j = (i + 1) % sides;
            float u0 = i / (float) sides, u1 = (i + 1) / (float) sides;
            for (int k = 0; k < n; k++) {
                float c0 = coat[k][1] * alpha, c1 = coat[k + 1][1] * alpha;
                if (c0 <= 0.0F && c1 <= 0.0F) {
                    continue;
                }
                Vector3f a0 = at[k][i], a1 = at[k][j], b0 = at[k + 1][i], b1 = at[k + 1][j];
                A.set(a1).sub(a0);
                B.set(b0).sub(a0);
                N.set(A).cross(B);
                if (N.lengthSquared() < 1.0E-12F) {
                    N.set(b1).sub(a0).cross(A);
                    if (N.lengthSquared() < 1.0E-12F) {
                        continue;
                    }
                }
                N.normalize();
                float lit = (0.55F + 0.45F * Math.max(0.0F, N.dot(light))) * bright;
                float s0 = lit * c0, s1 = lit * c1;
                FireRender.vertex(out, pose, a0.x, a0.y, a0.z, u0, coat[k][0], s0, s0, s0, c0);
                FireRender.vertex(out, pose, a1.x, a1.y, a1.z, u1, coat[k][0], s0, s0, s0, c0);
                FireRender.vertex(out, pose, b1.x, b1.y, b1.z, u1, coat[k + 1][0], s1, s1, s1, c1);
                FireRender.vertex(out, pose, b0.x, b0.y, b0.z, u0, coat[k + 1][0], s1, s1, s1, c1);
            }
        }
    }

    /** How far the ice has grown out to each point (0 to 1). */
    public interface Grow {
        float at(Vector3f p);
    }

    private static void set(Vector3f v, int axis, float value) {
        if (axis == 0) {
            v.x = value;
        } else if (axis == 1) {
            v.y = value;
        } else {
            v.z = value;
        }
    }

    /**
     * A chunk at {@code c}, half-sizes {@code half}, turned by {@code turn}: a piece of ice ({@code col} FACET) or of a
     * frozen body (SOLID, in its colour {@code r g b}). Lit from {@code light}.
     */
    public static void chunk(VertexConsumer out, Matrix4f pose, Vector3f c, Vector3f half, Quaternionf turn, Vector3f light, int col,
                             float r, float g, float b, float a) {
        Vector3f[] corners = new Vector3f[8];
        for (int i = 0; i < 8; i++) {
            corners[i] = new Vector3f((i & 1) == 0 ? -half.x : half.x, (i & 2) == 0 ? -half.y : half.y, (i & 4) == 0 ? -half.z : half.z)
                    .rotate(turn).add(c);
        }
        int[][] faces = {{0, 2, 3, 1}, {4, 5, 7, 6}, {0, 1, 5, 4}, {2, 6, 7, 3}, {0, 4, 6, 2}, {1, 3, 7, 5}};
        float inset = 0.5F / SHEET_PX;
        float u0 = col * CELL_PX / SHEET_PX + inset, v0 = PLAIN * CELL_PX / SHEET_PX + inset;
        float u1 = (col + 1) * CELL_PX / SHEET_PX - inset, v1 = (PLAIN + 1) * CELL_PX / SHEET_PX - inset;
        boolean ice = col == FACET;
        for (int[] f : faces) {
            Vector3f p0 = corners[f[0]], p1 = corners[f[1]], p2 = corners[f[2]], p3 = corners[f[3]];
            A.set(p1).sub(p0);
            B.set(p3).sub(p0);
            N.set(A).cross(B).normalize();
            float k = shade(N, p0, light);
            float cover = a;
            if (ice) {
                Vector3f mid = new Vector3f(p0).add(p2).mul(0.5F);
                float f2 = fresnel(N, mid);
                k += 0.5F * f2;
                cover *= 0.7F + 0.5F * f2;
            } else {
                k *= 0.85F;                                    // a frozen body is dull
            }
            float kr = r * k * (ice ? 1.0F : a), kg = g * k * (ice ? 1.0F : a), kb = b * k * (ice ? 1.0F : a);
            FireRender.vertex(out, pose, p0.x, p0.y, p0.z, u0, v1, kr, kg, kb, cover);
            FireRender.vertex(out, pose, p1.x, p1.y, p1.z, u1, v1, kr, kg, kb, cover);
            FireRender.vertex(out, pose, p2.x, p2.y, p2.z, u1, v0, kr, kg, kb, cover);
            FireRender.vertex(out, pose, p3.x, p3.y, p3.z, u0, v0, kr, kg, kb, cover);
        }
    }
}
