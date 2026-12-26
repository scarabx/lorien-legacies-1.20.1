package net.scarab.lorienlegacies.ability;

import net.fabricmc.fabric.api.networking.v1.FabricPacket;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.boss.EnderDragonPart;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.content.ModContent;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.network.Packets;
import net.scarab.lorienlegacies.stamina.Stamina;
import net.scarab.lorienlegacies.stamina.StaminaRules;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Telekinesis (piece 23): one ability, Grab, on the right click. A right click on a thing grabs it where it is, a
 * little up off the ground; the mouse pushes it away and pulls it in (ClientTelekinesis, Packets.Steer), the scroll
 * wheel lifts and lowers it, turning and walking carry it round at its distance; pushed into a block fast, it is hurt
 * by how fast. A right click again lets go and it falls. Sneak and right click raises Deflect's guard.
 * <p>
 * Nothing about a hold is kept on the held thing: it is put back where Telekinesis left it after its own tick (its own
 * walking, flying and gravity undone) and moved on from there, every player tick (which runs after every entity's
 * tick). A held player moves on their own client, so they are sent the speed to go at instead. So a logout, a crash,
 * an unloaded chunk or a dimension change mid-hold leaves an ordinary thing behind, which falls.
 */
public final class Telekinesis {
    /** How far off a thing can be grabbed. */
    public static final double GRAB_RANGE = 20.0;
    /** The furthest it is held (from your feet to its, along the ground). */
    public static final double MAX_DISTANCE = 24.0;
    /** The nearest: this much air between you and it. */
    private static final double MIN_GAP = 1.0;
    /** Grabbed off the ground, it lifts this much. */
    private static final double LIFT_ON_GRAB = 0.6;
    /** One notch of the scroll wheel (one press of a VR grip). */
    public static final double LIFT_STEP = 0.5;
    private static final double MIN_HEIGHT = -16.0;
    private static final double MAX_HEIGHT = 24.0;
    /** Each tick it goes this share of the way to where it is wanted: quick, but no snap and no overshoot. */
    private static final double GAIN = 0.45;
    /** Its fastest, in blocks a tick (50 m/s). */
    public static final double MAX_SPEED = 2.5;
    /** The most one tick's push from the client may move where it is wanted (a sanity limit). */
    private static final double MAX_PUSH = 6.0;
    private static final double MAX_LIFT_NOTCHES = 12.0;
    /** Pushed sideways into a block faster than this (blocks a tick), it is hurt. Lifted or lowered into one, never. */
    private static final double IMPACT_SIDEWAYS = 0.2;
    /** Damage for each block a tick over the limit: a hard push (2.5) does 30, a slow one (0.4) about 2.6. */
    private static final double IMPACT_DAMAGE = 13.0;
    /** A way it moved counts as stopped by a block when the block took more than this off its step (blocks). */
    private static final double STOPPED = 0.01;
    /** Lag and a VR controller ahead of the eye: the server's own reach check allows this much more. */
    private static final double REACH_SLACK = 4.0;

    /** Deflect: the guard lasts 0.5 s; after a first hit it stops, every hit in the next 0.25 s is stopped too. */
    public static final int GUARD_TICKS = 10;
    public static final int MOMENT_TICKS = 5;
    /** A guard nothing hit: it cannot be raised again for 1 s. */
    public static final int RECOVER_TICKS = 20;
    /** A projectile Deflect stops: knocked away at this speed (blocks a tick; an arrow flies at about 3), a little up. */
    private static final double KNOCK_SPEED = 0.3;
    private static final double KNOCK_UP = 0.2;
    /** Turned this many degrees off to one side of the way it came, so it is not sent back down its own line. */
    private static final float KNOCK_TURN_MIN = 25.0F;
    private static final float KNOCK_TURN_MAX = 60.0F;

    /** Who holds each held thing; one holder each. */
    private static final Map<Entity, ServerPlayer> HOLDERS = new WeakHashMap<>();

    private Telekinesis() {
    }

