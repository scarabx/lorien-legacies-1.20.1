package net.scarab.lorienlegacies.stamina;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.network.Packets;

/**
 * Stamina: drains only while a legacy works, comes back after a short rest. Past zero a legacy goes on
 * and costs health (overexertion) down to a floor; there, or at zero without overexertion, you are
 * exhausted (every ability paused, still chosen) until it is full again ({@link StaminaRules#RECOVER_AT}). The numbers a pack maker
 * may tune are in StaminaSettings. Server side; the client sees the result through StaminaPacket.
 */
public final class Stamina {
    private Stamina() {
    }

    /**
     * Stamina use: pays what an ability costs each time it is used (scaled by the use setting). Returns
     * false, and pays nothing, if the player cannot use legacies now. In creative mode legacies are free,
     * as sprinting costs no hunger there. Past an empty bar the rest is paid in health (overexertion).
     */
    public static boolean spend(Player player, float amount) {
        return pay(player, amount * StaminaSettings.get().useMultiplier(), true);
    }

    /** Stamina loss: what an ability drains while it works, each tick (scaled by the loss setting). As spend. */
    public static boolean drain(Player player, float perTick) {
        return pay(player, perTick * StaminaSettings.get().lossMultiplier(), true);
    }

    /**
     * Regeneras: a use, but never paid in health (it would heal you with your own health). With
     * overexertion on, it heals only while the bar can pay and otherwise just stops, without exhausting
     * you: it heals the moment overexertion takes health, and exhausting you there would end overexertion
     * at once (found in the user's playtest, 5 Dec 2026). With overexertion off, an empty bar exhausts you,
     * as before.
     */
    public static boolean spendForHealing(Player player, float amount) {
        float cost = amount * StaminaSettings.get().useMultiplier();
        if (StaminaSettings.get().overexertion() && !player.getAbilities().instabuild && !player.level().isClientSide()
                && Legacies.data(player).stamina() <= cost) {
            return false;
        }
        return pay(player, cost, false);
    }

    private static boolean pay(Player player, float amount, boolean mayOverexert) {
        if (player.level().isClientSide() || !Legacies.canUse(player)) {
            return false;
        }
        if (player.getAbilities().instabuild || amount <= 0.0F) {
            return true;
        }
        LegacyData data = Legacies.data(player);
        data.lastDrainTick = player.tickCount;
        float left = data.stamina() - amount;
        data.setStamina(left);
        if (left > 0.0F) {
            return true;
        }
        // the bar is empty: what it could not pay comes out of your health, down to the floor; the
        // payment that reaches the floor still goes through, then every legacy stops
        if (!mayOverexert || !overexert(player, -left)) {
            data.setExhausted(true);
        }
        return true;
    }

    /**
     * Overexertion: pays {@code owed} stamina in health (a cost, not a hit: no flash, knockback or sound,
     * and armour and absorption hearts do not take it). False when the floor is reached, or overexertion
     * is off: the player is then exhausted.
     */
    private static boolean overexert(Player player, float owed) {
        StaminaSettings settings = StaminaSettings.get();
        if (!settings.overexertion()) {
            return false;
        }
        float cost = owed / settings.staminaPerHeart() * 2.0F;
        float health = player.getHealth();
        if (health - cost > settings.floorHealth()) {
            feel(player);
            player.setHealth(health - cost);
            return true;
        }
        if (health > settings.floorHealth()) {
            feel(player);
            player.setHealth(settings.floorHealth());
        }
        return false;
    }

    /**
     * How a health payment feels (the user, 28 Dec 2026): Minecraft's normal damage shake, as from burning, once every
     * half second while overexertion takes health ({@link #SHAKE_GAP}); the payments in between lower the hearts
     * quietly. Paid every tick while flying, a shake started on every payment, so the camera never finished one ("You
     * jitter and shake and get like stuck in it"); none at all left no feedback ("just normal Minecraft damage shake
     * ... during overexertion"). The client is told before the health it is about to hear, and quiets only that one.
     */
    private static void feel(Player player) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        LegacyData data = Legacies.data(player);
        if (player.tickCount - data.lastOverexertShake >= SHAKE_GAP) {
            data.lastOverexertShake = player.tickCount;
            return;
        }
        ServerPlayNetworking.send(serverPlayer, new Packets.Overexerted());
    }

    /** Overexertion shakes the screen at most this often (ticks): half a second, as damage that keeps coming. */
    public static final int SHAKE_GAP = 10;

    /** Once a server tick, after the abilities have paid: regaining and recovering. */
    public static void tick(ServerPlayer player) {
        LegacyData data = Legacies.data(player);
        StaminaSettings settings = StaminaSettings.get();
        if (data.exhausted() && data.stamina() >= StaminaRules.RECOVER_AT) {
            data.setExhausted(false);
        }
        if (data.stamina() >= StaminaRules.MAX || player.tickCount - data.lastDrainTick < settings.returnDelayTicks()) {
            return;
        }
        float rate = settings.returnPerTick();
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
