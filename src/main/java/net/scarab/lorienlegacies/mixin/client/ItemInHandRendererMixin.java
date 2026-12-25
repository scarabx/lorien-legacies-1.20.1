package net.scarab.lorienlegacies.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.scarab.lorienlegacies.client.hand.HandEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A hand with a legacy's effect on it (Lumen's fireball) is drawn by that effect (HandEffects). Not in VR. */
@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void lorienlegacies$castingHand(AbstractClientPlayer player, float partial, float pitch, InteractionHand hand, float swing,
                                            ItemStack stack, float equip, PoseStack poseStack, MultiBufferSource buffers, int light,
                                            CallbackInfo ci) {
        if (HandEffects.drawFlat(player, hand, partial, poseStack, buffers, light)) {
            ci.cancel();
        }
    }
}