    /** One player's hold. */
    public static final class Hold {
        final Entity entity;
        /** Wanted: along the ground from your feet, and above your feet. */
        double distance;
        double height;
        /** Wanted: this many degrees off the way you face. */
        float bearing;
        /** Where it was left last tick (not a player). */
        Vec3 placed;
        /** A held player: where they were, and the speed they were sent. */
        Vec3 lastPos;
        Vec3 lastStep = Vec3.ZERO;
        /** How far it really moved last tick: how fast it was going when it hits something. */
        Vec3 lastMoved = Vec3.ZERO;
        /** From the client since the last tick: blocks pushed away (negative: pulled in), notches lifted. */
        double push;
        double lift;

        Hold(Entity entity) {
            this.entity = entity;
            this.placed = entity.position();
            this.lastPos = entity.position();
        }

        public Entity entity() {
            return entity;
        }
    }

    // ================================================================== what can be grabbed

    /**
     * Everything that moves: mobs, players (PvP or not), animals, items, experience, boats and minecarts, projectiles,
     * falling blocks, lit TNT, the bosses. Not paintings and item frames (moved, they would drop off their wall), and
     * no dead body (an ash statue, a body on ice spikes).
     */
    public static boolean grabbable(Entity entity) {
        if (entity.isRemoved() || entity.isSpectator() || entity instanceof HangingEntity) {
            return false;
        }
        if (entity instanceof LivingEntity living && !living.isAlive()) {
            return false;
        }
        return entity.isPickable() || entity instanceof ItemEntity || entity instanceof ExperienceOrb || entity instanceof Projectile
                || entity instanceof FallingBlockEntity || entity instanceof PrimedTnt;
    }

    /** What is really grabbed when {@code entity} is aimed at: the dragon for any of its parts, a ridden thing with its riders. */
    public static Entity root(Entity entity) {
        Entity body = entity instanceof EnderDragonPart part ? part.parentMob : entity;
        return body.getRootVehicle();
    }

    /** Stamina a tick for holding {@code entity}: little for anything but the Wither, the Warden and the Ender Dragon. */
    public static float cost(Entity entity) {
        EntityType<?> type = entity.getType();
        if (type == EntityType.WITHER || type == EntityType.WARDEN || type == EntityType.ENDER_DRAGON) {
            return StaminaRules.GRAB_PER_TICK * (2.0F + 1.5F * Mth.sqrt(entity.getBbWidth() * entity.getBbHeight()));
        }
        return StaminaRules.GRAB_PER_TICK;
    }

    /** The player holding {@code entity}, if one is (server side). */
    @Nullable
    public static ServerPlayer holder(Entity entity) {
        return HOLDERS.get(entity);
    }

