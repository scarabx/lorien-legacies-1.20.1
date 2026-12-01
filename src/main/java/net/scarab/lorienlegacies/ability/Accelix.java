package net.scarab.lorienlegacies.ability;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.stamina.Stamina;
import net.scarab.lorienlegacies.stamina.StaminaRules;

import java.util.UUID;

/**
 * Accelix, superspeed: sprinting on land is as fast as with Speed V, sprinting underwater as with
 * Dolphin's Grace (VanillaEffects). Runs on both sides so the client's own movement never waits for
 * the server.
 */
public final class Accelix {
    private static final UUID SPEED = UUID.fromString("0f6a2c1e-3b7d-4e55-8a6c-1d2e3f405a01");
    /** Speed V: +20% a level, five levels. */
    private static final double SPEED_BOOST = 1.0;

    private Accelix() {
    }

    public static void tick(Player player, double speed) {
        boolean running = Legacies.active(player, Ability.ACCELIX_SPEED) && player.isSprinting() && !player.isUnderWater();
        AttributeInstance movement = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (movement != null) {
            boolean boosted = movement.getModifier(SPEED) != null;
            if (running && !boosted) {
                movement.addTransientModifier(new AttributeModifier(SPEED, "Accelix", SPEED_BOOST, AttributeModifier.Operation.MULTIPLY_TOTAL));
            } else if (!running && boosted) {
                movement.removeModifier(SPEED);
            }
        }
        if (running || swimBoost(player)) {
            Stamina.spend(player, StaminaRules.ACCELIX_BASE_PER_TICK + StaminaRules.ACCELIX_PER_SPEED * (float) speed);
        }
    }

    /** Sprinting underwater with Accelix: swims like Dolphin's Grace. */
    public static boolean swimBoost(LivingEntity entity) {
        return Legacies.active(entity, Ability.ACCELIX_SPEED) && entity.isSprinting() && entity.isUnderWater();
    }
}
