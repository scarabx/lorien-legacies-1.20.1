package net.scarab.lorienlegacies.ability;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.flight.LegacyFlight;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;

/**
 * Legacies that work like a vanilla effect, without the effect. The mod never gives a status effect
 * (REBORN_PLAN.md); instead the few vanilla checks that ask "does this entity have effect X" are
 * redirected here (LivingEntityMixin, LightTextureMixin, FogRendererMixin, GameRendererMixin), so the
 * game behaves exactly as with the effect: same physics, same light, same numbers.
 */
public final class VanillaEffects {
    /** Crazy Overpowered Ideas' own sight effects: Noxen steps aside while either is on. */
    private static final ResourceLocation COPI_CONVERTED = new ResourceLocation("copi", "converted");
    private static final ResourceLocation COPI_UCSS_ON = new ResourceLocation("copi", "ucss_on");

    private VanillaEffects() {
    }

    /** The real effect, or a legacy that stands in for it. */
    public static boolean has(LivingEntity entity, MobEffect effect) {
        return entity.hasEffect(effect) || emulates(entity, effect);
    }

    public static boolean emulates(LivingEntity entity, MobEffect effect) {
        if (!(entity instanceof Player player)) {
            return false;
        }
        if (effect == MobEffects.NIGHT_VISION) {
            return Legacies.active(player, Ability.NOXEN_SIGHT) && !hasEffect(player, COPI_CONVERTED) && !hasEffect(player, COPI_UCSS_ON);
        }
        if (effect == MobEffects.FIRE_RESISTANCE) {
            return Legacies.has(player, Legacy.LUMEN);
        }
        if (effect == MobEffects.SLOW_FALLING) {
            return LegacyFlight.slowFalling(player);
        }
        if (effect == MobEffects.DOLPHINS_GRACE) {
            return Accelix.swimBoost(player);
        }
        return false;
    }

    private static boolean hasEffect(LivingEntity entity, ResourceLocation id) {
        return BuiltInRegistries.MOB_EFFECT.getOptional(id).map(entity::hasEffect).orElse(false);
    }
}
