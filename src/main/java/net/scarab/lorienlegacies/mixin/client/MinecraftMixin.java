package net.scarab.lorienlegacies.mixin.client;

import net.minecraft.client.Minecraft;
import net.scarab.lorienlegacies.client.telekinesis.ClientTelekinesis;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A right click Telekinesis takes (a grab, a let-go, Deflect) is not also the game's own: no trading with the villager
 * you grab, no eating, no block placed while you let go.
 */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void lorienlegacies$telekinesisTakesIt(CallbackInfo ci) {
        if (ClientTelekinesis.takesRightClick((Minecraft) (Object) this)) {
            ci.cancel();
        }
    }
}
