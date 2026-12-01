package net.scarab.lorienlegacies.effect.toggle_effects;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.AttributeContainer;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.entity.player.PlayerEntity;

/**
 * Intangibility switched on (Pondus). Passing through blocks is PondusEffect; the flight that keeps you
 * from sinking through the world, and its end when this is switched off, is LegacyFlight.
 */
public class ToggleIntangibilityEffect extends StatusEffect {

    public ToggleIntangibilityEffect(StatusEffectCategory category, int color) {
        super(category, color);
    }

    @Override
    public void onRemoved(LivingEntity entity, AttributeContainer attributes, int amplifier) {
        if (entity instanceof PlayerEntity player) {
            player.noClip = false;
        }
        super.onRemoved(entity, attributes, amplifier);
    }
}
