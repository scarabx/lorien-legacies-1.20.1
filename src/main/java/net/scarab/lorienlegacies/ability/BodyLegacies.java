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
 * as Regeneration V while hurt), Submari (breathes underwater, LivingEntityMixin) and Glacen's
 * never-freezing. Noxen's sight is VanillaEffects (night vision, client side).
 */
public final class BodyLegacies {
    /** Regeneration V heals half a heart every 3 ticks. */
    private static final int REGENERAS_INTERVAL = 3;

    private BodyLegacies() {
    }

    public static void tick(ServerPlayer player, LegacyData data) {
        novis(player, data);
        if (Legacies.active(player, Ability.REGENERAS_HEALING) && player.getHealth() < player.getMaxHealth()
                && player.tickCount % REGENERAS_INTERVAL == 0 && Stamina.spend(player, StaminaRules.REGENERAS_PER_HEALTH)) {
            player.heal(1.0F);
        }
        if (Legacies.active(player, Ability.SUBMARI_BREATHING) && player.isUnderWater()) {
            Stamina.spend(player, StaminaRules.SUBMARI_PER_TICK);
        }
    }

    private static void novis(ServerPlayer player, LegacyData data) {
        float cost = StaminaRules.NOVIS_PER_TICK + StaminaRules.NOVIS_PER_SPEED * (float) Math.min(data.speed, 1.0);
        if (Legacies.active(player, Ability.NOVIS_INVISIBILITY) && Stamina.spend(player, cost)) {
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
