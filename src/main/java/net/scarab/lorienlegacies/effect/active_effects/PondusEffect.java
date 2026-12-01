package net.scarab.lorienlegacies.effect.active_effects;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.AttributeContainer;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.scarab.lorienlegacies.effect.ModEffects;
import net.scarab.lorienlegacies.flight.LegacyFlight;

import static net.scarab.lorienlegacies.effect.ModEffects.*;

public class PondusEffect extends StatusEffect {

    public PondusEffect(StatusEffectCategory category, int color) {
        super(category, color);
    }

    @Override
    public void applyUpdateEffect(LivingEntity entity, int amplifier) {

        if (entity instanceof PlayerEntity player) {

            // Intangibility: pass through blocks. Flight inside blocks is LegacyFlight's job.
            if (LegacyFlight.isIntangible(player)) {
                applyIntangibility(player);
            }
        }
        if (entity instanceof PlayerEntity player) {
            if (player.hasStatusEffect(ModEffects.TOGGLE_IMPENETRABLE_SKIN) && !player.hasStatusEffect(ModEffects.TIRED) && !player.hasStatusEffect(ACTIVE_LEGACY_INHIBITION) && !player.hasStatusEffect(PONDUS_COOLDOWN)) {
                    player.addStatusEffect(new StatusEffectInstance(StatusEffects.STRENGTH, Integer.MAX_VALUE, 4, false, false, false));
            } else {
                player.removeStatusEffect(StatusEffects.STRENGTH);
            }
        }
    }

    @Override
    public boolean canApplyUpdateEffect(int duration, int amplifier) {
        return true;
    }

    /**
     * Pass through blocks this tick. Like vanilla spectators the player is never on the ground while
     * passing through (move() stops updating it under noClip, and a stale "on ground" would end creative
     * flight every tick and give flight ground friction). Keeping the player flying inside blocks, so
     * they do not sink through the world, is {@link LegacyFlight#tick}.
     */
    public static void applyIntangibility(PlayerEntity player) {
        player.noClip = true;
        player.setOnGround(false);
    }

    @Override
    public void onRemoved(LivingEntity entity, AttributeContainer attributes, int amplifier) {

        if (entity instanceof PlayerEntity player) {
            if (player.hasStatusEffect(PONDUS_COOLDOWN)) {
                player.removeStatusEffect(PONDUS_COOLDOWN);
            }
            if (player.hasStatusEffect(PONDUS_STAMINA)) {
                player.removeStatusEffect(PONDUS_STAMINA);
            }
        }
        super.onRemoved(entity, attributes, amplifier);
    }
}
