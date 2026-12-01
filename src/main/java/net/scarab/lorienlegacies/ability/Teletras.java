package net.scarab.lorienlegacies.ability;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.stamina.Stamina;
import net.scarab.lorienlegacies.stamina.StaminaRules;

/** Teletras: right click to teleport onto the block you look at; the further, the more it costs. */
public final class Teletras {
    private static final double RANGE = 10.0;

    private Teletras() {
    }

    public static void teleport(ServerPlayer player) {
        BlockHitResult hit = Targeting.lookedAtBlock(player, RANGE);
        if (hit.getType() != HitResult.Type.BLOCK) {
            return;
        }
        ServerLevel level = player.serverLevel();
        BlockPos target = hit.getBlockPos().above();
        if (!level.getBlockState(target).isAir()) {
            return;
        }
        Vec3 destination = new Vec3(target.getX() + 0.5, target.getY(), target.getZ() + 0.5);
        float cost = StaminaRules.TELEPORT_BASE + StaminaRules.TELEPORT_PER_BLOCK * (float) player.position().distanceTo(destination);
        if (!Stamina.spend(player, cost)) {
            return;
        }
        player.teleportTo(destination.x, destination.y, destination.z);
        level.playSound(null, target, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.0F);
        level.sendParticles(ParticleTypes.PORTAL, destination.x, destination.y + 0.5, destination.z, 32, 0.5, 0.5, 0.5, 0.1);
    }
}
