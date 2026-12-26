package net.scarab.lorienlegacies.mixin.client;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.scarab.lorienlegacies.client.light.FireLight;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Blocks near Lumen's fire are lit by it (piece 24, FireLight): the block light every block face, liquid, block entity
 * and particle is drawn with is raised to the fire's where that is brighter. Called by the chunk mesh builders on their
 * own threads too.
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererLightMixin {
    @Inject(method = "getLightColor(Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)I",
            at = @At("RETURN"), cancellable = true)
    private static void lorienlegacies$fireLight(BlockAndTintGetter level, BlockState state, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(FireLight.lit(cir.getReturnValueI(), pos));
    }
}