    /** Degrees off the way {@code player} faces, of {@code to} (from their feet). */
    private static float bearing(Entity player, Vec3 to) {
        return Mth.wrapDegrees((float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90.0F - player.getYRot());
    }

    private static double minDistance(Entity player, Entity entity) {
        return (player.getBbWidth() + entity.getBbWidth()) / 2.0 + MIN_GAP;
    }

    // ================================================================== the client's clicks

    /** Packets.TelekinesisUse from the client: grab what it aimed at, let go, or raise Deflect. */
    public static void use(ServerPlayer player, byte action, int entity) {
        if (!Legacies.active(player, Ability.TELEKINESIS_GRAB)) {
            return;
        }
        switch (action) {
            case Packets.TelekinesisUse.GRAB -> grab(player, player.serverLevel().getEntity(entity));
            case Packets.TelekinesisUse.RELEASE -> release(player);
            case Packets.TelekinesisUse.DEFLECT -> raiseGuard(player);
            default -> {
            }
        }
    }

    /** Packets.Steer: the mouse's push and pull, the scroll wheel's notches, since the last one. */
    public static void steer(ServerPlayer player, float push, float lift) {
        Hold hold = Legacies.data(player).hold;
        if (hold != null && Float.isFinite(push) && Float.isFinite(lift)) {
            hold.push = Mth.clamp(hold.push + push, -MAX_PUSH, MAX_PUSH);
            hold.lift = Mth.clamp(hold.lift + lift, -MAX_LIFT_NOTCHES, MAX_LIFT_NOTCHES);
        }
    }

    // ================================================================== grab and let go

    public static void grab(ServerPlayer player, @Nullable Entity aimed) {
        LegacyData data = Legacies.data(player);
        if (aimed == null) {
            return;
        }
        Entity target = root(aimed);
        if (target == player || !grabbable(target) || target.level() != player.level()
                || target.getRootVehicle() == player.getRootVehicle() || HOLDERS.get(player) == target) {
            return; // yourself, what you ride, or whoever holds you
        }
        double reach = GRAB_RANGE + target.getBbWidth() + REACH_SLACK;
        if (target.getBoundingBox().distanceToSqr(player.getEyePosition()) > reach * reach) {
            return;
        }
        if (data.hold != null) {
            release(player);
        }
        ServerPlayer other = HOLDERS.get(target);
        if (other != null) {
            release(other); // taken from them
        }
        Hold hold = new Hold(target);
        Vec3 to = target.position().subtract(player.position());
        hold.distance = Mth.clamp(to.horizontalDistance(), minDistance(player, target), MAX_DISTANCE);
        hold.bearing = bearing(player, to);
        // standing on something: the game's own flag, or ground right under it (a thing that never moved, NoAI, has no flag)
        boolean standing = target.onGround() || !target.level().noCollision(target, target.getBoundingBox().move(0.0, -0.1, 0.0));
        hold.height = Mth.clamp(target.getY() - player.getY() + (standing ? LIFT_ON_GRAB : 0.0), MIN_HEIGHT, MAX_HEIGHT);
        data.hold = hold;
        HOLDERS.put(target, player);
        if (target instanceof Mob mob) {
            mob.getNavigation().stop();
        }
        sound(target, ModContent.TELEKINESIS_GRAB, 0.9F, 1.0F);
        sendHold(player, target, target.getId());
    }

    /** Lets go of whatever {@code player} holds: it falls, keeping its speed. */
    public static void release(ServerPlayer player) {
        LegacyData data = Legacies.data(player);
        Hold hold = data.hold;
        if (hold == null) {
            return;
        }
        data.hold = null;
        HOLDERS.remove(hold.entity, player);
        if (!hold.entity.isRemoved()) {
            sound(hold.entity, ModContent.TELEKINESIS_RELEASE, 0.8F, 1.0F);
        }
        sendHold(player, hold.entity, -1);
    }

    /** Tells everyone who sees the holder or the held thing (and both, if players) who holds what; -1: let go. */
    private static void sendHold(ServerPlayer holder, Entity held, int entity) {
        Packets.Hold packet = new Packets.Hold(holder.getId(), entity);
        Set<ServerPlayer> to = new HashSet<>(PlayerLookup.tracking(holder));
        to.addAll(PlayerLookup.tracking(held));
        to.add(holder);
        if (held instanceof ServerPlayer player) {
            to.add(player);
        }
        for (ServerPlayer player : to) {
            ServerPlayNetworking.send(player, packet);
        }
    }

    /** A player has just started seeing {@code entity}: tell them if it holds something or is held (EntityTrackingEvents). */
    public static void startedSeeing(Entity entity, ServerPlayer viewer) {
        if (entity instanceof ServerPlayer holder && Legacies.data(holder).hold != null) {
            ServerPlayNetworking.send(viewer, new Packets.Hold(holder.getId(), Legacies.data(holder).hold.entity.getId()));
        }
        ServerPlayer holder = HOLDERS.get(entity);
        if (holder != null) {
            ServerPlayNetworking.send(viewer, new Packets.Hold(holder.getId(), entity.getId()));
        }
    }

    // ================================================================== every player tick

    public static void tick(ServerPlayer player, LegacyData data) {
        long now = player.level().getGameTime();
        if (data.guardUntil > 0 && now > data.guardUntil) {
            // a guard nothing hit: a moment before it can be raised again
            data.recoverUntil = data.guardUntil + RECOVER_TICKS;
            data.guardUntil = 0;
        }
        Hold hold = data.hold;
        if (hold == null) {
            return;
        }
        Entity entity = hold.entity;
        if (!Legacies.active(player, Ability.TELEKINESIS_GRAB) || !grabbable(entity) || entity.level() != player.level()
                || entity.position().subtract(player.position()).horizontalDistance() > MAX_DISTANCE + 16.0
                || !Stamina.drain(player, cost(entity))) {
            release(player);
            return;
        }
        double nearest = minDistance(player, entity);
        hold.distance = Mth.clamp(hold.distance + hold.push, nearest, MAX_DISTANCE);
        hold.height = Mth.clamp(hold.height + hold.lift * LIFT_STEP, MIN_HEIGHT, MAX_HEIGHT);
        hold.push = 0.0;
        hold.lift = 0.0;
        float yaw = (player.getYRot() + hold.bearing) * Mth.DEG_TO_RAD;
        Vec3 goal = new Vec3(player.getX() - Mth.sin(yaw) * hold.distance, player.getY() + hold.height,
                player.getZ() + Mth.cos(yaw) * hold.distance);
        if (entity instanceof ServerPlayer held) {
            carryPlayer(player, hold, held, goal);
        } else {
            carry(player, hold, entity, goal);
        }
    }

    private static Vec3 towards(Vec3 from, Vec3 goal) {
        Vec3 step = goal.subtract(from).scale(GAIN);
        double length = step.length();
        return length > MAX_SPEED ? step.scale(MAX_SPEED / length) : step;
    }

    /** Not a player: back to where it was left (its own move undone), then on towards {@code goal}, colliding. */
    private static void carry(ServerPlayer player, Hold hold, Entity entity, Vec3 goal) {
        entity.setPos(hold.placed);
        Vec3 step = towards(hold.placed, goal);
        boolean clear = clear(entity);
        entity.move(MoverType.SELF, step);
        if (clear && !clear(entity)) {
            // never into a block (the user, 26 Dec 2026: no mob pushed into a tree to suffocate). move() collides, so
            // this is only a guarantee: a thing already overlapping a block is not stopped by it, and could be pushed
            // on through
            entity.setPos(hold.placed);
        }
        Vec3 moved = entity.position().subtract(hold.placed);
        impact(player, hold, entity, step, moved, hold.lastMoved);
        hold.lastMoved = moved;
        entity.setDeltaMovement(moved); // what it flies on with when let go, and what a client predicts with
        entity.hasImpulse = true;       // sent to the clients every tick
        entity.resetFallDistance();
        hold.placed = entity.position();
    }

    /** A held player moves on their own client: they are sent the speed to go at; what they did last tick is checked. */
    private static void carryPlayer(ServerPlayer player, Hold hold, ServerPlayer held, Vec3 goal) {
        Vec3 here = held.position();
        Vec3 moved = here.subtract(hold.lastPos);
        impact(player, hold, held, hold.lastStep, moved, hold.lastMoved);
        hold.lastMoved = moved;
        Vec3 step = towards(here, goal);
        held.setDeltaMovement(step);
        held.hurtMarked = true;
        held.resetFallDistance();
        hold.lastStep = step;
        hold.lastPos = here;
    }

    /** No block (nor boat or shulker) overlaps it. */
    private static boolean clear(Entity entity) {
        return entity.level().noCollision(entity, entity.getBoundingBox().deflate(1.0E-5));
    }

    /**
     * It hit a block: pushed into it sideways, it is hurt by how fast it was going ({@code before}, last tick's real
     * move: a hard push kills, a slow one only hurts, and a thing pressed still against a block is never hurt, however
     * hard it is pushed); lifted or lowered into one it is never hurt (the user, 26 Dec 2026: lifted up under a tree "it
     * should stop and push against the tree and just stop there"). Either way it stops where it is: what is wanted is
     * set to where it is, so pushing, lifting or turning on does not store up a fling for when it comes free.
     */
    private static void impact(ServerPlayer player, Hold hold, Entity entity, Vec3 step, Vec3 moved, Vec3 before) {
        if (!entity.horizontalCollision && !entity.verticalCollision) {
            return;
        }
        // how fast it was going into the block: its speed along each way the block stopped it (sliding along a wall is no
        // hit), not how hard it is pushed (pressed still against a tree, pushed on, it would be hurt for nothing) nor how
        // much of this last step the block took (that depends on how close the step before ended)
        Vec3 lost = step.subtract(moved);
        double sideways = Math.sqrt((Math.abs(lost.x) > STOPPED ? before.x * before.x : 0.0) + (Math.abs(lost.z) > STOPPED ? before.z * before.z : 0.0));
        double over = sideways - IMPACT_SIDEWAYS;
        if (over > 0.0) {
            if (entity instanceof LivingEntity living) {
                living.hurt(slam(player), (float) (over * IMPACT_DAMAGE));
            }
            sound(entity, ModContent.TELEKINESIS_SLAM, (float) Math.min(1.2, 0.4 + over * 0.4), 1.0F);
        }
        if (entity.horizontalCollision) {
            Vec3 to = entity.position().subtract(player.position());
            hold.distance = Mth.clamp(to.horizontalDistance(), minDistance(player, entity), MAX_DISTANCE);
            hold.bearing = bearing(player, to);
        }
        if (entity.verticalCollision) {
            hold.height = Mth.clamp(entity.getY() - player.getY(), MIN_HEIGHT, MAX_HEIGHT);
        }
    }

    /** Slammed into a block by {@code player}: "experienced kinetic energy whilst trying to escape" them; a kill is theirs. */
    private static DamageSource slam(ServerPlayer player) {
        return new DamageSource(player.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DamageTypes.FLY_INTO_WALL), player);
    }

