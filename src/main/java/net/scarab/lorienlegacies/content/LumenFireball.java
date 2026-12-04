package net.scarab.lorienlegacies.content;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.EnderDragonPart;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.ability.FireballCast;
import net.scarab.lorienlegacies.ability.Incineration;

import java.util.Optional;
import java.util.function.Consumer;

/**
 * Lumen's fireball once it has left the hand (piece 5): the mod's own fire, never vanilla's fireball.
 * It flies dead straight at a steady speed and bursts into flames on whatever it hits, or as it passes
 * close by a mob; it goes out in water, and burns itself out after a few seconds. Only the server
 * decides hits; a client moves its copy the same way and draws it, its trail and its roar (client.fire).
 * <p>
 * A ball held on the hand grows (piece 6): its size (1 normal, up to FireballCast.MAX_SIZE) widens its
 * reach and its blast, and shortens its range.
 */
public class LumenFireball extends Projectile {
    /** Blocks a tick (30 blocks a second). */
    public static final double SPEED = 1.5;
    /** How far the normal ball flies before it burns out (5 s), and a full-grown one (blocks). */
    public static final double RANGE = 150.0;
    public static final double GROWN_RANGE = 40.0;
    /** It bursts as it passes this close to a mob's body ("or near it"), times its size. */
    public static final double NEAR = 1.0;
    /** The ball's own reach: what it touches directly, times its size. */
    private static final double RADIUS = 0.2;
    private static final EntityDataAccessor<Float> SIZE = SynchedEntityData.defineId(LumenFireball.class, EntityDataSerializers.FLOAT);

    /** Set by the client: runs every client tick of every fireball (its trail). Null on a server. */
    public static Consumer<LumenFireball> clientTick;
    /** A client's copy has met a block and waits for the server to remove it: it is no longer drawn. */
    public boolean clientStopped;
    /** Set by the client: runs when a client's copy appears (it knows its thrower by then). Null on a server. */
    public static Consumer<LumenFireball> clientSpawned;
    /**
     * Client only: from its true place to where its thrower saw it leave their first-person hand. It is drawn
     * that far off at first, easing onto its path over {@link #HAND_EASE} ticks, so it leaves from the hand.
     */
    public Vec3 handOffset = Vec3.ZERO;
    private static final float HAND_EASE = 5.0F;

    public LumenFireball(EntityType<? extends LumenFireball> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    /** A fireball of {@code size} leaving {@code owner}'s hand at {@code from} with {@code velocity}. */
    public static LumenFireball thrown(Entity owner, Vec3 from, Vec3 velocity, float size) {
        LumenFireball ball = new LumenFireball(ModContent.LUMEN_FIREBALL, owner.level());
        ball.setOwner(owner);
        ball.entityData.set(SIZE, Math.max(1.0F, size));
        ball.setPos(from);
        ball.setDeltaMovement(velocity);
        ball.xo = from.x;
        ball.yo = from.y;
        ball.zo = from.z;
        return ball;
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(SIZE, 1.0F);
    }

    /** 1 for the normal ball, up to FireballCast.MAX_SIZE for one grown on the hand. */
    public float size() {
        return entityData.get(SIZE);
    }

    /** How far it flies before it burns out, in blocks: the bigger, the shorter. */
    public double range() {
        return Mth.lerp(FireballCast.growthOf(size()), RANGE, GROWN_RANGE);
    }

    /** Ticks it flies before it burns out. */
    public int life() {
        return (int) Math.round(range() / SPEED);
    }

    @Override
    public void recreateFromPacket(ClientboundAddEntityPacket packet) {
        super.recreateFromPacket(packet);
        if (clientSpawned != null) {
            clientSpawned.accept(this);
        }
    }

    /** How far off its path a client draws it at {@code age} ticks old (see {@link #handOffset}). */
    public Vec3 handOffset(float age) {
        if (handOffset == Vec3.ZERO || age >= HAND_EASE) {
            return Vec3.ZERO;
        }
        float k = 1.0F - age / HAND_EASE;
        return handOffset.scale(k * k);
    }

    /** Where a client draws it this frame. */
    public Vec3 drawPosition(float partial) {
        return getPosition(partial).add(handOffset(tickCount + partial));
    }

    @Override
    public void tick() {
        super.tick();
        Vec3 from = position();
        Vec3 move = getDeltaMovement();
        if (level() instanceof ServerLevel serverLevel) {
            if (tickCount > life()) {
                Incineration.fizzle(serverLevel, from, move, false, size());
                discard();
                return;
            }
            if (level().getFluidState(blockPosition()).is(FluidTags.WATER)) {
                Incineration.fizzle(serverLevel, from, move, true, size());
                discard();
                return;
            }
            if (fly(serverLevel, from, move)) {
                return;
            }
        } else {
            if (clientStopped) {
                return;
            }
            BlockHitResult block = level().clip(new ClipContext(from, from.add(move), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, this));
            if (block.getType() != HitResult.Type.MISS) {
                setPos(block.getLocation());
                clientStopped = true;
                return;
            }
            if (clientTick != null) {
                clientTick.accept(this);
            }
        }
        setPos(from.add(move));
    }

    /** Looks along this tick's path for what it meets first; bursts (or goes out) there. True when it ended. */
    private boolean fly(ServerLevel level, Vec3 from, Vec3 move) {
        Vec3 to = from.add(move);
        double length = Math.max(move.length(), 1.0E-6);
        double first = Double.MAX_VALUE;
        Vec3 at = null;
        Entity direct = null;
        boolean water = false;

        BlockHitResult block = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, this));
        if (block.getType() != HitResult.Type.MISS) {
            at = block.getLocation();
            first = from.distanceTo(at) / length;
            water = level.getFluidState(block.getBlockPos()).is(FluidTags.WATER);
        }

        double near = NEAR * size();
        double radius = RADIUS * size();
        AABB sweep = getBoundingBox().expandTowards(move).inflate(near + 0.5);
        for (Entity entity : level.getEntities(this, sweep, this::canTouch)) {
            AABB body = entity.getBoundingBox();
            double reach = entity instanceof Mob ? near : radius;
            Optional<Vec3> hit = body.inflate(radius).clip(from, to);
            if (hit.isEmpty()) {
                hit = body.inflate(reach).clip(from, to);
            }
            if (hit.isEmpty() && body.inflate(reach).contains(from)) {
                hit = Optional.of(from);
            }
            if (hit.isPresent() && from.distanceTo(hit.get()) / length < first) {
                at = hit.get();
                first = from.distanceTo(at) / length;
                direct = entity;
                water = false;
            }
        }
        if (at == null) {
            return false;
        }
        if (water) {
            Incineration.fizzle(level, at, move, true, size());
        } else {
            Incineration.blast(level, at, move, getOwner(), this, direct, size());
        }
        discard();
        return true;
    }

    /** What it can burst on: living things (and the dragon's parts), never its own thrower. */
    private boolean canTouch(Entity entity) {
        Entity owner = getOwner();
        return entity != owner && entity.isAlive() && entity.isPickable() && !entity.isSpectator()
                && (entity instanceof LivingEntity || entity instanceof EnderDragonPart)
                && (owner == null || !owner.isPassengerOfSameVehicle(entity));
    }

    @Override
    public boolean isOnFire() {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 160.0 * 160.0;
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Life", tickCount);
        tag.putFloat("Size", size());
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        tickCount = tag.getInt("Life");
        entityData.set(SIZE, tag.contains("Size") ? Math.max(1.0F, tag.getFloat("Size")) : 1.0F);
    }
}
