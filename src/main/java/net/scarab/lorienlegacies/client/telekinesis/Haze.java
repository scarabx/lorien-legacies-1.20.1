package net.scarab.lorienlegacies.client.telekinesis;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import it.unimi.dsi.fastutil.ints.Int2IntMap;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.LorienLegacies;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Telekinesis's heat haze (piece 23): between the holder's palm and what they hold the air shimmers as over hot ground,
 * flowing from the hand to it, with a faint shimmer round the held thing; Deflect's stopped hit is a ripple. Real
 * refraction, not a picture: after the world is drawn (WorldRenderEvents.LAST, in VR once per eye) the finished view is
 * copied, and the haze reads that copy a little off its own place (shaders/core/haze). Subtle: a few pixels at most,
 * a little more while the held thing moves fast. Depth-tested, so it is hidden behind walls like anything else.
 */
public final class Haze {
    private static final int FADE_OUT_TICKS = 6;
    private static final int RIPPLE_TICKS = 9;
    private static final int SEGMENTS = 12;

    /** For the autotest: drawn or not, to see what the haze changes in the picture. */
    public static boolean hidden;
    @Nullable
    private static ShaderInstance shader;
    @Nullable
    private static TextureTarget copy;
    private static final List<Fading> FADING = new ArrayList<>();
    private static final List<Ripple> RIPPLES = new ArrayList<>();

    private record Fading(Entity held, Entity holder, long at) {
    }

    private record Ripple(Vec3 at, long born) {
    }

    private Haze() {
    }

    static void registerShader(CoreShaderRegistrationCallback.RegistrationContext context) throws IOException {
        context.register(new ResourceLocation(LorienLegacies.MOD_ID, "haze"), DefaultVertexFormat.POSITION_COLOR_TEX, loaded -> shader = loaded);
    }

    static void clear() {
        FADING.clear();
        RIPPLES.clear();
    }

    /** {@code held} was let go: its haze fades out from its holder. */
    static void letGo(Entity held) {
        Minecraft mc = Minecraft.getInstance();
        Int2IntMap pairs = ClientTelekinesis.pairs();
        Entity holder = null;
        for (Int2IntMap.Entry pair : pairs.int2IntEntrySet()) {
            if (pair.getIntKey() == held.getId() && mc.level != null) {
                holder = mc.level.getEntity(pair.getIntValue());
            }
        }
        if (holder == null && mc.level != null) {
            holder = nearestPlayer(mc.level, held);
        }
        if (holder != null && mc.level != null) {
            FADING.add(new Fading(held, holder, mc.level.getGameTime()));
        }
    }

    @Nullable
    private static Entity nearestPlayer(ClientLevel level, Entity held) {
        Entity best = null;
        double bestDistance = 40.0 * 40.0;
        for (Entity player : level.players()) {
            double d = player.distanceToSqr(held);
            if (d < bestDistance) {
                best = player;
                bestDistance = d;
            }
        }
        return best;
    }

