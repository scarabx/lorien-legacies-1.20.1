package net.scarab.lorienlegacies.effect.passive_effects;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.AttributeContainer;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.scarab.lorienlegacies.effect.ModEffects;

/** While Tired no legacy works; LegacyFlight cuts Avex and Intangibility flight by itself. */
public class TiredEffect extends StatusEffect {

    public TiredEffect(StatusEffectCategory category, int color) {
        super(category, color);
    }

    @Override
    public void onRemoved(LivingEntity entity, AttributeContainer attributes, int amplifier) {

        if (entity instanceof PlayerEntity player && player.getHealth() <= 5) {
            // Apply STAMINA when Tired ends if still low on health
            player.addStatusEffect(new StatusEffectInstance(ModEffects.STAMINA, 200, 0, false, false));
        }
        super.onRemoved(entity, attributes, amplifier);
    }
}
