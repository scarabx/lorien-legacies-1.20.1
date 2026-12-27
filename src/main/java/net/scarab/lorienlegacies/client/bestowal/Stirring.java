package net.scarab.lorienlegacies.client.bestowal;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.scarab.lorienlegacies.LorienLegacies;
import net.scarab.lorienlegacies.bestowal.Bestowal;
import net.scarab.lorienlegacies.client.vr.Vr;
import net.scarab.lorienlegacies.client.vr.VrPanel;
import net.scarab.lorienlegacies.legacy.Legacy;
import net.scarab.lorienlegacies.network.Packets;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

/**
 * A legacy stirring (REBORN_PLAN.md, piece 16): a close call tried for it and gave nothing yet, so its picture
 * glows in front of your eyes for about three seconds, in its colour, with a heartbeat and a line under it. It is
 * stronger every time (one beat, then two, then three; "Something stirs in you...", "It is waking...", "It is
 * almost awake."). On the screen it is over the crosshair; in VR it hangs in front of the eyes (a {@link VrPanel})
 * and the controllers pulse with the beats.
 *
 * <p>Ximic stirs the other way (the user, 27 Dec 2026): its chance never grows, its 5 rolls run out, so each miss is
 * fainter than the last (one beat, quieter, a dimmer glow in shifting rainbow colours), and the fifth flickers out with
 * a goodbye: "The stirring fades. It will not come again."
 */
public final class Stirring {
    /** How long it shows (ticks). */
    public static final int LENGTH = 64;
    private static final int FADE_IN = 6;
    private static final int FADE_OUT = 20;
    private static final int FIRST_BEAT = 2;
    private static final int BEAT_GAP = 14;
    /** The strongest stirring: three beats, the last line. */
    private static final int STRONGEST = 3;
    private static final float ICON_SIZE = 40.0F;
    /** VR: as the radial menu's panel, a little bigger words. */
    private static final float VR_UNIT = 0.0058F;
    private static final float VR_TEXT = 1.35F;
    private static final ResourceLocation GLOW = new ResourceLocation(LorienLegacies.MOD_ID, "textures/gui/radial/glow.png");
    private static final VrPanel PANEL = new VrPanel();

    @Nullable
    private static Legacy legacy;
    private static int stage;
    private static int age;

    private Stirring() {
    }

    public static void init() {
        ClientPlayNetworking.registerGlobalReceiver(Packets.Stir.TYPE, (packet, player, sender) -> {
            Legacy which = Legacy.byId(packet.legacy());
            if (which != null) {
                start(which, packet.stage());
            }
        });
    }

    /** {@code stage}: the tries that gave nothing since the last new legacy, 1 and up; for Ximic, its rolls used (1 to 5). */
    public static void start(Legacy which, int stage) {
        legacy = which;
        Stirring.stage = Math.max(1, stage);
        age = 0;
        PANEL.placeInFront();
    }

    public static void clear() {
        legacy = null;
    }

    @Nullable
    public static Legacy showing() {
        return legacy;
    }

    public static int stage() {
        return stage;
    }

    /** The line it shows now. */
    public static Component line() {
        if (ximic()) {
            return Component.translatable("bestowal.lorienlegacies.stir.ximic." + Mth.clamp(stage, 1, Bestowal.XIMIC_ROLLS));
        }
        return Component.translatable("bestowal.lorienlegacies.stir." + Math.min(stage, STRONGEST));
    }

    private static boolean ximic() {
        return legacy == Legacy.XIMIC;
    }

    /** Ximic's last roll missed: it flickers out. */
    private static boolean goodbye() {
        return ximic() && stage >= Bestowal.XIMIC_ROLLS;
    }

    private static int beats() {
        return ximic() ? 1 : Math.min(stage, STRONGEST);
    }

    /** 0 to 1: the others grow stronger with each try; Ximic fades with each roll (1, 0.8, 0.6, 0.4, 0.2). */
    private static float strength() {
        if (ximic()) {
            return (Bestowal.XIMIC_ROLLS + 1 - Mth.clamp(stage, 1, Bestowal.XIMIC_ROLLS)) / (float) Bestowal.XIMIC_ROLLS;
        }
        return Math.min(stage, STRONGEST) / (float) STRONGEST;
    }

    public static void tick(Minecraft mc) {
        if (legacy == null) {
            return;
        }
        if (mc.player == null) {
            legacy = null;
            return;
        }
        for (int i = 0; i < beats(); i++) {
            if (age == FIRST_BEAT + i * BEAT_GAP) {
                beat(mc);
            }
        }
        if (++age >= LENGTH) {
            legacy = null;
        }
    }

