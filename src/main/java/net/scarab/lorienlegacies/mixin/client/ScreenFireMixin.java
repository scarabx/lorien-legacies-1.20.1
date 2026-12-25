package net.scarab.lorienlegacies.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.scarab.lorienlegacies.client.fire.BodyFire;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Human Fireball: no fire across the screen, the flames on your body show instead (BodyFire). */
@Mixin(ScreenEffectRenderer.class)
public abstract class ScreenFireMixin {
    @ModifyExpressionValue(method = "renderScreenEffect", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isOnFire()Z"))
    private static boolean lorienlegacies$noScreenFire(boolean onFire) {
        return onFire && !BodyFire.hidesVanillaFire(Minecraft.getInstance().player);
    }
}
