package net.scarab.lorienlegacies.ability;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.stamina.Stamina;
import net.scarab.lorienlegacies.stamina.StaminaRules;

import java.util.List;
import java.util.function.Function;

/**
 * Telekinesis. Push and Pull (right click: every mob and item around you), Move (while on: the nearest
 * one floats in front of you and follows your look), Deflect (right click: a one-second Impenetrable
 * Skin, see Pondus). Heavier things cost more stamina.
 */
public final class Telekinesis {
    private static final double RANGE = 6.0;
    private static final double FORCE = 1.5;
    private static final double MOVE_REACH = 6.0;
    private static final double MOVE_GRIP = 4.0;
    private static final double MOVE_GRIP_MIN = 2.0;
    private static final int DEFLECT_TICKS = 20;

    private Telekinesis() {
    }

    private static boolean movable(Entity entity) {
        return entity instanceof LivingEntity || entity instanceof ItemEntity;
    }

    public static void push(ServerPlayer player) {
        Vec3 look = player.getViewVector(1.0F);
        fling(player, target -> look);
    }

    public static void pull(ServerPlayer player) {
        fling(player, target -> player.position().subtract(target.position()).normalize());
    }

    private static void fling(ServerPlayer player, Function<Entity, Vec3> direction) {
        List<Entity> targets = player.level().getEntities(player, player.getBoundingBox().inflate(RANGE), Telekinesis::movable);
        if (targets.isEmpty()) {
            return;
        }
        float mass = Math.min(StaminaRules.PUSH_PULL_MAX_MASS, (float) targets.stream().mapToDouble(Targeting::mass).sum());
        if (!Stamina.spend(player, StaminaRules.PUSH_PULL_BASE + StaminaRules.PUSH_PULL_PER_MASS * mass)) {
            return;
        }
        for (Entity target : targets) {
            Vec3 push = direction.apply(target).scale(FORCE);
            target.push(push.x, push.y, push.z);
            target.hurtMarked = true;
        }
    }

    public static void deflect(ServerPlayer player) {
        if (Legacies.active(player, Ability.PONDUS_SKIN) || Legacies.active(player, Ability.PONDUS_INTANGIBILITY)) {
            return; // already protected
        }
        if (Stamina.spend(player, StaminaRules.DEFLECT)) {
            Legacies.data(player).deflectTicks = DEFLECT_TICKS;
        }
    }

    /** Move: holds the nearest mob or item in front of you, gravity off, until you let go. */
    public static void tick(ServerPlayer player, LegacyData data) {
        Entity held = Legacies.active(player, Ability.TELEKINESIS_MOVE) ? nearest(player) : null;
        if (held == null || data.movedEntity == null || !data.movedEntity.equals(held.getUUID())) {
            release(player, data);
        }
        if (held == null || !Stamina.spend(player, StaminaRules.MOVE_BASE_PER_TICK + StaminaRules.MOVE_PER_MASS_PER_TICK * Targeting.mass(held))) {
            return;
        }
        Vec3 eye = player.getEyePosition();
        // looking down brings it closer, looking up pushes it further away
        double grip = Math.max(MOVE_GRIP_MIN, Math.min(MOVE_REACH, MOVE_GRIP - player.getXRot() / 90.0 * 2.0));
        Vec3 goal = eye.add(player.getViewVector(1.0F).normalize().scale(grip));
        goal = new Vec3(goal.x, Math.max(goal.y, Math.floor(player.getY())), goal.z);
        Vec3 step = goal.subtract(held.position()).scale(0.4);
        held.setDeltaMovement(Vec3.ZERO);
        held.teleportTo(held.getX() + step.x, held.getY() + step.y, held.getZ() + step.z);
        held.setNoGravity(true);
        data.movedEntity = held.getUUID();
    }

    private static Entity nearest(ServerPlayer player) {
        Vec3 eye = player.getEyePosition();
        Entity best = null;
        double bestDistance = MOVE_REACH;
        for (Entity entity : player.level().getEntities(player, player.getBoundingBox().inflate(MOVE_REACH), Telekinesis::movable)) {
            double distance = eye.distanceTo(entity.position());
            if (distance < bestDistance) {
                best = entity;
                bestDistance = distance;
            }
        }
        return best;
    }

    /** Gives back gravity to whatever Move was holding. */
    private static void release(ServerPlayer player, LegacyData data) {
        if (data.movedEntity != null) {
            Entity previous = player.serverLevel().getEntity(data.movedEntity);
            if (previous != null) {
                previous.setNoGravity(false);
            }
            data.movedEntity = null;
        }
    }
}
