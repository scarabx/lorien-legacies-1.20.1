package net.scarab.lorienlegacies.client.tutorial;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.LorienLegacies;
import net.scarab.lorienlegacies.client.fire.HandFire;
import net.scarab.lorienlegacies.client.vr.Vr;
import net.scarab.lorienlegacies.client.vr.VrPose;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * The tutorial's hologram (REBORN_PLAN.md, piece 15): a little scene played once in the air in front of you, at
 * half size, about two blocks ahead at waist height, where you were looking when it started. It is see-through,
 * with fine lines of light drifting up through it and a disc of light in the legacy's colour under it, and it
 * is drawn over the world; one line of words under it says what is happening. Only you see it, flat and in VR
 * alike. It ends by itself, or when its controls are closed (HologramControls: pause, back, forward, a speed
 * slider; piece 18), or when the radial menu opens again, or when you go more than 12 blocks from it.
 *
 * <p>How it is drawn: once a frame, after the world (each eye in VR), the scene is drawn on its own into a
 * picture of the same size, with the world's camera; that picture is laid over the world through the
 * {@code hologram} shader, which makes it see-through; then the words, in the world, over everything.
 */
public final class Hologram {
    /** The scene is drawn at this size: a block of it is half a block. */
    public static final float SCALE = 0.5F;
    /** Where it stands: this far ahead of the eyes (blocks), its floor this far below them (about the waist). */
    static final double AHEAD = 2.8;
    static final double BELOW_EYES = 0.65;
    /** Going this far from it ends it (blocks). */
    private static final double LEAVE = 12.0;
    /** It fades in and out over this long (ticks). */
    private static final int FADE = 12;
    /** The words: blocks to a font pixel, and the widest line (font pixels). */
    private static final float TEXT = 0.0115F;
    private static final int TEXT_WIDTH = 180;
    /** The title may be a little wider, so a long legacy's name stays on one line. */
    private static final int TITLE_WIDTH = 230;
    /** Lines the words take before they grow upward (the title and two lines), so they stay clear of the hotbar. */
    private static final int LINES_DOWN = 3;

    private static ShaderInstance shader;
    /** The scene's picture, one for each size drawn into (in VR the eyes and the desktop's window can differ). */
    private static final Map<Long, TextureTarget> PICTURES = new HashMap<>();
    private static final MultiBufferSource.BufferSource BUFFERS = MultiBufferSource.immediate(new BufferBuilder(1 << 18));

    @Nullable
    private static Showing showing;

    private Hologram() {
    }

    /** Registers the shader and the hooks: ticking at the end of each client tick, drawing after the world. */
    public static void init() {
        CoreShaderRegistrationCallback.EVENT.register(Hologram::registerShader);
    }

    private static void registerShader(CoreShaderRegistrationCallback.RegistrationContext context) throws IOException {
        context.register(new ResourceLocation(LorienLegacies.MOD_ID, "hologram"), DefaultVertexFormat.POSITION_TEX, s -> shader = s);
    }

    // ================================================================== showing one

    /** The speeds the controls' slider steps through; 1x is the scene's own pace. */
    public static final float[] SPEEDS = {0.25F, 0.5F, 0.75F, 1.0F, 1.25F, 1.5F, 1.75F, 2.0F};
    /** Back and forward jump this far (ticks of the scene). */
    public static final int JUMP = 100;
    /** The speed chosen on the slider: it stays for the next hologram. */
    private static float speed = 1.0F;

    /** Plays a scene in front of you, ending one that is already playing; {@code scene} builds it (again, to rewind). */
    public static void show(Function<ClientLevel, Script> scene, ClientLevel level) {
        Script script = scene.apply(level);
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        Vec3 eyes;
        float yaw;
        VrPose head = Vr.head();
        if (head != null) {
            eyes = head.position();
            Vector3f look = head.forward();
            yaw = (float) Math.atan2(-look.x, look.z);
        } else {
            eyes = mc.player.getEyePosition();
            yaw = mc.player.getYRot() * Mth.DEG_TO_RAD;
        }
        Vec3 ahead = new Vec3(-Mth.sin(yaw), 0.0, Mth.cos(yaw)).scale(AHEAD);
        Vec3 anchor = eyes.add(ahead).subtract(0.0, BELOW_EYES, 0.0);
        showing = new Showing(scene, script, anchor, yaw);
    }

