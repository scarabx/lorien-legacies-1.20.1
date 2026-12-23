package net.scarab.lorienlegacies.client.fire;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.scarab.lorienlegacies.ability.Incineration;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;

/**
 * Drawing a mob Lumen's fireball burned (LivingEntityRendererMixin). It keeps the pose it had when it burned
 * and never tips over or flashes red. Its body is drawn by the ash shader in its own skin: it chars black in
 * spreading patches with a glowing edge, then is cracked ash with the last heat in the cracks; an iron golem
 * instead reddens from the top and runs down as molten iron, its shape slumping and spreading into the
 * puddle. What it wears or holds (its layers) chars with it, or slumps with the iron.
 * <p>
 * The drawn body is also sampled: points on its surface are where the flames wrap it and where its ash
 * cloud bursts from (FireFx).
 */
public final class BodyRender {
    private static final int MAX_POINTS = 320;
    private static final RandomSource RANDOM = RandomSource.create();

    @Nullable
    private static FireFx.Body current;
    private static float partial;
    private static final Matrix4f INVERSE = new Matrix4f();
    private static final Vector3f FEET = new Vector3f();
    private static final Vector3f UP = new Vector3f();
    private static final List<Vector3f> POINTS = new ArrayList<>();

    private BodyRender() {
    }

    /** Start of a living entity's render. True when it is burned and already gone (draw nothing). */
    public static boolean begin(LivingEntity entity, PoseStack poseStack, float partialTick) {
        current = null;
        if (Incineration.kind(entity) == Incineration.NONE) {
            return false;
        }
        FireFx.Body body = FireFx.body(entity);
        if (body == null) {
            return false;
        }
        if (body.gone) {
            return true;
        }
        current = body;
        partial = partialTick;
        Matrix4f entry = poseStack.last().pose();
        entry.invert(INVERSE);
        Vector4f v = new Vector4f(0.0F, 0.0F, 0.0F, 1.0F).mul(entry);
        FEET.set(v.x, v.y, v.z);
        v.set(0.0F, 1.0F, 0.0F, 0.0F).mul(entry);
        UP.set(v.x, v.y, v.z).normalize();
        POINTS.clear();
        return false;
    }

    /** End of its render: the surface it drew goes to the effects. */
    public static void end() {
        if (current != null) {
            current.surface(POINTS);
        }
        current = null;
    }

    /** The burned body being drawn right now, if the entity being drawn is one. */
    @Nullable
    public static FireFx.Body current(LivingEntity entity) {
        return current != null && current.entity == entity ? current : null;
    }

    /** No hurt or death tint on a burned body. */
    public static boolean noOverlay(LivingEntity entity) {
        return Incineration.kind(entity) != Incineration.NONE;
    }

    /** Draws the model as a burned body, in place of the game's own draw of it. */
    public static void drawModel(EntityModel<?> model, PoseStack poseStack, MultiBufferSource buffers, ResourceLocation skin, int light) {
        FireFx.Body body = current;
        if (body == null) {
            return;
        }
        float time = body.time(partial);
        BodyConsumer out = new BodyConsumer(buffers.getBuffer(FireRender.body(skin)), body, time, true, true);
        if (body.kind == Incineration.ASH) {
            // a body a burning hand touched chars from there (BodyConsumer sets each vertex's own)
            model.renderToBuffer(poseStack, out, light, OverlayTexture.NO_OVERLAY, burn(time), heat(time), 0.0F, 1.0F);
        } else {
            model.renderToBuffer(poseStack, out, light, OverlayTexture.NO_OVERLAY, 0.0F, 0.0F, 1.0F, 1.0F);
        }
    }

    /** Ash: 0 to 1, how far it has charred {@code time} ticks after the flames reached it (the shader's red). */
    private static float burn(float time) {
        return Mth.clamp(time / Incineration.CHAR_TICKS, 0.0F, 1.0F);
    }

    /** Ash: how much heat is left in its cracks (the shader's green). */
    private static float heat(float time) {
        float cooling = Mth.clamp((time - Incineration.CHAR_TICKS) / (Incineration.BURST_TICK - Incineration.CHAR_TICKS), 0.0F, 1.0F);
        return 0.25F + 0.75F * (1.0F - cooling) * (1.0F - cooling);
    }

    /** Layers: how dark the char has made them {@code time} ticks after the flames reached them. */
    private static float darken(float time) {
        return 1.0F - 0.9F * burn(time);
    }

    /** What its layers (armour, held items, a golem's cracks) draw through: charred, or slumping with the iron. */
    public static MultiBufferSource layers(MultiBufferSource buffers) {
        FireFx.Body body = current;
        if (body == null) {
            return buffers;
        }
        float time = body.time(partial);
        return type -> new BodyConsumer(buffers.getBuffer(type), body, time, false, false);
    }

    /**
     * Passes vertices on, changed for a burned body. For the model itself it records points on the surface,
     * and for a melting golem it sets each vertex's heat for the shader; for layers it darkens them (ash)
     * or reddens them (iron). A melting golem's vertices all slump the same way, so layers stay on the body.
     * On ash a burning hand touched, each vertex chars from when the flames reached it (FireFx.Body.delay).
     */
    private static final class BodyConsumer implements VertexConsumer {
        private final VertexConsumer out;
        private final FireFx.Body body;
        private final boolean molten;
        private final boolean model;
        private final boolean record;
        private final float time;
        private final float darken;
        /** Ash a burning hand touched: each vertex has its own time. */
        private final boolean spreads;
        /** The darkening of the vertex being built (builder calls: vertex, then color). */
        private float vertexDarken;
        private final float front;
        private final float height;
        private final float flow;
        private int corner;
        private float cx, cy, cz;