    private static void beat(Minecraft mc) {
        float s = strength();
        // Ximic's beat grows quieter with each roll; the others' louder
        float volume = ximic() ? 0.35F + 0.65F * s : 1.0F;
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.WARDEN_HEARTBEAT, ximic() ? 0.8F : 0.6F + 0.4F * s, volume));
        Vr.buzz(InteractionHand.MAIN_HAND, 0.08F, 0.3F + 0.4F * s);
        Vr.buzz(InteractionHand.OFF_HAND, 0.08F, 0.3F + 0.4F * s);
    }

    // ------------------------------------------------------------------ drawing

    /** On the screen, with the HUD: over the crosshair. */
    public static void render(GuiGraphics g, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (legacy == null || mc.player == null || Vr.active()) {
            return;
        }
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(g.guiWidth() / 2.0F, g.guiHeight() / 2.0F, 0.0F);
        draw(g, mc.font, age + partial, -46.0F, -18.0F, 1.0F);
        pose.popPose();
    }

    /** VR: in front of the eyes, drawn over everything, once for each eye (and the mirror). */
    public static void renderInVr(WorldRenderContext context) {
        Minecraft mc = Minecraft.getInstance();
        if (legacy == null || mc.player == null || !Vr.active()) {
            return;
        }
        // the same time for every draw of one frame (each eye, the mirror): it follows the look once a frame
        PANEL.follow(mc.player.tickCount + (double) context.tickDelta());
        Matrix4f panel = PANEL.matrix(context.camera().getPosition(), VR_UNIT);
        if (panel == null) {
            return;
        }
        mc.renderBuffers().bufferSource().endBatch();
        // a close call in lava or under water: its thick fog would hide the words
        float fogStart = RenderSystem.getShaderFogStart();
        FogRenderer.setupNoFog();
        GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
        PoseStack pose = g.pose();
        pose.mulPoseMatrix(context.matrixStack().last().pose());
        pose.mulPoseMatrix(panel);
        RenderSystem.disableCull();
        draw(g, mc.font, age + context.tickDelta(), -16.0F, 16.0F, VR_TEXT);
        RenderSystem.enableCull();
        RenderSystem.setShaderFogStart(fogStart);
    }

    /** Fades in, holds, fades out: 0 to 1. Ximic's goodbye flickers in its second half, as a dying light. */
    private static float envelope(float t) {
        float k = Mth.clamp(t / FADE_IN, 0.0F, 1.0F) * Mth.clamp((LENGTH - t) / FADE_OUT, 0.0F, 1.0F);
        if (goodbye() && t > LENGTH / 2.0F) {
            k *= Mth.sin(t * 1.7F) * Mth.sin(t * 0.63F) > 0.1F ? 1.0F : 0.25F;
        }
        return k;
    }

    /** The heartbeats' swell: up at each beat, dying away. */
    private static float pulse(float t) {
        float p = 0.0F;
        for (int i = 0; i < beats(); i++) {
            float since = t - (FIRST_BEAT + i * BEAT_GAP);
            if (since >= 0.0F) {
                p += (float) Math.exp(-since / 4.0F);
            }
        }
        return Math.min(p, 1.5F);
    }

    /** Round the origin: the glow and the picture at {@code iconY}, the line at {@code wordsY}. */
    private static void draw(GuiGraphics g, Font font, float t, float iconY, float wordsY, float textScale) {
        float k = envelope(t);
        if (legacy == null || k <= 0.0F) {
            return;
        }
        float s = strength();
        float p = pulse(t);
        // Ximic: white with a rainbow, its colours slowly shifting
        int rgb = ximic() ? Mth.hsvToRgb((t / 48.0F) % 1.0F, 0.45F, 1.0F) : legacy.color;
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        // its colour as light, swelling with the beats
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        sprite(g, GLOW, 128, iconY, (100.0F + 50.0F * s) * (1.0F + 0.25F * p), rgb, k * (0.3F + 0.4F * s) * (0.6F + 0.6F * p));
        RenderSystem.defaultBlendFunc();
        // its picture: faint the first time, clear by the third (Ximic: clear the first time, faint by the fifth)
        sprite(g, legacy.icon(), 128, iconY, ICON_SIZE * (1.0F + 0.08F * p), 0xFFFFFF, k * (0.4F + 0.6F * s));
        Component line = line();
        int r = (((rgb >> 16) & 255) + 2 * 255) / 3;
        int gr = (((rgb >> 8) & 255) + 2 * 255) / 3;
        int b = ((rgb & 255) + 2 * 255) / 3;
        int alpha = Math.max(5, (int) (k * 255.0F));
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(0.0F, wordsY, 0.0F);
        pose.scale(textScale, textScale, 1.0F);
        g.drawString(font, line, -font.width(line) / 2, 0, (alpha << 24) | (r << 16) | (gr << 8) | b, true);
        pose.popPose();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();
    }

    private static void sprite(GuiGraphics g, ResourceLocation texture, int textureSize, float y, float size, int rgb, float alpha) {
        Minecraft.getInstance().getTextureManager().getTexture(texture).setFilter(true, false);
        RenderSystem.setShaderColor(((rgb >> 16) & 255) / 255.0F, ((rgb >> 8) & 255) / 255.0F, (rgb & 255) / 255.0F, alpha);
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(0.0F, y, 0.0F);
        pose.scale(size / textureSize, size / textureSize, 1.0F);
        g.blit(texture, -textureSize / 2, -textureSize / 2, 0, 0, textureSize, textureSize, textureSize, textureSize);
        pose.popPose();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }
}
