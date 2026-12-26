package net.scarab.lorienlegacies.mixin.client;

import com.llamalad7.mixinextras.sugar.Local;
import net.scarab.lorienlegacies.client.light.FireLight;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Blocks near Lumen's fire are lit by it with Sodium too (piece 24, FireLight). Sodium (0.5, the last for 1.20.1) builds
 * the world's blocks and liquids itself and reads each block's light straight from the world in
 * {@code LightDataAccess.compute(x, y, z)}, never through the game's light function, so neither
 * {@link LevelRendererLightMixin} nor {@link IndigoLightMixin} reaches it. The block light it packs is raised to the
 * fire's there where that is brighter. Optional: without Sodium this does nothing.
 */
@Pseudo
@Mixin(targets = "me.jellysquid.mods.sodium.client.model.light.data.LightDataAccess", remap = false)
public abstract class SodiumLightMixin {
    @ModifyArg(method = "compute", require = 0,
            at = @At(value = "INVOKE", target = "Lme/jellysquid/mods/sodium/client/model/light/data/LightDataAccess;packBL(I)I"))
    private int lorienlegacies$fireLight(int blockLight, @Local(argsOnly = true, ordinal = 0) int x,
                                         @Local(argsOnly = true, ordinal = 1) int y, @Local(argsOnly = true, ordinal = 2) int z) {
        return Math.max(blockLight, FireLight.at(x, y, z));
    }
}