        BodyConsumer(VertexConsumer out, FireFx.Body body, float time, boolean model, boolean record) {
            this.out = out;
            this.body = body;
            this.time = time;
            this.model = model;
            this.record = record;
            this.molten = body.kind == Incineration.MOLTEN;
            this.darken = darken(time);
            this.vertexDarken = darken;
            this.spreads = body.kind == Incineration.ASH && body.touched != null;
            this.height = body.entity.getBbHeight();
            this.front = height * (1.0F - FireFx.meltProgress(time));
            this.flow = (time * 0.015F) % 1.0F;
        }

        @Override
        public void vertex(float x, float y, float z, float r, float g, float b, float a, float u, float v, int overlay,
                           int light, float nx, float ny, float nz) {
            if (molten) {
                float dx = x - FEET.x, dy = y - FEET.y, dz = z - FEET.z;
                float h = dx * UP.x + dy * UP.y + dz * UP.z;
                float above = h - front;
                float heat;
                if (above > 0.0F) {
                    // molten: it slumps onto what still stands, sagging lower the further out it hangs (it runs
                    // down the sides), and spreads a little; once the front reaches the feet it lies flat
                    float ran = Mth.clamp(above / (height * 0.5F), 0.0F, 1.0F);
                    float melted = FireFx.meltProgress(time);
                    float hx = dx - UP.x * h, hy = dy - UP.y * h, hz = dz - UP.z * h;
                    float out = Mth.sqrt(hx * hx + hy * hy + hz * hz);
                    float squash = 0.22F * (1.0F - melted) + 0.04F;
                    float newH = front + above * squash - 0.4F * out * ran
                            + 0.03F * Mth.sin(time * 0.4F + x * 9.0F + z * 7.0F) * ran;
                    newH = Math.max(newH, 0.02F);
                    float spread = 1.0F + 0.2F * ran + 0.25F * melted * melted;
                    x = FEET.x + hx * spread + UP.x * newH;
                    y = FEET.y + hy * spread + UP.y * newH;
                    z = FEET.z + hz * spread + UP.z * newH;
                    heat = 1.0F;
                } else {
                    // still standing: red hot just below where it runs
                    heat = Mth.clamp((h - (front - 0.8F)) / 0.8F, 0.0F, 1.0F);
                    heat = heat * heat * Mth.clamp(time / Incineration.MELT_START, 0.25F, 1.0F);
                }
                if (model) {
                    r = heat;
                    g = 0.0F;
                    b = 1.0F;
                    a = flow;
                } else {
                    float k = 1.0F - 0.55F * heat;
                    r *= k;
                    g *= k * 0.8F;
                    b *= k * 0.7F;
                }
            } else if (spreads) {
                float since = sinceReached(x, y, z);
                if (model) {
                    r = burn(since);
                    g = heat(since);
                } else {
                    float d = darken(since);
                    r *= d;
                    g *= d;
                    b *= d;
                }
            } else if (!model) {
                r *= darken;
                g *= darken;
                b *= darken;
            }
            if (record) {
                cx += x;
                cy += y;
                cz += z;
                if (++corner == 4) {
                    sample(cx / 4.0F, cy / 4.0F, cz / 4.0F);
                    corner = 0;
                    cx = cy = cz = 0.0F;
                }
            }
            out.vertex(x, y, z, r, g, b, a, u, v, overlay, light, nx, ny, nz);
        }

        /** Ticks since the flames reached the drawn point (x, y, z). */
        private float sinceReached(float x, float y, float z) {
            Vector4f p = new Vector4f(x, y, z, 1.0F).mul(INVERSE);
            return time - body.delay(p.x, p.y, p.z);
        }

        private void sample(float x, float y, float z) {
            Vector4f p = new Vector4f(x, y, z, 1.0F).mul(INVERSE);
            Vector3f point = new Vector3f(p.x, p.y, p.z);
            if (POINTS.size() < MAX_POINTS) {
                POINTS.add(point);
            } else {
                POINTS.set(RANDOM.nextInt(MAX_POINTS), point);
            }
        }

        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            if (spreads && !model) {
                vertexDarken = darken(sinceReached((float) x, (float) y, (float) z));
            }
            out.vertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer color(int r, int g, int b, int a) {
            if (!model && !molten) {
                out.color((int) (r * vertexDarken), (int) (g * vertexDarken), (int) (b * vertexDarken), a);
            } else {
                out.color(r, g, b, a);
            }
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            out.uv(u, v);
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            out.overlayCoords(u, v);
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            out.uv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            out.normal(x, y, z);
            return this;
        }

        @Override
        public void endVertex() {
            out.endVertex();
        }

        @Override
        public void defaultColor(int r, int g, int b, int a) {
            out.defaultColor(r, g, b, a);
        }

        @Override
        public void unsetDefaultColor() {
            out.unsetDefaultColor();
        }
    }
}
