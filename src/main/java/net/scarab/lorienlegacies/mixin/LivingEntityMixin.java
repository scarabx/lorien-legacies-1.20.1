package net.scarab.lorienlegacies.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.scarab.lorienlegacies.ability.BodyLegacies;
import net.scarab.lorienlegacies.ability.Pondus;
import net.scarab.lorienlegacies.ability.VanillaEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Legacies that stand in for vanilla effects in movement and damage, and the body legacies' own rules. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {

    /** Slow Falling (cut Avex flight), Dolphin's Grace (Accelix) and Fire Resistance (Lumen), without the effects. */
    @WrapOperation(method = {"travel", "aiStep", "hurt"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;hasEffect(Lnet/minecraft/world/effect/MobEffect;)Z"))
    private boolean lorienlegacies$legacyEffects(LivingEntity self, MobEffect effect, Operation<Boolean> original) {
        return original.call(self, effect) || VanillaEffects.emulates(self, effect);
    }

    @Inject(method = "canFreeze", at = @At("HEAD"), cancellable = true)
    private void lorienlegacies$glacen(CallbackInfoReturnable<Boolean> cir) {
        if (BodyLegacies.neverFreezes((LivingEntity) (Object) this)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "canBreatheUnderwater", at = @At("HEAD"), cancellable = true)
    private void lorienlegacies$submari(CallbackInfoReturnable<Boolean> cir) {
        if (BodyLegacies.breathesUnderwater((LivingEntity) (Object) this)) {
            cir.setReturnValue(true);
        }
    }

    /** An intangible player cannot be aimed at (crosshair, melee). */
    @Inject(method = "isPickable", at = @At("HEAD"), cancellable = true)
    private void lorienlegacies$intangible(CallbackInfoReturnable<Boolean> cir) {
        if (Pondus.intangible((LivingEntity) (Object) this)) {
            cir.setReturnValue(false);
        }
    }
}
