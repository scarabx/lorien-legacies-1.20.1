package net.scarab.lorienlegacies.flight;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.ability.Pondus;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;
import net.scarab.lorienlegacies.stamina.Stamina;
import net.scarab.lorienlegacies.stamina.StaminaRules;

/**
 * The one place that decides legacy flight: Avex and Intangibility.
 *
 * <p>Avex flies like creative flight. Double-tap jump takes off (and lands again), W moves you, jump
 * and sneak rise and sink, and touching the ground ends the flight. Sprinting while flying is superman
 * flight: the fall-flying (elytra) pose, flying where you look. Releasing W, or landing, drops you back
 * to creative-style flight or onto your feet. No fall damage while you have Avex (PlayerMixin).
 *
 * <p>Intangibility keeps you flying while you are inside blocks, and for a grace period after you leave
 * them, so you never sink through the world. It only ever turns flight on. With Avex, whichever flight
 * mode you are in carries straight through solid blocks, and Avex keeps the flight after the grace.
 *
 * <p>Mining while flying with Avex is as fast as on the ground: vanilla's five-times-slower penalty
 * for digging off the ground does not apply ({@link #minesAsOnGround}, PlayerMixin.getDestroySpeed).
 *
 * <p>When Avex is cut mid-air (exhausted, or switched off) you slow-fall until you land, exactly as
 * with Slow Falling (VanillaEffects), without the effect.
 *
 * <p>{@link #tick} runs on both sides at the start of every player tick; only the server sends ability
 * updates, the client applies the same rules itself so it never waits on the network. Superman
 * movement is {@link #travelSuperman} (PlayerMixin.travel); the pose is held by Fabric's custom elytra
 * event ({@link #holdsSupermanPose}), so vanilla's own elytra code needs no hook.
 */
public final class LegacyFlight {

    /** Superman flight: full speed along the look direction, in blocks per tick (30 blocks a second). */
    public static final double SUPERMAN_SPEED = 1.5;
    /** Superman flight: share of the gap to full speed closed each tick (smooth start and turns). */
    public static final double SUPERMAN_RESPONSE = 0.1;
    /** Ticks Intangibility keeps you flying after you leave the blocks you were inside. */
    public static final int INTANGIBLE_GRACE_TICKS = 100;

    private LegacyFlight() {
    }

    /** Per-player flight bookkeeping, kept in the player's LegacyData (never saved). */
    public static final class State {
        /** Ticks of Intangibility flight left after leaving blocks. */
        int graceTicks;
        /** This class granted the current flight, so it may take it away again. */
        boolean ownsFlight;
        /** Avex was cut mid-flight: fall slowly until landing. */
        boolean slowFall;
        /**
         * Flying at the end of the last tick. The client may already have been told "not flying" by the
         * server before its own tick sees the cut, so the cut is judged against this, not the ability.
         */
        boolean wasFlying;
    }

    /** Avex can fly right now: the player has it, has it switched on, and can use legacies. */
    public static boolean canAvex(Player player) {
        return Legacies.active(player, Ability.AVEX_FLIGHT);
    }

    /**
     * Superman flight: Avex flight while sprinting. Sprinting needs W held, so letting go of W (or
     * landing, which ends the flight) ends it. Built only from state both sides know (the legacy data,
     * the flying ability, the sprint flag), so client and server always agree.
     */
    public static boolean isSuperman(Player player) {
        return canAvex(player)
                && player.getAbilities().flying
                && player.isSprinting()
                && !player.isPassenger()
                && !player.isSpectator();
    }

    /** Fabric's custom elytra event: superman flight holds the fall-flying pose without an elytra. */
    public static boolean holdsSupermanPose(LivingEntity entity) {
        return entity instanceof Player player && isSuperman(player);
    }

    /** Flying with Avex (either mode): blocks break as fast as when standing on the ground. */
    public static boolean minesAsOnGround(Player player) {
        return canAvex(player) && player.getAbilities().flying;
    }

