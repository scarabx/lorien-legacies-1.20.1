package net.scarab.lorienlegacies.mixin.client;

import net.minecraft.world.entity.player.Inventory;
import net.scarab.lorienlegacies.client.telekinesis.ClientTelekinesis;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Holding something by Telekinesis, the scroll wheel lifts and lowers it instead of changing the hotbar slot; in VR the
 * same for the grips (Vivecraft's hotbar buttons call this too).
 */
@Mixin(Inventory.class)
public abstract class InventoryMixin {
    @Inject(method = "swapPaint", at = @At("HEAD"), cancellable = true)
    private void lorienlegacies$lift(double direction, CallbackInfo ci) {
        if (((Inventory) (Object) this).player.level().isClientSide() && ClientTelekinesis.scroll(direction)) {
            ci.cancel();
        }
    }
}
