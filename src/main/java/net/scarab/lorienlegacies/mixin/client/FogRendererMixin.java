package net.scarab.lorienlegacies.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.scarab.lorienlegacies.ability.VanillaEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Noxen brightens the fog as Night Vision does; Lumen sees through lava as Fire Resistance does. */
@Mixin(FogRenderer.class)
public abstract class FogRendererMixin {
    @WrapOperation(method = {"setupColor", "setupFog"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;hasEffect(Lnet/minecraft/world/effect/MobEffect;)Z"))
    private static boolean lorienlegacies$legacySight(LivingEntity entity, MobEffect effect, Operation<Boolean> original) {
        return original.call(entity, effect) || VanillaEffects.emulates(entity, effect);
    }
}
