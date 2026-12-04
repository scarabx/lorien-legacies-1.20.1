package net.scarab.lorienlegacies.ability;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.scarab.lorienlegacies.content.IceballProjectile;
import net.scarab.lorienlegacies.content.Icicles;
import net.scarab.lorienlegacies.content.ModContent;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.stamina.Stamina;
import net.scarab.lorienlegacies.stamina.StaminaRules;

/**
 * Glacen, ice. Iceball (left click), Icicles and Ice Hands (on every hit), Freeze Water (while on).
 * Passive: you never freeze (LivingEntityMixin.canFreeze).
 */
public final class Glacen {
    private static final float ICICLES_DAMAGE = 20.0F;
    private static final int ICICLES_FREEZE_TICKS = 100;
    private static final int ICE_HANDS_FREEZE_TICKS = 1740;
    private static final double FREEZE_WATER_RANGE = 5.0;

    private Glacen() {
    }

    public static void iceball(ServerPlayer player) {
        if (!Stamina.spend(player, StaminaRules.ICEBALL)) {
            return;
        }
        IceballProjectile iceball = new IceballProjectile(player.level(), player);
        iceball.setItem(new ItemStack(ModContent.ICEBALL));
        iceball.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 1.5F, 1.0F);
        player.level().addFreshEntity(iceball);
    }

    public static void onAttack(ServerPlayer player, LivingEntity target) {
        if (Legacies.active(player, Ability.GLACEN_ICICLES) && Stamina.spend(player, StaminaRules.ICICLES_PER_HIT)) {
            player.level().addFreshEntity(new Icicles(player.level(), target.getX(), target.getY(), target.getZ(), player));
            target.hurt(player.damageSources().playerAttack(player), ICICLES_DAMAGE);
            Afflictions.freeze(target, ICICLES_FREEZE_TICKS);
        }
        if (Legacies.active(player, Ability.GLACEN_ICE_HANDS) && Stamina.spend(player, StaminaRules.ICE_HANDS_PER_HIT)) {
            target.setTicksFrozen(ICE_HANDS_FREEZE_TICKS);
            Afflictions.freeze(target, ICE_HANDS_FREEZE_TICKS);
        }
    }

    /** Freeze Water: the water under your feet and the water you look at turn to ice. */
    public static void tick(ServerPlayer player) {
        if (!Legacies.active(player, Ability.GLACEN_FREEZE_WATER) || !Stamina.drain(player, StaminaRules.FREEZE_WATER_PER_TICK)) {
            return;
        }
        freeze(player, player.blockPosition().below());
        BlockHitResult look = Targeting.lookedAtBlock(player, FREEZE_WATER_RANGE);
        if (look.getType() == HitResult.Type.BLOCK) {
            freeze(player, look.getBlockPos());
        }
    }

    private static void freeze(ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.serverLevel();
        if (level.getBlockState(pos).is(Blocks.WATER) && Stamina.spend(player, StaminaRules.FREEZE_WATER_PER_BLOCK)) {
            level.setBlockAndUpdate(pos, Blocks.ICE.defaultBlockState());
        }
    }
}
