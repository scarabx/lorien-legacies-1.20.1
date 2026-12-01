package net.scarab.lorienlegacies.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.effect.MobEffect;
import net.scarab.lorienlegacies.ability.VanillaEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Noxen lights the world as Night Vision does. */
@Mixin(LightTexture.class)
public abstract class LightTextureMixin {
    @WrapOperation(method = "updateLightTexture", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;hasEffect(Lnet/minecraft/world/effect/MobEffect;)Z"))
    private boolean lorienlegacies$noxen(LocalPlayer player, MobEffect effect, Operation<Boolean> original) {
        return original.call(player, effect) || VanillaEffects.emulates(player, effect);
    }
}
