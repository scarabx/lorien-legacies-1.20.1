package net.scarab.lorienlegacies.mixin.client;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.scarab.lorienlegacies.client.hand.HandEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * In VR, a hand with a legacy's effect on it is drawn bare: Vivecraft draws the hand, and is told it is empty.
 * The priority puts this before Vivecraft's own draw (999), which takes over the whole method.
 */
@Mixin(value = ItemInHandRenderer.class, priority = 900)
public abstract class VrBareHandMixin {
    @ModifyVariable(method = "renderArmWithItem", at = @At("HEAD"), argsOnly = true)
    private ItemStack lorienlegacies$bareInVr(ItemStack held, AbstractClientPlayer player, float partial, float pitch, InteractionHand hand) {
        return HandEffects.bareInVr(player, hand) ? ItemStack.EMPTY : held;
    }
}
