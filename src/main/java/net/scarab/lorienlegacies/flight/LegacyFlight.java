package net.scarab.lorienlegacies.flight;

import net.minecraft.entity.MovementType;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerAbilities;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;

import static net.scarab.lorienlegacies.effect.ModEffects.*;

/**
 * The one place that decides legacy flight: Avex and Intangibility.
 *
 * <p>Avex flies like creative flight. Double-tap jump takes off (and lands again), W moves you, jump
 * and sneak rise and sink, and touching the ground ends the flight. Sprinting while flying is superman
 * flight: the fall-flying (elytra) pose, flying where you look. Releasing W, or landing, drops you back
 * to creative-style flight or onto your feet.
 *
 * <p>Intangibility keeps you flying while you are inside blocks, and for a grace period after you leave
 * them, so you never sink through the world. It only ever turns flight on. With Avex, whichever flight
 * mode you are in carries straight through solid blocks, and Avex keeps the flight after the grace
 * period runs out.
 *
 * <p>{@link #tick} runs on both sides at the start of every player tick (only the server sends ability
 * updates, the client applies the same rules itself so it never waits on the network). Superman
 * movement is {@link #travelSuperman}, the pose is kept by the fall-flying hook in LivingEntityMixin.
 */
public final class LegacyFlight {

    /** Superman flight: full speed along the look direction, in blocks per tick (30 blocks a second). */
    public static final double SUPERMAN_SPEED = 1.5;
    /** Superman flight: share of the gap to full speed closed each tick (smooth start and turns). */
    public static final double SUPERMAN_RESPONSE = 0.1;
    /** Ticks Intangibility keeps you flying after you leave the blocks you were inside. */
    public static final int INTANGIBLE_GRACE_TICKS = 100;
    /** Slow falling given when Avex is cut mid-flight (Tired, inhibitor), until you land. */
    private static final int CUT_FLIGHT_SLOW_FALL_TICKS = 20 * 60;

    private LegacyFlight() {
    }

    /** Per-player flight bookkeeping, kept on the player itself (PlayerEntityMixin). */
    public static final class State {
        /** Ticks of Intangibility flight left after leaving blocks. */
        int graceTicks;
        /** This class granted the current flight, so it may take it away again. */
        boolean ownsFlight;
        /** This class set the fall-flying pose for superman flight. */
        boolean supermanPose;
        /** This class gave slow falling because Avex was cut mid-flight. */
        boolean cutFlightSlowFall;
    }

    public static State state(PlayerEntity player) {
        return ((LegacyFlightHolder) player).lorienlegacies$flightState();
    }

    /** Avex can fly right now: the player has it and is neither Tired nor under an inhibitor. */
    public static boolean canAvex(PlayerEntity player) {
        return player.hasStatusEffect(AVEX)
                && !player.hasStatusEffect(TIRED)
                && !player.hasStatusEffect(ACTIVE_LEGACY_INHIBITION);
    }

    /** Intangibility is switched on and usable (the same rule its damage immunity uses). */
    public static boolean isIntangible(PlayerEntity player) {
        return player.hasStatusEffect(PONDUS)
                && player.hasStatusEffect(TOGGLE_INTANGIBILITY)
                && !player.hasStatusEffect(TIRED)
                && !player.hasStatusEffect(ACTIVE_LEGACY_INHIBITION)
                && !player.hasStatusEffect(PONDUS_COOLDOWN);
    }

    /**
     * Superman flight: Avex flight while sprinting. Sprinting needs W held, so letting go of W (or
     * landing, which ends the flight) ends superman flight. Built only from state both sides know
     * (effects, the flying ability, the sprint flag), so client and server always agree.
     */
    public static boolean isSuperman(PlayerEntity player) {
        return canAvex(player)
                && player.getAbilities().flying
                && player.isSprinting()
                && !player.hasVehicle()
                && !player.isSpectator();
    }

