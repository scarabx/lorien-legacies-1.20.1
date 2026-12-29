package net.scarab.lorienlegacies.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.scarab.lorienlegacies.ability.Incineration;
import net.scarab.lorienlegacies.ability.VanillaEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Noxen's night vision is always at full strength (vanilla reads it from the effect's time left). Seen from a body
 * Lumen's fire burned (your own, burning to ash), the view stays as it was: no hurt shake and no roll of falling over.
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(method = "getNightVisionScale", at = @At("HEAD"), cancellable = true)
    private static void lorienlegacies$noxen(LivingEntity entity, float partialTick, CallbackInfoReturnable<Float> cir) {
        if (!entity.hasEffect(MobEffects.NIGHT_VISION) && VanillaEffects.emulates(entity, MobEffects.NIGHT_VISION)) {
            cir.setReturnValue(1.0F);
        }
    }

    @Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true)
    private void lorienlegacies$burnedStill(PoseStack poseStack, float partialTick, CallbackInfo ci) {
        if (Incineration.kind(Minecraft.getInstance().getCameraEntity()) != Incineration.NONE) {
            ci.cancel();
        }
    }
}
