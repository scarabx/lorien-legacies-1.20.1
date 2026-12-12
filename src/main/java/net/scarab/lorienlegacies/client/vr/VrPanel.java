package net.scarab.lorienlegacies.client.vr;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;

/**
 * A menu in front of a VR player (REBORN_PLAN.md, pieces 10 and 11): it curves round the eyes like the inside of a
 * bowl, follows where they look and is pointed at with a hand. Its own space is a screen's: x right, y down, the
 * origin in its middle, in the menu's units; {@link Curve} bends that space onto the bowl.
 *
 * <p>It follows the look in the game tick ({@link #follow}) and is smoothed between ticks, so every draw of one
 * frame (each eye, the mirror) sees it in the same place.
 */
public final class VrPanel {
    /** How far from the eyes it hangs (blocks, times the world scale): the bowl's radius. */
    private static final float DISTANCE = 1.2F;
    /** Looking less far than this from its middle leaves it where it is, so the eyes can look over it (radians). */
    private static final float STILL = (float) Math.toRadians(10.0);
    /** Once it follows, it comes along until it is this close to where the eyes look (radians). */
    private static final float SETTLED = (float) Math.toRadians(1.0);
    /** Each tick it turns this share of the way to the look: in front again in about a quarter of a second. */
    private static final float CATCH_UP = 0.45F;
    /** The bowl is drawn in pieces at most this big (blocks), so big pictures bend with it. */
    private static final float PIECE = 0.08F;

    private final Vector3f forward = new Vector3f(0.0F, 0.0F, -1.0F);
    /** Where it faced a tick ago: drawn between the two. */
    private final Vector3f before = new Vector3f(0.0F, 0.0F, -1.0F);
    private final Vector3f lastRight = new Vector3f(1.0F, 0.0F, 0.0F);
    private boolean following;

    /** Hangs it where the eyes look now. */
    public void placeInFront() {
        VrPose head = Vr.head();
        if (head != null) {
            forward.set(head.forward());
            before.set(forward);
            following = false;
        }
    }

    /** Once a game tick while it shows: turns it after the look, past the still zone. */
    public void follow() {
        before.set(forward);
        VrPose head = Vr.head();
        if (head == null) {
            return;
        }
        Vector3f look = head.forward();
        if (forward.angle(look) > STILL) {
            following = true;
        }
        if (following) {
            forward.lerp(look, CATCH_UP);
            if (forward.lengthSquared() < 1.0E-4F) {
                forward.set(look); // turned right round in one tick
            }
            forward.normalize();
            following = forward.angle(look) > SETTLED;
        }
    }

    /**
     * The panel as drawn now: {@code unit} blocks to a menu unit, seen from {@code camera} through {@code view} (the
     * world's pose matrix for this draw). Null when not in VR.
     */
    @Nullable
    public Curve curve(Vec3 camera, Matrix4f view, float unit, float partialTick) {
        VrPose head = Vr.head();
        if (head == null) {
            return null;
        }
        Vector3f facing = new Vector3f(before).lerp(forward, partialTick).normalize();
        // upright however the head is tilted; looking straight up or down there is no upright: the last one then
        Vector3f right = facing.cross(0.0F, 1.0F, 0.0F, new Vector3f());
        if (right.lengthSquared() < 0.01F) {
            right.set(lastRight);
        }
        right.normalize();
        lastRight.set(right);
        Vector3f up = right.cross(facing, new Vector3f()).normalize();
        float scale = Vr.scale();
        return new Curve(head.position(), camera, new Matrix4f(view), facing, right, up, DISTANCE * scale, unit * scale);
    }

    /**
     * The panel bent onto the bowl round the eyes, for one draw. A point {@code r} units from the middle lies
     * {@code r} units along the bowl from its middle, in the same direction: the circles stay round.
     */
    public static final class Curve {
        private final Vec3 eyes;
        private final Vector3f fromCamera;
        private final Matrix4f view;
        private final Vector3f forward;
        private final Vector3f right;
        private final Vector3f up;
        private final float radius;
        private final float unit;

        Curve(Vec3 eyes, Vec3 camera, Matrix4f view, Vector3f forward, Vector3f right, Vector3f up, float radius, float unit) {
            this.eyes = eyes;
            this.fromCamera = eyes.subtract(camera).toVector3f();
            this.view = view;
            this.forward = forward;
            this.right = right;
            this.up = up;
            this.radius = radius;
            this.unit = unit;
        }

        /** The way from the eyes to a point of the panel (unit length). */
        private Vector3f direction(float x, float y) {
            float across = (float) Math.hypot(x, y) * unit;
            if (across < 1.0E-6F) {
                return new Vector3f(forward);
            }
            float angle = across / radius;
            float sin = Mth.sin(angle) / across;
            return new Vector3f(forward).mul(Mth.cos(angle))
                    .add(right.x * x * unit * sin - up.x * y * unit * sin,
                            right.y * x * unit * sin - up.y * y * unit * sin,
                            right.z * x * unit * sin - up.z * y * unit * sin);
        }