    // ================================================================== the controls (HologramControls)

    public static boolean paused() {
        return showing != null && showing.paused;
    }

    public static void pause(boolean paused) {
        if (showing != null) {
            showing.paused = paused;
        }
    }

    public static float speed() {
        return speed;
    }

    public static void speed(float chosen) {
        speed = Mth.clamp(chosen, SPEEDS[0], SPEEDS[SPEEDS.length - 1]);
    }

    /** Goes to tick {@code t} of the scene: forward by playing on to it at once, back by building it again. */
    public static void seek(int t) {
        Showing now = showing;
        if (now == null || now.endAt >= 0) {
            return;
        }
        Script script = now.script;
        int to = Mth.clamp(t, 0, Math.max(0, script.length() - 1));
        if (to < script.time()) {
            script = now.scene.apply(script.stage.level);
            now.script = script;
        }
        script.skipTo(to);
        now.progress = 0.0F;
    }

    public static boolean showing() {
        return showing != null;
    }

    /** What is playing (tests). */
    @Nullable
    public static Script script() {
        return showing != null ? showing.script : null;
    }

    /** Where it stands (tests). */
    @Nullable
    public static Vec3 anchor() {
        return showing != null ? showing.anchor : null;
    }

    /** Ends it, fading out. */
    public static void stop() {
        if (showing != null && showing.endAt < 0) {
            showing.endAt = showing.age;
        }
    }

    /** Ends it at once (leaving the world), and lets go of its pictures. */
    public static void clear() {
        showing = null;
        RenderSystem.recordRenderCall(() -> {
            PICTURES.values().forEach(TextureTarget::destroyBuffers);
            PICTURES.clear();
        });
    }

    /** End of every client tick. */
    public static void tick(Minecraft mc) {
        Showing now = showing;
        if (now == null) {
            return;
        }
        if (mc.player == null || mc.level == null || mc.level != now.script.stage.level) {
            showing = null;
            return;
        }
        now.age++;
        if (now.endAt < 0) {
            if (!now.paused) {
                now.progress += now.rate();
                while (now.progress >= 1.0F && !now.script.done()) {
                    now.script.tick();
                    now.progress -= 1.0F;
                }
            }
            if (now.script.done() || mc.player.getEyePosition().distanceTo(now.anchor) > LEAVE) {
                now.endAt = now.age;
            }
        } else if (now.age - now.endAt >= FADE) {
            showing = null;
        }
    }

    private static final class Showing {
        final Function<ClientLevel, Script> scene;
        Script script;
        boolean paused;
        /** How far into its next tick the scene is (0 to 1): it plays slower or faster than the game's ticks. */
        float progress;
        final Vec3 anchor;
        /** The way you were looking (radians, as the game's yaw): the scene faces back along it. */
        final float yaw;
        int age;
        int endAt = -1;

        Showing(Function<ClientLevel, Script> scene, Script script, Vec3 anchor, float yaw) {
            this.scene = scene;
            this.script = script;
            this.anchor = anchor;
            this.yaw = yaw;
        }

        /** Ticks of the scene in one tick of the game. */
        float rate() {
            return script.pace * speed;
        }

        /** The scene's own partial tick, for a frame {@code partial} of the way into the game's tick. */
        float scenePartial(float partial) {
            if (paused || endAt >= 0 || script.done()) {
                return paused ? progress : 0.0F;
            }
            return Math.min(progress + partial * rate(), 0.999F);
        }

