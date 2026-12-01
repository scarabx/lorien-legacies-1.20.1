package net.scarab.lorienlegacies.mixin.client;

import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.scarab.lorienlegacies.ability.VanillaEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Noxen's night vision is always at full strength (vanilla reads it from the effect's time left). */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(method = "getNightVisionScale", at = @At("HEAD"), cancellable = true)
    private static void lorienlegacies$noxen(LivingEntity entity, float partialTick, CallbackInfoReturnable<Float> cir) {
        if (!entity.hasEffect(MobEffects.NIGHT_VISION) && VanillaEffects.emulates(entity, MobEffects.NIGHT_VISION)) {
            cir.setReturnValue(1.0F);
        }
    }
}
