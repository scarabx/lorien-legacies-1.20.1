package net.scarab.lorienlegacies.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.renderer.LevelRenderer;
import net.scarab.lorienlegacies.client.body.OwnBody;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Your own body is drawn in the world in first person (OwnBody, piece 21): the camera counts as detached for it. */
@Mixin(LevelRenderer.class)
public abstract class BodyViewMixin {
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void lorienlegacies$begin(CallbackInfo ci) {
        OwnBody.beginLevel();
    }

    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void lorienlegacies$end(CallbackInfo ci) {
        OwnBody.endLevel();
    }

    @ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;isDetached()Z"))
    private boolean lorienlegacies$ownBody(boolean detached) {
        return detached || OwnBody.inLevel();
    }
}