        /**
         * A point of the panel (x, y, and z towards the eyes, in units), where it is drawn this draw. Depth is all
         * but flattened: what a screen draws "in front" must not come out at the face.
         */
        public Vector3f place(float x, float y, float z) {
            Vector3f at = direction(x, y).mul(radius - z * unit * 0.001F).add(fromCamera);
            return view.transformPosition(at);
        }

        /** Where a hand points on it, in its units; null when it points away from it. */
        @Nullable
        public Vector2f pointedAt(@Nullable VrPose hand) {
            if (hand == null) {
                return null;
            }
            // where the hand's ray leaves the bowl: the hand is inside it, so there is one way out ahead
            Vector3f from = hand.position().subtract(eyes).toVector3f();
            Vector3f along = hand.forward();
            float b = from.dot(along);
            float c = from.lengthSquared() - radius * radius;
            float room = b * b - c;
            if (room < 0.0F) {
                return null;
            }
            float t = -b + (float) Math.sqrt(room);
            if (t <= 0.0F) {
                return null;
            }
            Vector3f out = from.fma(t, along).normalize();
            float angle = (float) Math.acos(Mth.clamp(out.dot(forward), -1.0F, 1.0F));
            if (angle > Math.PI / 2.0) {
                return null;
            }
            float x = out.dot(right);
            float y = -out.dot(up);
            float sideways = (float) Math.hypot(x, y);
            if (sideways < 1.0E-6F) {
                return new Vector2f();
            }
            float units = angle * radius / unit / sideways;
            return new Vector2f(x * units, y * units);
        }

        /**
         * A picture on the panel, bent with it: the rectangle (x0, y0) to (x1, y1) of {@code pose}'s space, with the
         * whole texture on it. Colour and blending as already set, like {@code GuiGraphics.blit}.
         */
        public void blit(Matrix4f pose, ResourceLocation texture, float x0, float y0, float x1, float y1) {
            Vector3f corner = pose.transformPosition(x0, y0, 0.0F, new Vector3f());
            float across = corner.distance(pose.transformPosition(x1, y1, 0.0F, new Vector3f())) * unit;
            int pieces = Mth.clamp(Mth.ceil(across / PIECE), 1, 16);
            RenderSystem.setShaderTexture(0, texture);
            RenderSystem.setShader(GameRenderer::getPositionTexShader);
            BufferBuilder buffer = Tesselator.getInstance().getBuilder();
            buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            for (int i = 0; i < pieces; i++) {
                for (int j = 0; j < pieces; j++) {
                    corner(buffer, pose, x0, y0, x1, y1, (float) i / pieces, (float) j / pieces);
                    corner(buffer, pose, x0, y0, x1, y1, (float) i / pieces, (float) (j + 1) / pieces);
                    corner(buffer, pose, x0, y0, x1, y1, (float) (i + 1) / pieces, (float) (j + 1) / pieces);
                    corner(buffer, pose, x0, y0, x1, y1, (float) (i + 1) / pieces, (float) j / pieces);
                }
            }
            BufferUploader.drawWithShader(buffer.end());
        }

        private void corner(BufferBuilder buffer, Matrix4f pose, float x0, float y0, float x1, float y1, float u, float v) {
            Vector3f at = pose.transformPosition(Mth.lerp(u, x0, x1), Mth.lerp(v, y0, y1), 0.0F, new Vector3f());
            Vector3f placed = place(at.x, at.y, at.z);
            buffer.vertex(placed.x, placed.y, placed.z).uv(u, v).endVertex();
        }

        /** Buffers that bend what is drawn into them (in the panel's units, such as text) onto the panel. */
        public MultiBufferSource bend(MultiBufferSource buffers) {
            return type -> new Bent(buffers.getBuffer(type), this);
        }
    }

    /** Passes everything on, with each point moved from the panel's space onto the bowl. */
    private record Bent(VertexConsumer inner, Curve curve) implements VertexConsumer {
        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            Vector3f at = curve.place((float) x, (float) y, (float) z);
            inner.vertex(at.x, at.y, at.z);
            return this;
        }

        @Override
        public VertexConsumer color(int r, int g, int b, int a) {
            inner.color(r, g, b, a);
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            inner.uv(u, v);
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            inner.overlayCoords(u, v);
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            inner.uv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            inner.normal(x, y, z);
            return this;
        }

        @Override
        public void endVertex() {
            inner.endVertex();
        }

        @Override
        public void defaultColor(int r, int g, int b, int a) {
            inner.defaultColor(r, g, b, a);
        }

        @Override
        public void unsetDefaultColor() {
            inner.unsetDefaultColor();
        }
    }
}
