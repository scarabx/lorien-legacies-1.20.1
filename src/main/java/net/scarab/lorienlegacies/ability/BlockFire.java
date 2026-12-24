package net.scarab.lorienlegacies.ability;

import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Clearable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.EnderDragonPart;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.content.ModContent;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.legacy.Legacy;
import net.scarab.lorienlegacies.network.Packets;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Blocks a fireball set burning (piece 14), in one world: each catches at its tick ({@link Scorch} worked out when),
 * burns for 2 to 4 seconds, then turns (chars, or crumbles into ash and is gone). While it burns, anything touching
 * it burns too. The ash of what burned away settles on what is below as a thin layer of {@link ModContent#ASH}, once
 * that has stopped burning. The clients hear of each block as it catches ({@link Packets.BlockBurns}) and draw its
 * flames, cracks and ash themselves. Kept in memory only: a block still burning when the world closes stays as it is.
 */
public final class BlockFire {
    private static final Map<ServerLevel, BlockFire> FIRES = new WeakHashMap<>();
    /** About one layer of ash settles for every this many blocks burned away. */
    private static final float ASH_CHANCE = 0.5F;
    /** Ash piles no deeper than this many layers. */
    private static final int ASH_MAX_LAYERS = 3;
    /** Ash falls at most this far to what is below. */
    private static final int ASH_FALL = 12;
    /** Ash waiting for what is below it to stop burning gives up after this long. */
    private static final int ASH_WAIT = 300;
    /** Players further than this from a block catching do not hear of it. */
    private static final double SEND_RANGE = 160.0;

    /** One block of a blast: what it was, what it turns into, when it catches and how long it burns. */
    public static final class Burn {
        final BlockPos pos;
        final BlockState state;
        final Scorch.Turn turn;
        final long catches;
        final int ticks;
        @Nullable UUID owner;
        long ends;

        public Burn(BlockPos pos, BlockState state, Scorch.Turn turn, long catches, int ticks) {
            this.pos = pos;
            this.state = state;
            this.turn = turn;
            this.catches = catches;
            this.ticks = ticks;
        }
    }

    /** Ash from a block burned away at {@code from}, falling to what is below once that has stopped burning. */
    private record Ash(BlockPos from, long until) {
    }

    private final PriorityQueue<Burn> waiting = new PriorityQueue<>((a, b) -> Long.compare(a.catches, b.catches));
    private final Set<BlockPos> waitingAt = new HashSet<>();
    private final Map<BlockPos, Burn> burning = new HashMap<>();
    private final List<Ash> ash = new ArrayList<>();

    private BlockFire() {
    }

    public static BlockFire of(ServerLevel level) {
        return FIRES.computeIfAbsent(level, l -> new BlockFire());
    }

    /** At the end of every world tick. */
    public static void tick(ServerLevel level) {
        BlockFire fire = FIRES.get(level);
        if (fire != null) {
            fire.run(level);
        }
    }

    /** Something still burns, or is still to catch or settle, in this world. */
    public static boolean busy(ServerLevel level) {
        BlockFire fire = FIRES.get(level);
        return fire != null && (!fire.waiting.isEmpty() || !fire.burning.isEmpty() || !fire.ash.isEmpty());
    }

    /** The block at {@code pos} burns now. */
    public static boolean burning(ServerLevel level, BlockPos pos) {
        BlockFire fire = FIRES.get(level);
        return fire != null && fire.burning.containsKey(pos);
    }

    void add(List<Burn> burns, @Nullable UUID owner) {
        for (Burn burn : burns) {
            if (burning.containsKey(burn.pos) || !waitingAt.add(burn.pos)) {
                continue;                                      // already burning, or already to catch
            }
            burn.owner = owner;
            waiting.add(burn);
        }
    }

    private void run(ServerLevel level) {
        long now = level.getGameTime();
        catchFire(level, now);
        if (!burning.isEmpty()) {
            touching(level);
        }
        Iterator<Burn> it = burning.values().iterator();
        while (it.hasNext()) {
            Burn burn = it.next();
            if (burn.ends <= now) {
                it.remove();
                turn(level, burn);
            }
        }
        if (!ash.isEmpty() && now % 5 == 0) {
            ash.removeIf(a -> settle(level, a, now));
        }
    }

    /** The blocks whose time has come catch (or melt), and the clients near hear of it. */
    private void catchFire(ServerLevel level, long now) {
        List<Packets.BlockBurns.Entry> caught = new ArrayList<>();
        while (!waiting.isEmpty() && waiting.peek().catches <= now) {
            Burn burn = waiting.poll();
            waitingAt.remove(burn.pos);
            if (changed(level, burn)) {
                continue;                                      // gone meanwhile (broken, burned with its other half)
            }
            if (burn.turn.fate() == Scorch.Fate.MELT) {
                level.setBlock(burn.pos, burn.turn.into(), Block.UPDATE_ALL);
                continue;
            }
            burn.ends = now + burn.ticks;
            burning.put(burn.pos, burn);
            caught.add(new Packets.BlockBurns.Entry(burn.pos, burn.ticks, burn.turn.fate() == Scorch.Fate.CHAR));
        }
        if (caught.isEmpty()) {
            return;
        }
        Packets.BlockBurns packet = new Packets.BlockBurns(caught);
        for (ServerPlayer player : PlayerLookup.around(level, Vec3.atCenterOf(caught.get(0).pos()), SEND_RANGE)) {
            ServerPlayNetworking.send(player, packet);
        }
    }

    /** A burned block turns: the ground chars; anything else crumbles into ash (a chest with what is in it). */
    private void turn(ServerLevel level, Burn burn) {
        if (changed(level, burn)) {
            return;
        }
        if (burn.turn.fate() == Scorch.Fate.CHAR) {
            level.setBlock(burn.pos, burn.turn.into(), Block.UPDATE_ALL);
            burnPopped(level, burn.pos);
            return;
        }
        Clearable.tryClear(level.getBlockEntity(burn.pos));   // what is in it (a chest's, a lectern's book) burns with it
        level.setBlock(burn.pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        burnPopped(level, burn.pos);
        if (level.random.nextFloat() < ASH_CHANCE) {
            ash.add(new Ash(burn.pos, level.getGameTime() + ASH_WAIT));
        }
    }

    /**
     * What a turned block held up (a torch on a wall, a carpet on a floor, a flower on charred ground, a door's other
     * half) pops off as it goes; what it dropped burns to ash at once instead of lying about (dropped this very tick).
     */
    private static void burnPopped(ServerLevel level, BlockPos pos) {
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1.5), e -> e.tickCount == 0 && e.isAlive())) {
            Incineration.toAsh(level, item);
        }
    }

    /**
     * The block is not there any more: broken, burned or fallen. Only another block counts; the same block in another
     * shape (a fence that lost a neighbour, stairs turned at a corner, grass whose snow melted) still burns.
     */
    private static boolean changed(ServerLevel level, Burn burn) {
        return !level.isLoaded(burn.pos) || !level.getBlockState(burn.pos).is(burn.state.getBlock());
    }

    /**
     * Ash from a block burned away settles on what is below it, once that is no longer burning or to catch.
     * True when it is done with (settled, or nowhere to settle, or waited too long).
     */
    private boolean settle(ServerLevel level, Ash a, long now) {
        BlockPos.MutableBlockPos pos = a.from().mutable();
        int fell = 0;
        while (level.getBlockState(pos).isAir()) {
            if (++fell > ASH_FALL || !level.isLoaded(pos.below())) {
                return true;
            }
            pos.move(Direction.DOWN);
        }
        BlockPos below = pos.immutable();
        if (burning.containsKey(below) || waitingAt.contains(below)) {
            return now >= a.until();                           // it lands when that has stopped burning
        }
        BlockState onto = level.getBlockState(below);
        if (onto.is(ModContent.ASH)) {
            int layers = onto.getValue(SnowLayerBlock.LAYERS);
            if (layers < ASH_MAX_LAYERS) {
                level.setBlock(below, onto.setValue(SnowLayerBlock.LAYERS, layers + 1), Block.UPDATE_ALL);
            }
            return true;
        }
        BlockPos at = below.above();
        BlockState layer = ModContent.ASH.defaultBlockState();
        if (level.getBlockState(at).isAir() && layer.canSurvive(level, at)) {
            level.setBlock(at, layer, Block.UPDATE_ALL);
        }
        return true;
    }

    /** Anything touching a burning block burns. */
    private void touching(ServerLevel level) {
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (BlockPos pos : burning.keySet()) {
            minX = Math.min(minX, pos.getX());
            minY = Math.min(minY, pos.getY());
            minZ = Math.min(minZ, pos.getZ());
            maxX = Math.max(maxX, pos.getX());
            maxY = Math.max(maxY, pos.getY());
            maxZ = Math.max(maxZ, pos.getZ());
        }
        AABB around = new AABB(minX, minY, minZ, maxX + 1, maxY + 1, maxZ + 1).inflate(1.0);
        for (Entity entity : level.getEntities((Entity) null, around, e -> e.isAlive() && !e.isSpectator())) {
            Burn burn = touched(entity);
            if (burn != null) {
                burnTouching(level, entity, burn);
            }
        }
    }

    /** The burning block the entity touches, if any (standing on it, against it, in it). */
    @Nullable
    private Burn touched(Entity entity) {
        AABB box = entity.getBoundingBox().inflate(0.05);
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ),
                BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
            Burn burn = burning.get(pos);
            if (burn != null) {
                return burn;
            }
        }
        return null;
    }

    private static void burnTouching(ServerLevel level, Entity entity, Burn burn) {
        if (entity instanceof Player player) {
            if (player.getAbilities().invulnerable || Legacies.has(player, Legacy.LUMEN)) {
                return;                                        // creative; a Lumen holder's legacy guards them from fire
            }
            Incineration.burnTouching(level, player, burn.owner, Vec3.atCenterOf(burn.pos));
            return;
        }
        if (entity instanceof ArmorStand || entity instanceof ItemEntity || entity instanceof AbstractMinecart
                || entity instanceof Boat || entity instanceof HangingEntity) {
            Incineration.toAsh(level, entity);
            return;
        }
        if (entity instanceof LivingEntity || entity instanceof EnderDragonPart) {
            Incineration.burnTouching(level, entity, burn.owner, Vec3.atCenterOf(burn.pos));
        }
    }
}