    public static boolean slowFalling(Player player) {
        return Legacies.data(player).flight.slowFall;
    }

    /** Called at the start of every player tick on both sides: who may fly, and who must. */
    public static void tick(Player player) {
        LegacyData data = Legacies.data(player);
        State state = data.flight;
        if (player.isSpectator() || player.isCreative()) {
            // vanilla owns flight in these game modes
            state.graceTicks = 0;
            state.ownsFlight = false;
            state.slowFall = false;
            state.wasFlying = false;
            return;
        }

        if (!Pondus.intangible(player)) {
            state.graceTicks = 0;
        } else if (isInsideBlocks(player)) {
            state.graceTicks = INTANGIBLE_GRACE_TICKS;
        } else if (state.graceTicks > 0) {
            state.graceTicks--;
        }
        boolean mustFly = state.graceTicks > 0;
        boolean mayFly = canAvex(player) || mustFly;

        Abilities abilities = player.getAbilities();
        boolean mayflyBefore = abilities.mayfly;
        boolean flyingBefore = abilities.flying;
        if (mayFly) {
            abilities.mayfly = true;
            if (mustFly) {
                abilities.flying = true; // never sink through the world while intangible
            }
            // otherwise Avex: the player chooses, by double-tapping jump
        } else if (state.ownsFlight) {
            abilities.mayfly = false;
            abilities.flying = false;
            if ((flyingBefore || state.wasFlying) && Legacies.has(player, Legacy.AVEX) && !player.onGround()) {
                state.slowFall = true;
            }
        }
        state.ownsFlight = mayFly;
        state.wasFlying = abilities.flying;
        if (state.slowFall && (player.onGround() || player.isInWater() || mayFly)) {
            state.slowFall = false;
        }

        if (isSuperman(player) && !player.isFallFlying()) {
            player.startFallFlying();
        }
        if (!player.level().isClientSide()) {
            if (mayflyBefore != abilities.mayfly || flyingBefore != abilities.flying) {
                player.onUpdateAbilities();
            }
            if (canAvex(player) && abilities.flying) {
                Stamina.drain(player, StaminaRules.AVEX_BASE_PER_TICK + StaminaRules.AVEX_PER_SPEED * (float) data.speed);
            }
        }
    }

    /**
     * One tick of superman flight in place of vanilla travel: ease the velocity toward full speed along
     * the look direction and move. No gravity and no elytra glide physics, so it flies exactly where
     * you look; with Intangibility the move ignores blocks. {@code jumping} is the player's jump input.
     */
    public static void travelSuperman(Player player, boolean jumping) {
        Vec3 velocity = player.getDeltaMovement();
        if (player.level().isClientSide()) {
            // creative flight already added its jump/sneak climb to this tick's velocity; superman
            // flight steers by looking only, so take it out again
            int climb = (jumping ? 1 : 0) - (player.isShiftKeyDown() ? 1 : 0);
            velocity = velocity.add(0.0, -climb * player.getAbilities().getFlyingSpeed() * 3.0F, 0.0);
        }
        Vec3 target = player.getLookAngle().scale(SUPERMAN_SPEED);
        velocity = velocity.add(target.subtract(velocity).scale(SUPERMAN_RESPONSE));
        player.setDeltaMovement(velocity);

        double x = player.getX();
        double y = player.getY();
        double z = player.getZ();
        player.move(MoverType.SELF, velocity);
        player.resetFallDistance(); // flight never builds up fall distance
        player.calculateEntityAnimation(false);
        player.checkMovementStatistics(player.getX() - x, player.getY() - y, player.getZ() - z);
    }

    /** Whether the player's hitbox overlaps any solid block. */
    public static boolean isInsideBlocks(Player player) {
        return player.level().getBlockCollisions(player, player.getBoundingBox()).iterator().hasNext();
    }
}
