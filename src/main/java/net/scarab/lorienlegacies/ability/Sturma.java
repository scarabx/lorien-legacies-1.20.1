package net.scarab.lorienlegacies.ability;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.scarab.lorienlegacies.stamina.Stamina;
import net.scarab.lorienlegacies.stamina.StaminaRules;

/** Sturma, weather. Lightning (left click on what you look at) and Weather (clear, rain, thunder, clear). */
public final class Sturma {
    private static final double LIGHTNING_RANGE = 10.0;
    private static final int RAIN_TICKS = 1200;
    private static final int THUNDER_TICKS = 3600;
    private static final int CLEAR_TICKS = 24000;

    private Sturma() {
    }

    public static void lightning(ServerPlayer player) {
        Entity target = Targeting.lookedAtEntity(player, LIGHTNING_RANGE, entity -> entity instanceof LivingEntity && entity.isAlive());
        if (target == null || !Stamina.spend(player, StaminaRules.LIGHTNING)) {
            return;
        }
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(player.level());
        if (bolt != null) {
            bolt.moveTo(target.getX(), target.getY(), target.getZ());
            bolt.setCause(player);
            player.level().addFreshEntity(bolt);
        }
    }

    /**
     * One step along clear, rain, thunder, clear: the order the old Rain, Thunder and Clear entries had
     * to be used in. Judged by the weather the world is set to, not the rain you can see (which takes a
     * few seconds to build up), so the next step works straight away.
     */
    public static void weather(ServerPlayer player) {
        if (!Stamina.spend(player, StaminaRules.WEATHER)) {
            return;
        }
        ServerLevel level = player.serverLevel();
        if (level.getLevelData().isThundering()) {
            level.setWeatherParameters(CLEAR_TICKS, 0, false, false);
        } else if (level.getLevelData().isRaining()) {
            level.setWeatherParameters(0, THUNDER_TICKS, true, true);
        } else {
            level.setWeatherParameters(0, RAIN_TICKS, true, false);
        }
    }
}
