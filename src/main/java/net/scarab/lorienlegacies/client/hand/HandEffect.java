package net.scarab.lorienlegacies.client.hand;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;

/**
 * Something a legacy shows on the player's own hand in first person (a fireball, ice, an aura), for both ways
 * of playing. On a flat screen the arm is the game's drawing, so the effect animates it and draws it. In VR the
 * hand is the player's real one: the game (Vivecraft) draws it where it is, nothing may move it, and the
 * effect only adds what is on it. Register it with {@link HandEffects#register} and both work.
 */
public interface HandEffect {
    /** It is on this hand now: the hand is bare (in VR the item it holds is not drawn). */
    boolean isOn(AbstractClientPlayer player, InteractionHand hand);

    /**
     * Flat screen, while it is on: draws the arm and the effect in place of the game's own draw of that hand
     * (ItemInHandRenderer.renderArmWithItem). The space is the view: the camera at the origin, looking along -z.
     */
    void drawFlat(AbstractClientPlayer player, InteractionHand hand, float partial, PoseStack poseStack, MultiBufferSource buffers, int light);

    /** VR, while it is on: draws the effect on the real hand. Once for each eye every frame, after the world. */
    void drawInVr(AbstractClientPlayer player, InteractionHand hand, float partial, VrHand where, MultiBufferSource buffers);
}