    private static void sound(Entity at, SoundEvent sound, float volume, float pitch) {
        at.level().playSound(null, at.getX(), at.getY() + at.getBbHeight() / 2.0, at.getZ(), sound, SoundSource.PLAYERS, volume,
                pitch * (0.95F + at.level().random.nextFloat() * 0.1F));
    }

    // ================================================================== Deflect

    /** Sneak and right click: the guard goes up for 0.5 s, unless it is up already or nothing hit the last one a moment ago. */
    public static void raiseGuard(ServerPlayer player) {
        LegacyData data = Legacies.data(player);
        long now = player.level().getGameTime();
        if (now <= data.guardUntil || now <= data.momentUntil || now < data.recoverUntil) {
            return;
        }
        if (!Stamina.spend(player, StaminaRules.DEFLECT)) {
            return;
        }
        data.guardUntil = now + GUARD_TICKS;
        data.recoverUntil = 0;
        sound(player, ModContent.TELEKINESIS_GUARD, 0.8F, 1.0F);
    }

    /** The guard is up, or a hit was just stopped. */
    public static boolean guarding(Entity entity) {
        if (!(entity instanceof ServerPlayer player)) {
            return false;
        }
        LegacyData data = Legacies.data(player);
        long now = player.level().getGameTime();
        return now <= data.guardUntil || now <= data.momentUntil;
    }

