package net.scarab.lorienlegacies.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.scarab.lorienlegacies.client.body.OwnBody;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Your own body drawn in first person (OwnBody, piece 21): behind the eye, without its head and arms. */
@Mixin(PlayerRenderer.class)
public abstract class PlayerRendererMixin {
    private static final String RENDER = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V";

    @Inject(method = RENDER, at = @At("HEAD"))
    private void lorienlegacies$begin(AbstractClientPlayer player, float yaw, float partial, PoseStack poseStack, MultiBufferSource buffers,
                                      int light, CallbackInfo ci) {
        OwnBody.begin(player, partial, poseStack);
    }

    @Inject(method = RENDER, at = @At("RETURN"))
    private void lorienlegacies$end(AbstractClientPlayer player, float yaw, float partial, PoseStack poseStack, MultiBufferSource buffers,
                                    int light, CallbackInfo ci) {
        OwnBody.end(poseStack);
    }

    @Inject(method = "setModelProperties", at = @At("TAIL"))
    private void lorienlegacies$noHeadNoArms(AbstractClientPlayer player, CallbackInfo ci) {
        if (OwnBody.drawing()) {
            OwnBody.hideParts(((PlayerRenderer) (Object) this).getModel());
        }
    }
}
