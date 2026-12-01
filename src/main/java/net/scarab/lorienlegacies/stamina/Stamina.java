package net.scarab.lorienlegacies.stamina;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;

/**
 * Stamina: drains only while a legacy works, comes back after a short rest, and at zero leaves you
 * exhausted (no legacies) until it is back to {@link StaminaRules#RECOVER_AT}. Server side; the client
 * sees the result through StaminaPacket.
 */
public final class Stamina {
    private Stamina() {
    }

    /**
     * Pays for a legacy's work. Returns false, and pays nothing, if the player cannot use legacies
     * now. In creative mode legacies are free, as sprinting costs no hunger there.
     */
    public static boolean spend(Player player, float amount) {
        if (player.level().isClientSide() || !Legacies.canUse(player)) {
            return false;
        }
        if (player.getAbilities().instabuild || amount <= 0.0F) {
            return true;
        }
        LegacyData data = Legacies.data(player);
        data.setStamina(data.stamina() - amount);
        data.lastDrainTick = player.tickCount;
        if (data.stamina() <= 0.0F) {
            data.setExhausted(true);
        }
        return true;
    }

    /** Once a server tick, after the abilities have paid: regaining and recovering. */
    public static void tick(ServerPlayer player) {
        LegacyData data = Legacies.data(player);
        if (data.stamina() >= StaminaRules.MAX || player.tickCount - data.lastDrainTick < StaminaRules.REGEN_DELAY_TICKS) {
            return;
        }
        float rate = StaminaRules.REGEN_PER_TICK;
        boolean hurt = player.getHealth() <= player.getMaxHealth() * StaminaRules.HURT_HEALTH_SHARE;
        boolean hungry = player.getFoodData().getFoodLevel() <= StaminaRules.HUNGRY_FOOD_LEVEL;
        if (hurt || hungry) {
            rate *= StaminaRules.REGEN_TIRED_FACTOR;
        }
        data.setStamina(data.stamina() + rate);
        if (data.exhausted() && data.stamina() >= StaminaRules.RECOVER_AT) {
            data.setExhausted(false);
        }
    }
}