        float alpha(float partial) {
            float t = age + partial;
            float in = Mth.clamp(t / FADE, 0.0F, 1.0F);
            float out = endAt < 0 ? 1.0F : 1.0F - Mth.clamp((t - endAt) / FADE, 0.0F, 1.0F);
            return in * out;
        }
    }

    /**
     * Where the scene stands: turns a point of the scene (its own units, x to your right, z towards you) into
     * the camera's space (the camera at the origin, the world's axes).
     */
    record Place(Vec3 anchor, Vec3 camera, float cos, float sin) {
        static Place of(Vec3 anchor, Vec3 camera, float yaw) {
            return new Place(anchor, camera, Mth.cos(yaw), Mth.sin(yaw));
        }

        Vector3f toCamera(Vector3f p) {
            float x = p.x * SCALE, y = p.y * SCALE, z = p.z * SCALE;
            // the scene's x is your right (-cos, 0, -sin); its z comes towards you (sin, 0, -cos)
            double wx = -x * cos + z * sin;
            double wz = -x * sin - z * cos;
            return new Vector3f((float) (anchor.x + wx - camera.x), (float) (anchor.y + y - camera.y), (float) (anchor.z + wz - camera.z));
        }
    }

    // ================================================================== drawing

    /** After the world, every frame (each eye in VR). */
    public static void render(WorldRenderContext context) {
        Showing now = showing;
        if (now == null || shader == null) {
            return;
        }
        float partial = context.tickDelta();
        float alpha = now.alpha(partial);
        if (alpha <= 0.0F) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        // what is being drawn into now: the world's picture (in VR, this eye's)
        int target = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
        int[] viewport = new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
        int width = viewport[2], height = viewport[3];
        if (width <= 0 || height <= 0) {
            return;
        }
        if (PICTURES.size() > 4) {
            PICTURES.values().forEach(TextureTarget::destroyBuffers);
            PICTURES.clear();
        }
        TextureTarget picture = PICTURES.computeIfAbsent(((long) width << 32) | height,
                size -> new TextureTarget(width, height, true, Minecraft.ON_OSX));
        picture.setClearColor(0.0F, 0.0F, 0.0F, 0.0F);
        picture.clear(Minecraft.ON_OSX);
        picture.bindWrite(true);

        Vec3 camera = context.camera().getPosition();
        Place place = Place.of(now.anchor, camera, now.yaw);
        PoseStack world = context.matrixStack();
        PoseStack stage = new PoseStack();
        stage.last().pose().set(world.last().pose());
        stage.last().normal().set(world.last().normal());
        stage.translate(now.anchor.x - camera.x, now.anchor.y - camera.y, now.anchor.z - camera.z);
        stage.mulPose(Axis.YP.rotation(Mth.PI - now.yaw));
        stage.scale(SCALE, SCALE, SCALE);

        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        float handSize = HandFire.modelSize;
        HandFire.modelSize = SCALE;
        try {
            now.script.stage.draw(world, stage, place, BUFFERS, now.scenePartial(partial));
        } finally {
            HandFire.modelSize = handSize;
            BUFFERS.endBatch();
        }

        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, target);
        RenderSystem.viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
        int color = now.script.stage.legacy.color;
        lay(picture, alpha, now.age + partial, color);
        drawWords(mc, world, place, now, alpha, partial);
    }

    /** Lays the scene's picture over the world, see-through. */
    private static void lay(TextureTarget picture, float alpha, float time, int color) {
        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderTexture(0, picture.getColorTextureId());
        shader.safeGetUniform("Opacity").set(alpha);
        shader.safeGetUniform("Time").set(time / 20.0F);
        shader.safeGetUniform("Tint").set(((color >> 16) & 255) / 255.0F, ((color >> 8) & 255) / 255.0F, (color & 255) / 255.0F);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting sorting = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(new Matrix4f(), VertexSorting.ORTHOGRAPHIC_Z);
        PoseStack modelView = RenderSystem.getModelViewStack();
        modelView.pushPose();
        modelView.setIdentity();
        RenderSystem.applyModelViewMatrix();
        BufferBuilder quad = Tesselator.getInstance().getBuilder();
        quad.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        quad.vertex(-1.0F, -1.0F, 0.0F).uv(0.0F, 0.0F).endVertex();
        quad.vertex(1.0F, -1.0F, 0.0F).uv(1.0F, 0.0F).endVertex();
        quad.vertex(1.0F, 1.0F, 0.0F).uv(1.0F, 1.0F).endVertex();
        quad.vertex(-1.0F, 1.0F, 0.0F).uv(0.0F, 1.0F).endVertex();
        BufferUploader.drawWithShader(quad.end());
        modelView.popPose();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(projection, sorting);
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    /**
     * On the front of the scene's floor, facing you: what it shows (in the legacy's colour), then the line of the
     * moment. Under the floor they would be out of view when you look straight ahead.
     */
    private static void drawWords(Minecraft mc, PoseStack world, Place place, Showing now, float alpha, float partial) {
        Script script = now.script;
        Component line = script.line();
        Font font = mc.font;
        Vector3f at = place.toCamera(new Vector3f(0.0F, -0.1F, 1.1F));
        PoseStack pose = Stage.billboard(world, at, TEXT);
        Matrix4f m = pose.last().pose();
        Component title = script.title.copy().withStyle(ChatFormatting.BOLD);
        float lineAlpha = alpha * script.lineAlpha(now.scenePartial(partial));
        int lines = font.split(title, TITLE_WIDTH).size() + (line == null ? 0 : font.split(line, TEXT_WIDTH).size());
        int y = -Math.max(0, lines - LINES_DOWN) * (font.lineHeight + 1);
        y = words(font, m, title, y, TITLE_WIDTH, script.stage.legacy.color, alpha * 0.9F);
        if (line != null) {
            words(font, m, line, y + 2, TEXT_WIDTH, 0xE8ECF4, lineAlpha);
        }
        BUFFERS.endBatch();
        world.popPose();
        RenderSystem.enableDepthTest();
    }

    /** Wrapped lines centred on x 0 from {@code y} down; returns where the next would start. */
    private static int words(Font font, Matrix4f m, Component text, int y, int width, int rgb, float alpha) {
        if (alpha <= 0.01F) {
            return y + font.lineHeight;
        }
        List<FormattedCharSequence> lines = font.split(text, width);
        int color = (Math.max(4, (int) (alpha * 255.0F)) << 24) | (rgb & 0xFFFFFF);
        // the dark backing first: the font's own is drawn after the letters, and with nothing hidden (seen through)
        // it would lie over them
        VertexConsumer back = BUFFERS.getBuffer(RenderType.textBackgroundSeeThrough());
        int shade = (int) (alpha * 0x90);
        int top = y;
        for (FormattedCharSequence part : lines) {
            float half = font.width(part) / 2.0F + 2.0F;
            back.vertex(m, -half, top + font.lineHeight, 0.0F).color(0, 0, 0, shade).uv2(LightTexture.FULL_BRIGHT).endVertex();
            back.vertex(m, half, top + font.lineHeight, 0.0F).color(0, 0, 0, shade).uv2(LightTexture.FULL_BRIGHT).endVertex();
            back.vertex(m, half, top - 1, 0.0F).color(0, 0, 0, shade).uv2(LightTexture.FULL_BRIGHT).endVertex();
            back.vertex(m, -half, top - 1, 0.0F).color(0, 0, 0, shade).uv2(LightTexture.FULL_BRIGHT).endVertex();
            top += font.lineHeight + 1;
        }
        BUFFERS.endBatch();
        for (FormattedCharSequence part : lines) {
            font.drawInBatch(part, -font.width(part) / 2.0F, y, color, true, m, BUFFERS, Font.DisplayMode.SEE_THROUGH, 0,
                    LightTexture.FULL_BRIGHT);
            y += font.lineHeight + 1;
        }
        BUFFERS.endBatch();
        return y;
    }
}
