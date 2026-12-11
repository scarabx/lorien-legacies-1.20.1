package net.scarab.lorienlegacies.client.hand;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.client.vr.Vr;
import net.scarab.lorienlegacies.client.vr.VrPose;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/** Draws what legacies show on the player's own hands ({@link HandEffect}), on a flat screen and in VR. */
public final class HandEffects {
    private static final List<HandEffect> EFFECTS = new ArrayList<>();

    private HandEffects() {
    }

    public static void register(HandEffect effect) {
        EFFECTS.add(effect);
    }

    @Nullable
    private static HandEffect on(AbstractClientPlayer player, InteractionHand hand) {
        for (HandEffect effect : EFFECTS) {
            if (effect.isOn(player, hand)) {
                return effect;
            }
        }
        return null;
    }

    /** Flat screen (ItemInHandRendererMixin): true when an effect drew this hand in place of the game. */
    public static boolean drawFlat(AbstractClientPlayer player, InteractionHand hand, float partial, PoseStack poseStack,
                                   MultiBufferSource buffers, int light) {
        HandEffect effect = Vr.active() ? null : on(player, hand);
        if (effect == null) {
            return false;
        }
        effect.drawFlat(player, hand, partial, poseStack, buffers, light);
        return true;
    }

    /** In VR this hand has an effect on it, so it is drawn bare (VrBareHandMixin). */
    public static boolean bareInVr(AbstractClientPlayer player, InteractionHand hand) {
        return Vr.active() && on(player, hand) != null;
    }

    /** VR: after the world, for each of the player's eyes. Vivecraft has drawn the hands themselves by now. */
    public static void drawInVr(WorldRenderContext context) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.getCameraEntity() != player || !Vr.ownEyes()) {
            return;
        }
        Vec3 camera = context.camera().getPosition();
        Matrix4f view = context.matrixStack().last().pose();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        for (InteractionHand hand : InteractionHand.values()) {
            HandEffect effect = on(player, hand);
            VrPose pose = effect == null ? null : Vr.hand(hand);
            if (pose != null) {
                effect.drawInVr(player, hand, context.tickDelta(), VrHand.of(pose, Vr.scale(), camera, view), buffers);
            }
        }
        buffers.endBatch();
    }
}