    /** Deflect stopped a hit there: the air ripples outwards. */
    static void ripple(Vec3 at) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            RIPPLES.add(new Ripple(at, mc.level.getGameTime()));
        }
    }

    // ================================================================== drawing

    public static void render(WorldRenderContext context) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || shader == null) {
            return;
        }
        long now = level.getGameTime();
        FADING.removeIf(f -> now - f.at() > FADE_OUT_TICKS);
        RIPPLES.removeIf(r -> now - r.born() > RIPPLE_TICKS);
        if (hidden || ClientTelekinesis.pairs().isEmpty() && FADING.isEmpty() && RIPPLES.isEmpty()) {
            return;
        }
        copyView(mc);
        float partial = context.tickDelta();
        Vec3 cam = context.camera().getPosition();
        Matrix4f pose = context.matrixStack().last().pose();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        RenderType type = HazeRender.haze(copy.getColorTextureId());
        VertexConsumer out = buffers.getBuffer(type);
        for (Int2IntMap.Entry pair : ClientTelekinesis.pairs().int2IntEntrySet()) {
            Entity held = level.getEntity(pair.getIntKey());
            Entity holder = level.getEntity(pair.getIntValue());
            if (held != null && holder != null) {
                draw(out, pose, cam, partial, held, holder, ClientTelekinesis.faded(held.getId(), partial));
            }
        }
        for (Fading fading : FADING) {
            float left = 1.0F - (now - fading.at() + partial) / FADE_OUT_TICKS;
            if (left > 0.0F && !fading.held().isRemoved()) {
                draw(out, pose, cam, partial, fading.held(), fading.holder(), left);
            }
        }
        for (Ripple ripple : RIPPLES) {
            float age = Mth.clamp((now - ripple.born() + partial) / RIPPLE_TICKS, 0.0F, 1.0F);
            disk(out, pose, cam, ripple.at(), 0.55F + 0.6F * age, 1.0F, true, age);
        }
        buffers.endBatch(type);
    }

    /** The finished view so far, into {@link #copy} (the size of whatever is drawn into: the window, or a VR eye). */
    private static void copyView(Minecraft mc) {
        RenderTarget main = mc.getMainRenderTarget();
        if (copy == null) {
            copy = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
            copy.setFilterMode(GL11.GL_LINEAR);
        } else if (copy.width != main.width || copy.height != main.height) {
            copy.resize(main.width, main.height, Minecraft.ON_OSX);
            copy.setFilterMode(GL11.GL_LINEAR);
        }
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copy.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, copy.width, copy.height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        main.bindWrite(false);
    }

    /** One hold: the beam from the hand, and the shimmer round the held thing, stronger while it moves fast. */
    private static void draw(VertexConsumer out, Matrix4f pose, Vec3 cam, float partial, Entity held, Entity holder, float strength) {
        if (strength <= 0.0F) {
            return;
        }
        Vec3 moved = held.position().subtract(held.xo, held.yo, held.zo);
        float fast = Mth.clamp((float) moved.length() / 1.5F, 0.0F, 1.0F);
        float alpha = strength * (0.55F + 0.45F * fast);
        Vec3 hand = ClientTelekinesis.hand(holder, partial);
        Vec3 centre = ClientTelekinesis.centre(held, partial);
        float size = Math.min(Math.max(held.getBbWidth(), held.getBbHeight()), 6.0F);
        // wide (the user, 26 Dec 2026: "Make the heat haze area bigger"): from the size of a hand at the palm to a little
        // more than the held thing, and round it a shimmer half as big again as it
        beam(out, pose, cam, hand, centre, 0.16F, 0.45F + 0.5F * Math.min(held.getBbWidth(), 2.5F), alpha);
        disk(out, pose, cam, centre, 0.8F + 0.9F * size, alpha * 0.8F, false, 0.0F);
    }

    /**
     * A strip facing the camera from {@code from} to {@code to}, {@code w0} wide at the start, {@code w1} at the end. Its
     * length goes to the shader in blue (32 blocks is 1), so the ripples are the same size in the air however long it is.
     */
    private static void beam(VertexConsumer out, Matrix4f pose, Vec3 cam, Vec3 from, Vec3 to, float w0, float w1, float alpha) {
        Vec3 along = to.subtract(from);
        if (along.lengthSqr() < 1.0E-4) {
            return;
        }
        float length = (float) Math.min(1.0, along.length() / 32.0);
        Vec3[] left = new Vec3[SEGMENTS + 1];
        Vec3[] right = new Vec3[SEGMENTS + 1];
        for (int k = 0; k <= SEGMENTS; k++) {
            float u = k / (float) SEGMENTS;
            Vec3 p = from.add(along.scale(u));
            Vec3 side = along.cross(p.subtract(cam));
            if (side.lengthSqr() < 1.0E-8) {
                side = along.cross(new Vec3(0.0, 1.0, 0.0));
            }
            side = side.normalize().scale(Mth.lerp((float) Math.pow(u, 0.7), w0, w1));
            left[k] = p.subtract(side).subtract(cam);
            right[k] = p.add(side).subtract(cam);
        }
        for (int k = 0; k < SEGMENTS; k++) {
            float u0 = k / (float) SEGMENTS;
            float u1 = (k + 1) / (float) SEGMENTS;
            vertex(out, pose, left[k], 0.0F, 0.0F, length, alpha, u0, 0.0F);
            vertex(out, pose, left[k + 1], 0.0F, 0.0F, length, alpha, u1, 0.0F);
            vertex(out, pose, right[k + 1], 0.0F, 0.0F, length, alpha, u1, 1.0F);
            vertex(out, pose, right[k], 0.0F, 0.0F, length, alpha, u0, 1.0F);
        }
    }

    /** A round shimmer facing the camera, {@code radius} across from its middle; a ripple when {@code ripple}. */
    private static void disk(VertexConsumer out, Matrix4f pose, Vec3 cam, Vec3 at, float radius, float alpha, boolean ripple, float age) {
        Vec3 view = at.subtract(cam);
        if (view.lengthSqr() < 1.0E-4) {
            return;
        }
        Vec3 up = Math.abs(view.normalize().y) > 0.95 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
        Vec3 side = view.cross(up).normalize().scale(radius);
        Vec3 top = side.cross(view).normalize().scale(radius);
        Vec3 c = view;
        float g = ripple ? 1.0F : 0.0F;
        vertex(out, pose, c.subtract(side).subtract(top), 1.0F, g, age, alpha, 0.0F, 0.0F);
        vertex(out, pose, c.add(side).subtract(top), 1.0F, g, age, alpha, 1.0F, 0.0F);
        vertex(out, pose, c.add(side).add(top), 1.0F, g, age, alpha, 1.0F, 1.0F);
        vertex(out, pose, c.subtract(side).add(top), 1.0F, g, age, alpha, 0.0F, 1.0F);
    }

    private static void vertex(VertexConsumer out, Matrix4f pose, Vec3 p, float r, float g, float b, float a, float u, float v) {
        out.vertex(pose, (float) p.x, (float) p.y, (float) p.z).color(r, g, b, Mth.clamp(a, 0.0F, 1.0F)).uv(u, v).endVertex();
    }

    /** The render type: the haze shader, reading the copy of the view. */
    private static final class HazeRender extends RenderType {
        private static int texture;
        private static final RenderType HAZE = create("lorienlegacies_haze", DefaultVertexFormat.POSITION_COLOR_TEX, VertexFormat.Mode.QUADS,
                1 << 14, false, false, CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> shader))
                        .setTextureState(new EmptyTextureStateShard(() -> RenderSystem.setShaderTexture(0, texture), () -> {
                        }))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setWriteMaskState(COLOR_WRITE)
                        .setCullState(NO_CULL)
                        .setDepthTestState(LEQUAL_DEPTH_TEST)
                        .createCompositeState(false));

        private HazeRender(String name, VertexFormat format, VertexFormat.Mode mode, int size, boolean crumbling, boolean sort,
                           Runnable setup, Runnable clear) {
            super(name, format, mode, size, crumbling, sort, setup, clear);
        }

        static RenderType haze(int copyTexture) {
            texture = copyTexture;
            return HAZE;
        }
    }

    /** For the autotest: the shader loaded. */
    public static boolean loaded() {
        return shader != null;
    }

    /** For the autotest: how many hazes are drawn (holds, fading ones and ripples). */
    public static int count() {
        return ClientTelekinesis.pairs().size() + FADING.size() + RIPPLES.size();
    }
}
