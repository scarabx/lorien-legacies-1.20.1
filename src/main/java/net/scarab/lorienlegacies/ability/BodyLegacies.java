package net.scarab.lorienlegacies.ability;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;
import net.scarab.lorienlegacies.stamina.Stamina;
import net.scarab.lorienlegacies.stamina.StaminaRules;

/**
 * The small legacies that change your own body: Novis (invisible while on), Regeneras (heals as fast
 * as Regeneration V while hurt), Submari (breathes underwater, LivingEntityMixin; free) and Glacen's
 * never-freezing. Noxen's sight is VanillaEffects (night vision, client side; free).
 */
public final class BodyLegacies {
    /** Regeneration V heals half a heart every 3 ticks. */
    private static final int REGENERAS_INTERVAL = 3;

    private BodyLegacies() {
    }

    public static void tick(ServerPlayer player, LegacyData data) {
        novis(player, data);
        if (Legacies.active(player, Ability.REGENERAS_HEALING) && player.getHealth() < player.getMaxHealth()
                && player.tickCount % REGENERAS_INTERVAL == 0 && Stamina.spendForHealing(player, StaminaRules.REGENERAS_PER_HEALTH)) {
            player.heal(1.0F);
        }
        // Submari's water breathing costs no stamina (LivingEntityMixin asks breathesUnderwater)
    }

    /** Invisible while on: slow to keep up standing still, faster while moving. */
    private static void novis(ServerPlayer player, LegacyData data) {
        float cost = data.speed > StaminaRules.NOVIS_MOVING_SPEED
                ? StaminaRules.NOVIS_MOVING_PER_TICK + StaminaRules.NOVIS_PER_SPEED * (float) Math.min(data.speed, 1.0)
                : StaminaRules.NOVIS_STILL_PER_TICK;
        if (Legacies.active(player, Ability.NOVIS_INVISIBILITY) && Stamina.drain(player, cost)) {
            player.setInvisible(true);
            data.novisApplied = true;
        } else if (data.novisApplied) {
            player.setInvisible(player.hasEffect(MobEffects.INVISIBILITY));
            data.novisApplied = false;
        }
    }

    /** LivingEntity.canBreatheUnderwater. */
    public static boolean breathesUnderwater(LivingEntity entity) {
        return Legacies.active(entity, Ability.SUBMARI_BREATHING);
    }

    /** LivingEntity.canFreeze: a Glacen never freezes (also while exhausted, as before). */
    public static boolean neverFreezes(LivingEntity entity) {
        return entity instanceof Player player && Legacies.has(player, Legacy.GLACEN);
    }
}
