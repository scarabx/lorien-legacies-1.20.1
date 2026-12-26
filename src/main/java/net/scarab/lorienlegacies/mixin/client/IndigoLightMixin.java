package net.scarab.lorienlegacies.mixin.client;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.scarab.lorienlegacies.client.light.FireLight;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Blocks near Lumen's fire are lit by it in Fabric API's own block renderer too (piece 24, FireLight). Indigo, which comes
 * with Fabric API, builds every solid block of the world itself by default ("always-tesselate-blocks") and reads the
 * light with its own copy of the game's light function, so {@link LevelRendererLightMixin} alone lights only water,
 * particles and block entities. Optional: without Indigo (another renderer in its place) this does nothing.
 */
@Pseudo
@Mixin(targets = "net.fabricmc.fabric.impl.client.indigo.renderer.aocalc.AoCalculator", remap = false)
public abstract class IndigoLightMixin {
    @Inject(method = "getLightmapCoordinates", at = @At("RETURN"), cancellable = true, require = 0)
    private static void lorienlegacies$fireLight(BlockAndTintGetter level, BlockState state, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(FireLight.lit(cir.getReturnValueI(), pos));
    }
}
