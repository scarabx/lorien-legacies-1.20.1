package net.scarab.lorienlegacies.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.scarab.lorienlegacies.client.fire.HandFire;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While Lumen's fireball is on the main hand, that hand is drawn bare, with the fire (HandFire). */
@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void lorienlegacies$castingHand(AbstractClientPlayer player, float partial, float pitch, InteractionHand hand, float swing,
                                            ItemStack stack, float equip, PoseStack poseStack, MultiBufferSource buffers, int light,
                                            CallbackInfo ci) {
        if (hand == InteractionHand.MAIN_HAND && HandFire.firstPerson(player, partial, poseStack, buffers, light)) {
            ci.cancel();
        }
    }
}
