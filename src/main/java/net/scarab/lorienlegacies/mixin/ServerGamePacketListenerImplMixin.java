package net.scarab.lorienlegacies.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.scarab.lorienlegacies.ability.Telekinesis;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A player held up by Telekinesis (piece 23) is not flying: on a server without allow-flight the game would kick them
 * ("Flying is not enabled") after 4 seconds in the air, and the same for a held boat or minecart someone sits in.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerImplMixin {
    @Shadow
    public ServerPlayer player;
    @Shadow
    private int aboveGroundTickCount;
    @Shadow
    private int aboveGroundVehicleTickCount;

    @Inject(method = "tick", at = @At("HEAD"))
    private void lorienlegacies$heldIsNotFlying(CallbackInfo ci) {
        if (Telekinesis.holder(player) != null) {
            aboveGroundTickCount = 0;
        }
        if (player.getRootVehicle() != player && Telekinesis.holder(player.getRootVehicle()) != null) {
            aboveGroundVehicleTickCount = 0;
        }
    }
}
