package net.scarab.lorienlegacies.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.scarab.lorienlegacies.client.fire.BodyFire;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Your own body drawn in first person (Human Fireball): no head (the eye is inside it), and the body leant back and
 * moved forward (BodyFire.LEAN_DEGREES, SHIFT_FORWARD), so looking down you see your chest, arms, legs and feet
 * instead of the tops of your shoulders.
 */
@Mixin(PlayerRenderer.class)
public abstract class PlayerRendererMixin {
    @Inject(method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"))
    private void lorienlegacies$setBack(AbstractClientPlayer player, float yaw, float partial, PoseStack poseStack, MultiBufferSource buffers,
                                        int light, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (player == mc.player && mc.screen == null && BodyFire.ownBodyView()) {
            float bodyYaw = (float) Math.toRadians(Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot));
            float sin = Mth.sin(bodyYaw);
            float cos = Mth.cos(bodyYaw);
            // forward is (-sin, 0, cos), right (-cos, 0, -sin); turning about the right axis tips the top backwards
            poseStack.translate(-sin * BodyFire.SHIFT_FORWARD, 0.0, cos * BodyFire.SHIFT_FORWARD);
            poseStack.mulPose(new Quaternionf().rotateAxis((float) Math.toRadians(BodyFire.LEAN_DEGREES), -cos, 0.0F, -sin));
        }
    }

    @Inject(method = "setModelProperties", at = @At("TAIL"))
    private void lorienlegacies$noHeadInFirstPerson(AbstractClientPlayer player, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (player == mc.player && mc.screen == null && BodyFire.ownBodyView()) {
            PlayerModel<AbstractClientPlayer> model = ((PlayerRenderer) (Object) this).getModel();
            model.head.visible = false;
            model.hat.visible = false;
        }
    }
}
