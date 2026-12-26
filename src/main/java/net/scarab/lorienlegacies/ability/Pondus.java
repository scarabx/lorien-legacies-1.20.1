package net.scarab.lorienlegacies.ability;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.flight.LegacyFlight;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.stamina.Stamina;
import net.scarab.lorienlegacies.stamina.StaminaRules;

import java.util.List;
import java.util.UUID;

/**
 * Pondus, density. Impenetrable Skin: almost nothing hurts you, you hit as with Strength V, projectiles
 * bounce off. Intangibility: nothing but /kill and the void hurts you, you pass through blocks,
 * entities and projectiles (flight inside blocks is LegacyFlight's). With both on, Skin wins for
 * projectiles. (Telekinesis's Deflect was a one-second Skin until piece 23; it is a guard of its own now.)
 */
public final class Pondus {
    private static final UUID STRENGTH = UUID.fromString("2b9e6f3a-6c1d-4f7e-9a2b-7e8d9c0b1a02");
    /** Strength V: +3 attack damage a level, five levels. */
    private static final double STRENGTH_BONUS = 15.0;
    /** What still hurts through Impenetrable Skin (unchanged from the old mod). */
    private static final List<ResourceKey<DamageType>> THROUGH_SKIN = List.of(
            DamageTypes.FELL_OUT_OF_WORLD, DamageTypes.STARVE, DamageTypes.GENERIC_KILL, DamageTypes.MAGIC,
            DamageTypes.WITHER, DamageTypes.DRAGON_BREATH, DamageTypes.SONIC_BOOM, DamageTypes.IN_WALL,
            DamageTypes.THORNS, DamageTypes.DROWN);

    private Pondus() {
    }

    public static boolean intangible(Player player) {
        return Legacies.active(player, Ability.PONDUS_INTANGIBILITY);
    }

    public static boolean intangible(Entity entity) {
        return entity instanceof Player player && intangible(player);
    }

    /** Impenetrable Skin is on. */
    public static boolean skin(Player player) {
        return Legacies.active(player, Ability.PONDUS_SKIN);
    }

    public static boolean skin(Entity entity) {
        return entity instanceof Player player && skin(player);
    }

    /**
     * Right after vanilla decides noPhysics for the tick (Player.tick): pass through blocks. Like a
     * spectator the player is never on the ground in there (move() stops updating it under noPhysics,
     * and a stale "on ground" would end creative flight every tick and give flight ground friction).
     */
    public static void applyIntangibility(Player player) {
        if (intangible(player)) {
            player.noPhysics = true;
            player.setOnGround(false);
        }
    }

    public static void tick(ServerPlayer player, LegacyData data) {
        if (Legacies.active(player, Ability.PONDUS_SKIN)) {
            Stamina.drain(player, StaminaRules.SKIN_PER_TICK);
        }
        if (intangible(player)) {
            float factor = LegacyFlight.isInsideBlocks(player) ? StaminaRules.INTANGIBLE_IN_BLOCKS_FACTOR : 1.0F;
            Stamina.drain(player, StaminaRules.INTANGIBLE_PER_TICK * factor);
        }
        AttributeInstance attack = player.getAttribute(Attributes.ATTACK_DAMAGE);
        if (attack != null) {
            boolean strong = skin(player);
            boolean has = attack.getModifier(STRENGTH) != null;
            if (strong && !has) {
                attack.addTransientModifier(new AttributeModifier(STRENGTH, "Impenetrable Skin", STRENGTH_BONUS, AttributeModifier.Operation.ADDITION));
            } else if (!strong && has) {
                attack.removeModifier(STRENGTH);
            }
        }
    }

    /** Player.hurt, server side: true when Pondus stops this damage. */
    public static boolean blocksDamage(Player player, DamageSource source, float amount) {
        if (intangible(player)) {
            return !source.is(DamageTypes.GENERIC_KILL) && !source.is(DamageTypes.FELL_OUT_OF_WORLD);
        }
        if (skin(player) && THROUGH_SKIN.stream().noneMatch(source::is)) {
            Stamina.spend(player, StaminaRules.SKIN_PER_DAMAGE_BLOCKED * amount);
            return true;
        }
        return false;
    }

    /** Player.canBeHitByProjectile: projectiles pass straight through an intangible player without Skin. */
    public static boolean projectilesPassThrough(Player player) {
        return intangible(player) && !skin(player);
    }

    /** Projectile.onHit: bounces the projectile off a player with Skin. Returns true when it bounced. */
    public static boolean bounce(Projectile projectile, Entity target) {
        if (!skin(target) || projectile.getOwner() == target) {
            return false;
        }
        reflect(projectile, target);
        return true;
    }

    /** Turns {@code projectile} back off {@code target}, as off a hard surface, scattered a little. */
    public static void reflect(Projectile projectile, Entity target) {
        Vec3 velocity = projectile.getDeltaMovement();
        Vec3 away = projectile.position().subtract(target.position()).normalize();
        Vec3 bounced = velocity.subtract(away.scale(2.0 * velocity.dot(away)));
        RandomSource random = projectile.level().random;
        // a little scatter, so bounces do not look mechanical
        projectile.setDeltaMovement(bounced.add(
                (random.nextDouble() - 0.5) * 0.1,
                (random.nextDouble() - 0.5) * 0.1,
                (random.nextDouble() - 0.5) * 0.1));
        projectile.hurtMarked = true;
    }
}