    /** Called at the start of every player tick on both sides: who may fly, and who must. */
    public static void tick(PlayerEntity player) {
        if (player.getWorld().isClient && !player.isMainPlayer()) {
            return; // other players' abilities are not ours to manage on this client
        }
        State state = state(player);
        if (player.isSpectator() || player.isCreative()) {
            // vanilla owns flight in these game modes
            state.graceTicks = 0;
            state.ownsFlight = false;
            return;
        }

        boolean mustFly = false;
        if (isIntangible(player)) {
            if (isInsideBlocks(player)) {
                state.graceTicks = INTANGIBLE_GRACE_TICKS;
            } else if (state.graceTicks > 0) {
                state.graceTicks--;
            }
            mustFly = state.graceTicks > 0;
        } else {
            state.graceTicks = 0;
        }

        PlayerAbilities abilities = player.getAbilities();
        boolean allowedBefore = abilities.allowFlying;
        boolean flyingBefore = abilities.flying;
        boolean mayFly = canAvex(player) || mustFly;

        if (mayFly) {
            abilities.allowFlying = true;
            if (mustFly) {
                abilities.flying = true; // never sink through the world while intangible
            }
            // otherwise Avex: the player chooses, by double-tapping jump
        } else if (state.ownsFlight) {
            abilities.allowFlying = false;
            abilities.flying = false;
            if (flyingBefore && player.hasStatusEffect(AVEX) && !player.getWorld().isClient) {
                giveCutFlightSlowFall(player, state);
            }
        }
        state.ownsFlight = mayFly;

        if (!player.getWorld().isClient) {
            endCutFlightSlowFall(player, state, mayFly);
            if (allowedBefore != abilities.allowFlying || flyingBefore != abilities.flying) {
                player.sendAbilitiesUpdate();
            }
        }
    }

    /**
     * One tick of superman flight in place of vanilla travel: ease the velocity toward full speed along
     * the look direction and move. No gravity and no elytra glide physics, so it flies exactly where
     * you look; with Intangibility the move ignores blocks. {@code jumping} is the player's jump input.
     */
    public static void travelSuperman(PlayerEntity player, boolean jumping) {
        Vec3d velocity = player.getVelocity();
        if (player.getWorld().isClient) {
            // creative flight already added its jump/sneak climb to this tick's velocity; superman
            // flight steers by looking only, so take it out again
            int climb = (jumping ? 1 : 0) - (player.isSneaking() ? 1 : 0);
            velocity = velocity.add(0.0, -climb * player.getAbilities().getFlySpeed() * 3.0F, 0.0);
        }
        Vec3d target = player.getRotationVector().multiply(SUPERMAN_SPEED);
        velocity = velocity.add(target.subtract(velocity).multiply(SUPERMAN_RESPONSE));
        player.setVelocity(velocity);

        double x = player.getX();
        double y = player.getY();
        double z = player.getZ();
        player.move(MovementType.SELF, velocity);
        player.onLanding(); // flight never builds up fall distance
        player.updateLimbs(false);
        player.increaseTravelMotionStats(player.getX() - x, player.getY() - y, player.getZ() - z);
    }

    /**
     * The fall-flying hook (LivingEntity.tickFallFlying): returns true to skip vanilla, which drops the
     * pose every tick without an elytra. Superman flight holds the pose; when it ends the pose goes.
     */
    public static boolean tickSupermanPose(PlayerEntity player) {
        State state = state(player);
        if (isSuperman(player)) {
            if (!player.isFallFlying()) {
                player.startFallFlying();
            }
            state.supermanPose = true;
            return true;
        }
        if (state.supermanPose) {
            state.supermanPose = false;
            player.stopFallFlying();
        }
        return false;
    }

    /** Whether the player's hitbox overlaps any solid block. */
    public static boolean isInsideBlocks(PlayerEntity player) {
        return player.getWorld().getBlockCollisions(player, player.getBoundingBox()).iterator().hasNext();
    }

    private static void giveCutFlightSlowFall(PlayerEntity player, State state) {
        if (player.isOnGround() || player.hasStatusEffect(StatusEffects.SLOW_FALLING)) {
            return;
        }
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, CUT_FLIGHT_SLOW_FALL_TICKS, 0, false, false, false));
        state.cutFlightSlowFall = true;
    }

    /**
     * Takes our hidden slow falling away again on landing (or when flight comes back). Also clears the
     * endless hidden slow falling the old Avex and Float code could leave on a player who was mid-air
     * when this version loaded. A visible slow falling (a potion) is never touched.
     */
    private static void endCutFlightSlowFall(PlayerEntity player, State state, boolean mayFly) {
        StatusEffectInstance slowFall = player.getStatusEffect(StatusEffects.SLOW_FALLING);
        if (slowFall == null || slowFall.shouldShowIcon()) {
            state.cutFlightSlowFall = false;
            return;
        }
        boolean ours = state.cutFlightSlowFall || slowFall.getDuration() > 20 * 60 * 60 * 24;
        if (ours && (player.isOnGround() || player.isTouchingWater() || mayFly)) {
            player.removeStatusEffect(StatusEffects.SLOW_FALLING);
            state.cutFlightSlowFall = false;
        }
    }
}
