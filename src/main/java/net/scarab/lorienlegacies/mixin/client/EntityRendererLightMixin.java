package net.scarab.lorienlegacies.mixin.client;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.scarab.lorienlegacies.client.light.FireLight;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Mobs, players and items near Lumen's fire are lit by it (piece 24, FireLight). */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererLightMixin {
    @Inject(method = "getBlockLightLevel", at = @At("RETURN"), cancellable = true)
    private void lorienlegacies$fireLight(Entity entity, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        int fire = FireLight.at(pos);
        if (fire > cir.getReturnValueI()) {
            cir.setReturnValue(fire);
        }
    }
}