    /** A hit is any damage something dealt you: a blow, a projectile, an explosion, a sonic boom, thorns, a potion. */
    private static boolean isHit(DamageSource source) {
        return !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                && (source.getEntity() != null || source.getDirectEntity() != null || source.is(DamageTypeTags.IS_EXPLOSION));
    }

    /** Player.hurt, server side: true when Deflect stops this hit. */
    public static boolean deflects(ServerPlayer player, DamageSource source) {
        if (!isHit(source) || !guarding(player)) {
            return false;
        }
        Entity from = source.getDirectEntity() != null ? source.getDirectEntity() : source.getEntity();
        stopped(player, from != null ? from.position().add(0.0, from.getBbHeight() / 2.0, 0.0) : source.getSourcePosition());
        return true;
    }

    /** Projectile.onHit: a projectile Deflect stops is knocked away and falls. True when it did. */
    public static boolean deflects(Projectile projectile, Entity target) {
        if (!(target instanceof ServerPlayer player) || projectile.getOwner() == target || !guarding(player)) {
            return false;
        }
        Vec3 at = projectile.position();
        knockAway(projectile, player);
        stopped(player, at);
        return true;
    }

    /**
     * Swatted away (the user, 26 Dec 2026: "push / deflect the arrow away from you, but not all the way back to the
     * attacker ... it should get literally deflected backwards/away and fall"): its speed is gone, it is knocked off
     * away from you, turned off to one side of the way it came, with a little pop up, and drops a few blocks off. A
     * fireball or wither skull (no gravity) is knocked off the same way and drifts on away from you.
     */
    private static void knockAway(Projectile projectile, ServerPlayer player) {
        RandomSource random = projectile.level().random;
        Vec3 centre = player.position().add(0.0, player.getBbHeight() * 0.6, 0.0);
        Vec3 away = projectile.position().subtract(centre).multiply(1.0, 0.0, 1.0);
        if (away.lengthSqr() < 1.0E-4) {
            away = projectile.getDeltaMovement().multiply(-1.0, 0.0, -1.0); // dead centre: back the way it came
        }
        if (away.lengthSqr() < 1.0E-4) {
            away = player.getViewVector(1.0F).multiply(1.0, 0.0, 1.0);
        }
        float side = random.nextBoolean() ? 1.0F : -1.0F;
        float turn = side * (KNOCK_TURN_MIN + random.nextFloat() * (KNOCK_TURN_MAX - KNOCK_TURN_MIN)) * Mth.DEG_TO_RAD;
        Vec3 knocked = away.normalize().yRot(turn).scale(KNOCK_SPEED);
        projectile.setDeltaMovement(knocked.x, KNOCK_UP, knocked.z);
        if (projectile instanceof AbstractHurtingProjectile pushed) {
            // it speeds itself up along its power: that now points the way it was knocked, gently
            Vec3 power = knocked.normalize().scale(0.02);
            pushed.xPower = power.x;
            pushed.yPower = 0.0;
            pushed.zPower = power.z;
        }
        projectile.hurtMarked = true;
    }

