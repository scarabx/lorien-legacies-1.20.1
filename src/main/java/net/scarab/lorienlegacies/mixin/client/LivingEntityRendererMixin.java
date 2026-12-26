package net.scarab.lorienlegacies.mixin.client;

import net.scarab.lorienlegacies.client.body.HeldPose;
import net.scarab.lorienlegacies.client.body.OwnBody;
import net.scarab.lorienlegacies.client.ice.IceFx;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.IronGolemCrackinessLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.scarab.lorienlegacies.ability.Incineration;
import net.scarab.lorienlegacies.client.fire.BodyRender;
import net.scarab.lorienlegacies.client.fire.FireFx;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A mob Lumen's fireball burned is drawn as ash or molten iron, in the pose it burned in (BodyRender). One Glacen's ice
 * holds (Cryokinesis: encased, or impaled on a spike) is drawn in the pose it was caught in, pale with cold in the ice,
 * carried up and tipped on the spike; one that shattered is not drawn (IceFx).
 */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    private static final String RENDER = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V";

    @Inject(method = RENDER, at = @At("HEAD"), cancellable = true)
    private void lorienlegacies$begin(LivingEntity entity, float yaw, float partial, PoseStack poseStack, MultiBufferSource buffers,
                                      int light, CallbackInfo ci) {
        if (BodyRender.begin(entity, poseStack, partial) || IceFx.hidden(entity)) {
            ci.cancel();
            return;
        }
        IceFx.beginRender(entity, partial, poseStack);
    }

    @Inject(method = RENDER, at = @At("RETURN"))
    private void lorienlegacies$end(LivingEntity entity, float yaw, float partial, PoseStack poseStack, MultiBufferSource buffers,
                                    int light, CallbackInfo ci) {
        BodyRender.end();
        IceFx.endRender(poseStack);
    }

    /** It does not tip over as it dies. */
    @WrapOperation(method = RENDER, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;setupRotations(Lnet/minecraft/world/entity/LivingEntity;Lcom/mojang/blaze3d/vertex/PoseStack;FFF)V"))
    private void lorienlegacies$standing(LivingEntityRenderer<?, ?> self, LivingEntity entity, PoseStack poseStack, float bob, float bodyYaw,
                                         float partial, Operation<Void> original) {
        if (HeldPose.of(entity) == null) {
            original.call(self, entity, poseStack, bob, bodyYaw, partial);
            return;
        }
        int deathTime = entity.deathTime;
        entity.deathTime = 0;
        original.call(self, entity, poseStack, bob, bodyYaw, partial);
        entity.deathTime = deathTime;
    }

    /** Its limbs stay where they were when it burned. */
    @WrapOperation(method = RENDER, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/EntityModel;prepareMobModel(Lnet/minecraft/world/entity/Entity;FFF)V"))
    private void lorienlegacies$frozenLimbs(EntityModel<Entity> model, Entity entity, float position, float speed, float partial,
                                            Operation<Void> original) {
        HeldPose body = entity instanceof LivingEntity living ? HeldPose.of(living) : null;
        if (body != null) {
            original.call(model, entity, body.walkPosition, body.walkSpeed, 0.0F);
        } else {
            original.call(model, entity, position, speed, partial);
        }
    }

    @WrapOperation(method = RENDER, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V"))
    private void lorienlegacies$frozenPose(EntityModel<Entity> model, Entity entity, float position, float speed, float age, float headYaw,
                                           float pitch, Operation<Void> original) {
        HeldPose body = entity instanceof LivingEntity living ? HeldPose.of(living) : null;
        if (body != null) {
            original.call(model, entity, body.walkPosition, body.walkSpeed, body.age, body.headYaw, body.pitch);
        } else {
            original.call(model, entity, position, speed, age, headYaw, pitch);
        }
    }

    /** Its body: ash or molten iron, in its own skin. */
    @WrapOperation(method = RENDER, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V"))
    private void lorienlegacies$burnedBody(EntityModel<?> model, PoseStack poseStack, VertexConsumer consumer, int light, int overlay,
                                           float r, float g, float b, float a, Operation<Void> original,
                                           LivingEntity entity, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int packedLight) {
        if (BodyRender.current(entity) != null) {
            @SuppressWarnings("unchecked")
            EntityRenderer<LivingEntity> renderer = (EntityRenderer<LivingEntity>) (Object) this;
            BodyRender.drawModel(model, poseStack, buffers, renderer.getTextureLocation(entity), light);
            return;
        }
        // frozen in the ice: pale and blue with cold
        float cold = IceFx.cold(entity);
        original.call(model, poseStack, consumer, light, overlay, r * (1.0F - 0.32F * cold), g * (1.0F - 0.14F * cold), b, a);
    }

    /** What it wears and holds burns with it. */
    @WrapOperation(method = RENDER, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/layers/RenderLayer;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/Entity;FFFFFF)V"))
    private void lorienlegacies$burnedLayers(RenderLayer<Entity, ?> layer, PoseStack poseStack, MultiBufferSource buffers, int light, Entity entity,
                                             float position, float speed, float partial, float age, float headYaw, float pitch,
                                             Operation<Void> original) {
        if (OwnBody.drawing() && !OwnBody.keeps(layer)) {
            return; // your own body in first person: only the layers made for it (piece 21)
        }
        FireFx.Body body = entity instanceof LivingEntity living ? BodyRender.current(living) : null;
        if (body != null && body.kind == Incineration.MOLTEN && (Object) layer instanceof IronGolemCrackinessLayer) {
            return; // a dead golem has no health left, so vanilla would crack it all over: molten iron has no cracks
        }
        HeldPose held = body != null ? body : entity instanceof LivingEntity living ? IceFx.pose(living) : null;
        if (held != null) {
            original.call(layer, poseStack, body != null ? BodyRender.layers(buffers) : buffers, light, entity, held.walkPosition, held.walkSpeed,
                    0.0F, held.age, held.headYaw, held.pitch);
        } else {
            original.call(layer, poseStack, buffers, light, entity, position, speed, partial, age, headYaw, pitch);
        }
    }

    /** No red flash as it dies. */
    @Inject(method = "getOverlayCoords", at = @At("HEAD"), cancellable = true)
    private static void lorienlegacies$noRedFlash(LivingEntity entity, float whiteOverlay, CallbackInfoReturnable<Integer> cir) {
        if (BodyRender.noOverlay(entity)) {
            cir.setReturnValue(OverlayTexture.NO_OVERLAY);
        }
    }
}
