package net.scarab.lorienlegacies.mixin.client;

import net.minecraft.world.entity.Entity;
import net.scarab.lorienlegacies.client.telekinesis.ClientTelekinesis;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A thing held by Telekinesis does not fall on the client between the server's moves (an item, a held player on their
 * own client). Client side only: the server's copy is never changed, so nothing about a hold is ever saved.
 */
@Mixin(Entity.class)
public abstract class EntityClientMixin {
    @Inject(method = "isNoGravity", at = @At("HEAD"), cancellable = true)
    private void lorienlegacies$heldFloats(CallbackInfoReturnable<Boolean> cir) {
        Entity self = (Entity) (Object) this;
        if (self.level() != null && self.level().isClientSide() && ClientTelekinesis.held(self)) {
            cir.setReturnValue(true);
        }
    }
}