    /** A hit was stopped: the first one opens the moment in which every hit is stopped, and the guard can go up again. */
    private static void stopped(ServerPlayer player, @Nullable Vec3 from) {
        LegacyData data = Legacies.data(player);
        long now = player.level().getGameTime();
        if (now <= data.guardUntil) {
            data.momentUntil = now + MOMENT_TICKS;
            data.guardUntil = 0;
            data.recoverUntil = 0;
        }
        sound(player, ModContent.TELEKINESIS_DEFLECTED, 1.0F, 1.0F);
        Vec3 centre = player.position().add(0.0, player.getBbHeight() * 0.6, 0.0);
        Vec3 towards = from == null ? player.getViewVector(1.0F) : from.subtract(centre);
        if (towards.lengthSqr() < 1.0E-4) {
            towards = player.getViewVector(1.0F);
        }
        Vec3 at = centre.add(towards.normalize().scale(0.7));
        send(player, new Packets.Deflected(player.getId(), (float) at.x, (float) at.y, (float) at.z));
    }

    private static void send(Entity entity, FabricPacket packet) {
        Set<ServerPlayer> to = new HashSet<>(PlayerLookup.tracking(entity));
        if (entity instanceof ServerPlayer player) {
            to.add(player);
        }
        for (ServerPlayer player : to) {
            ServerPlayNetworking.send(player, packet);
        }
    }

    /** For the autotest: Deflect's state as the server sees it. */
    public static String guardState(ServerLevel level, LegacyData data) {
        long now = level.getGameTime();
        return "guard " + (data.guardUntil - now) + " moment " + (data.momentUntil - now) + " recover " + (data.recoverUntil - now);
    }
}
