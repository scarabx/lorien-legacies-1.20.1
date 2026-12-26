package net.scarab.lorienlegacies.content;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.EnderDragonPart;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.ability.Glacen;

import java.util.Optional;
import java.util.function.Consumer;

/**
 * One of Glacen's icicles once it has left the hand (Cryokinesis, piece 22). It flies point first, fast and nearly
 * straight, dropping a little; it pierces the first living thing it meets (an iceball's hit: Glacen.icicleHits) or
 * shatters on a block, and breaks up by itself at the end of its range. Only the server decides hits; a client moves
 * its copy the same way and draws it and its trail (client.ice).
 */
public class GlacenIcicle extends Projectile {
    /** Blocks a tick (50 blocks a second). */
    public static final double SPEED = 2.5;
    /** Taken off its upward speed each tick: it drops a little over its range. */
    private static final double GRAVITY = 0.012;
    /** It breaks up by itself after this long (about 60 blocks). */
    public static final int LIFE = 24;
    /** Its point's reach round its line: what it touches. */
    private static final double RADIUS = 0.15;

    /** Set by the client: runs every client tick of every icicle (its trail). Null on a server. */
    public static Consumer<GlacenIcicle> clientTick;
    /** Set by the client: runs when a client's copy appears (it knows its thrower by then). Null on a server. */
    public static Consumer<GlacenIcicle> clientSpawned;
    /** A client's copy has met a block and waits for the server to remove it: it is no longer drawn. */
    public boolean clientStopped;
    /**
     * Client only: from its true place to where its thrower saw it leave their first-person hand. It is drawn that far
     * off at first, easing onto its path over {@link #HAND_EASE} ticks, so it leaves from the hand.
     */
    public Vec3 handOffset = Vec3.ZERO;
    private static final float HAND_EASE = 4.0F;

    public GlacenIcicle(EntityType<? extends GlacenIcicle> type, Level level) {
        super(type, level);
    }

    /** An icicle leaving {@code owner}'s hand at {@code from} with {@code velocity}. */
    public static GlacenIcicle thrown(Entity owner, Vec3 from, Vec3 velocity) {
        GlacenIcicle icicle = new GlacenIcicle(ModContent.GLACEN_ICICLE, owner.level());
        icicle.setOwner(owner);
        icicle.setPos(from);
        icicle.setDeltaMovement(velocity);
        icicle.xo = from.x;
        icicle.yo = from.y;
        icicle.zo = from.z;
        return icicle;
    }

    @Override
    protected void defineSynchedData() {
    }

    @Override
    public void recreateFromPacket(ClientboundAddEntityPacket packet) {
        super.recreateFromPacket(packet);
        if (clientSpawned != null) {
            clientSpawned.accept(this);
        }
    }

    /** Where a client draws it this frame. */
    public Vec3 drawPosition(float partial) {
        Vec3 at = getPosition(partial);
        float age = tickCount + partial;
        if (handOffset == Vec3.ZERO || age >= HAND_EASE) {
            return at;
        }
        float k = 1.0F - age / HAND_EASE;
        return at.add(handOffset.scale(k * k));
    }

    @Override
    public void tick() {
        super.tick();
        Vec3 from = position();
        Vec3 move = getDeltaMovement();
        if (level() instanceof ServerLevel level) {
            if (tickCount > LIFE) {
                Glacen.icicleBreaks(level, this, from, move, null);
                discard();
                return;
            }
            if (fly(level, from, move)) {
                return;
            }
        } else {
            if (clientStopped) {
                return;
            }
            BlockHitResult block = level().clip(new ClipContext(from, from.add(move), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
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
        setDeltaMovement(move.x, move.y - GRAVITY, move.z);
    }

    /** Looks along this tick's path for what it meets first; pierces or shatters there. True when it ended. */
    private boolean fly(ServerLevel level, Vec3 from, Vec3 move) {
        Vec3 to = from.add(move);
        double length = Math.max(move.length(), 1.0E-6);
        double first = Double.MAX_VALUE;
        Vec3 at = null;
        Entity struck = null;
        BlockHitResult block = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        if (block.getType() != HitResult.Type.MISS) {
            at = block.getLocation();
            first = from.distanceTo(at) / length;
        }
        AABB sweep = getBoundingBox().expandTowards(move).inflate(RADIUS + 0.5);
        for (Entity entity : level.getEntities(this, sweep, this::canTouch)) {
            AABB body = entity.getBoundingBox().inflate(RADIUS);
            Optional<Vec3> hit = body.clip(from, to);
            if (hit.isEmpty() && body.contains(from)) {
                hit = Optional.of(from);
            }
            if (hit.isPresent() && from.distanceTo(hit.get()) / length < first) {
                at = hit.get();
                first = from.distanceTo(at) / length;
                struck = entity;
            }
        }
        if (at == null) {
            return false;
        }
        setPos(at);
        Glacen.icicleBreaks(level, this, at, move, struck);
        discard();
        return true;
    }

    /** What it can pierce: living things (and the dragon's parts), never its own thrower or another icicle. */
    private boolean canTouch(Entity entity) {
        Entity owner = getOwner();
        return entity != owner && entity.isAlive() && entity.isPickable() && !entity.isSpectator()
                && (entity instanceof LivingEntity || entity instanceof EnderDragonPart)
                && (owner == null || !owner.isPassengerOfSameVehicle(entity));
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 160.0 * 160.0;
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Life", tickCount);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        tickCount = tag.getInt("Life");
    }
}
