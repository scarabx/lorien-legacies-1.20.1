package net.scarab.lorienlegacies.mixin.client;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.scarab.lorienlegacies.ability.Incineration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Your own body burned to ash (Incineration) keeps to the burned body's timeline on your own client too: the game's
 * LocalPlayer.tickDeath (it overrides LivingEntity's, so LivingEntityMixin never sees it) takes your body away 20 ticks
 * after you die, before its ash has burst. It goes when the server takes it away from everyone else.
 */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
    @Inject(method = "tickDeath", at = @At("HEAD"), cancellable = true)
    private void lorienlegacies$burnedDeath(CallbackInfo ci) {
        LocalPlayer self = (LocalPlayer) (Object) this;
        if (Incineration.tickDeath(self)) {
            if (self.deathTime >= Incineration.removeTick(Incineration.kind(self)) && !self.isRemoved()) {
                self.remove(Entity.RemovalReason.KILLED);
            }
            ci.cancel();
        }
    }
}
