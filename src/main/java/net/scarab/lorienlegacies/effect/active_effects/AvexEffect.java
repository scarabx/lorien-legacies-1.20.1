package net.scarab.lorienlegacies.effect.active_effects;

import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;

/**
 * The Avex legacy: flight. The effect is only the marker; the flight itself (double-tap jump for
 * creative-style flight, sprint for superman flight) lives in {@link net.scarab.lorienlegacies.flight.LegacyFlight},
 * which also takes the flight away again when the effect is removed.
 */
public class AvexEffect extends StatusEffect {

    public AvexEffect(StatusEffectCategory category, int color) {
        super(category, color);
    }
}
