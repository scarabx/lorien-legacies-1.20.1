package net.scarab.lorienlegacies.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.renderer.LevelRenderer;
import net.scarab.lorienlegacies.client.fire.BodyFire;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Human Fireball: your own body is drawn in first person while it burns (BodyFire.ownBodyView). */
@Mixin(LevelRenderer.class)
public abstract class BodyViewMixin {
    @ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;isDetached()Z"))
    private boolean lorienlegacies$ownBody(boolean detached) {
        return detached || BodyFire.ownBodyView();
    }
}
