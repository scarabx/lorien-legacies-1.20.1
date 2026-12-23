package net.scarab.lorienlegacies.bestowal;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Ocelot;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.Stray;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.legacy.Legacy;

/**
 * Ximic learns by watching (REBORN_PLAN.md, piece 12). In the books a Ximic Garde copies the legacies he
 * observes in others; here creatures stand in for the Garde, each showing one legacy's power. A power used at
 * you (or, for the peaceful ones, close by and in sight) is a sighting; {@link #SIGHTINGS_TO_LEARN} sightings
 * of a legacy teach it. Only with Ximic, only legacies you do not have. Watching other players is planned for
 * later, maybe. Server side only.
 */
public final class Watching {
    /** Sightings of one legacy that teach it. */
    public static final int SIGHTINGS_TO_LEARN = 3;
    /** A sighting of the same legacy counts at most once a minute: three moments, not one burst. */
    public static final long SPACING_TICKS = 20L * 60;
    /** How close a creature must be. */
    static final double RANGE = 16.0;
    /** How close a creeper's blast must be. */
    static final double BLAST_RANGE = 8.0;

    private Watching() {
    }

    // ------------------------------------------------------------------ what counts as a sighting

    /** Player.hurt, before Skin or Intangibility can stop it: an attack you saw counts even if it did nothing. */
    public static void attacked(ServerPlayer player, DamageSource source) {
        Entity attacker = source.getEntity();
        if (attacker instanceof Blaze) {
            see(player, Legacy.LUMEN);
        } else if (attacker instanceof Stray) {
            see(player, Legacy.GLACEN);
        } else if (attacker instanceof Guardian || attacker instanceof Drowned drowned && drowned.isUnderWater()) {
            see(player, Legacy.SUBMARI);
        } else if (attacker instanceof Phantom) {
            see(player, Legacy.AVEX);
        } else if (attacker instanceof Vex) {
            see(player, Legacy.PONDUS);
        } else if (attacker instanceof Warden) {
            see(player, Legacy.NOXEN);
        }
    }

    /** An entity was added to a world: a blaze's fireball or a stray's arrow, shot at its target. */
    public static void spawned(Entity entity) {
        if (entity instanceof SmallFireball fireball && fireball.getOwner() instanceof Blaze blaze) {
            seenByTarget(blaze, Legacy.LUMEN);
        } else if (entity instanceof AbstractArrow arrow && arrow.getOwner() instanceof Stray stray) {
            seenByTarget(stray, Legacy.GLACEN);
        }
    }

    /** An enderman teleported (from {@code from}): its target sees it, if it was close. */
    public static void endermanTeleported(EnderMan enderman, Vec3 from) {
        if (enderman.getTarget() instanceof ServerPlayer player && player.position().distanceTo(from) <= RANGE) {
            see(player, Legacy.TELETRAS);
        }
    }

    /** A creeper explodes: a charged one shows Sturma, any other Kinetic Detonation. */
    public static void creeperExploded(Creeper creeper) {
        seenNearby(creeper, BLAST_RANGE, creeper.isPowered() ? Legacy.STURMA : Legacy.KINETIC_DETONATION, false);
    }

    /** A witch starts drinking a potion: healing, while fighting you, shows Regeneras. */
    public static void witchDrinks(Witch witch, Potion potion) {
        if (potion == Potions.HEALING || potion == Potions.STRONG_HEALING) {
            seenByTarget(witch, Legacy.REGENERAS);
        }
    }

    /** A mob starts running from something: an ocelot running from you shows Accelix. */
    public static void fleesFrom(Mob mob, LivingEntity from) {
        if (mob instanceof Ocelot && from instanceof ServerPlayer player && player.distanceTo(mob) <= RANGE) {
            see(player, Legacy.ACCELIX);
        }
    }

    /** A mob starts using an item: a wandering trader's invisibility potion shows Novis to everyone near who sees it. */
    public static void usesItem(Mob mob, ItemStack item) {
        Potion potion = PotionUtils.getPotion(item);
        if (mob instanceof WanderingTrader && (potion == Potions.INVISIBILITY || potion == Potions.LONG_INVISIBILITY)) {
            seenNearby(mob, RANGE, Legacy.NOVIS, true);
        }
    }

    private static void seenByTarget(Mob mob, Legacy legacy) {
        if (mob.getTarget() instanceof ServerPlayer player && player.distanceTo(mob) <= RANGE) {
            see(player, legacy);
        }
    }

    private static void seenNearby(Entity source, double range, Legacy legacy, boolean inSight) {
        if (!(source.level() instanceof ServerLevel level)) {
            return;
        }
        for (ServerPlayer player : level.players()) {
            if (player.distanceTo(source) <= range && (!inSight || player.hasLineOfSight(source))) {
                see(player, legacy);
            }
        }
    }

    // ------------------------------------------------------------------ learning

    /** A sighting of {@code legacy}: counts once a minute, and the third teaches it. */
    public static void see(ServerPlayer player, Legacy legacy) {
        LegacyData data = Legacies.data(player);
        if (!data.has(Legacy.XIMIC) || data.has(legacy) || !player.isAlive() || player.isSpectator()) {
            return;
        }
        long now = player.serverLevel().getGameTime();
        if (now - data.lastSighting(legacy) < SPACING_TICKS) {
            return;
        }
        int seen = data.sight(legacy, now);
        shimmer(player);
        if (seen >= SIGHTINGS_TO_LEARN) {
            data.add(legacy);
            data.forgetSightings(legacy);
            player.sendSystemMessage(Component.translatable("bestowal.lorienlegacies.learned", legacy.displayName()));
        }
    }

    /** A small white shimmer round you (Ximic's colour) and a soft chime only you hear. No counter. */
    private static void shimmer(ServerPlayer player) {
        player.serverLevel().sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.0, player.getZ(),
                12, 0.4, 0.6, 0.4, 0.02);
        player.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0F, 1.2F);
    }
}
