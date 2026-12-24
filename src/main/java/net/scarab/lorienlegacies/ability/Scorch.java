package net.scarab.lorienlegacies.ability;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.content.ModContent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * A fireball's blast sets the blocks it reaches burning (piece 14; it charred them at once from piece 6): every block
 * that can be broken burns a while in the mod's own flames ({@link BlockFire}), then the natural ground chars
 * (Charred Earth, Scorched Stone) and everything else crumbles into ash and is gone; snow and ice melt as the fire
 * reaches them. What is open to the air catches first, nearest the burst first; a block that burns away sets what
 * touches it alight, so the fire goes on through walls and floors, but never past the blast's reach (a ragged ball
 * round the burst), and only where the thrower may build.
 */
public final class Scorch {
    /** Ticks from the burst until an open block catches, per block of distance from the burst. */
    static final int TICKS_PER_BLOCK = 6;
    /** Up to this many ticks more, at random, so the fire does not move as a perfect sphere. */
    static final int CATCH_JITTER = 5;
    /** A block that burns away sets what touches it alight this long after it caught, plus up to SPREAD_JITTER. */
    static final int SPREAD_TICKS = 6;
    static final int SPREAD_JITTER = 7;
    /** How long a block burns before it turns: 2 to 4 seconds. */
    public static final int BURN_MIN = 40;
    public static final int BURN_MAX = 80;

    /** What the fire does to a block. */
    public enum Fate {
        /** It burns, then crumbles into ash and is gone. */
        AWAY,
        /** The natural ground: it burns on its surface, then stays as a charred block. */
        CHAR,
        /** Snow and ice: they melt the moment the fire reaches them. */
        MELT
    }

    /** What becomes of a block: its fate, and the block it turns into. */
    public record Turn(Fate fate, BlockState into) {
    }

    private record Catch(BlockPos pos, int tick) {
    }

    private Scorch() {
    }

    /** Sets burning what the blast round {@code at} reaches, out to about {@code radius} blocks (nothing below half a block). */
    public static void around(ServerLevel level, Vec3 at, double radius, @Nullable Entity owner) {
        if (radius < 0.5) {
            return;
        }
        ServerPlayer player = owner instanceof ServerPlayer p ? p : null;
        if (player != null && !player.mayBuild()) {
            return;
        }
        // a natural, ragged edge: the reach wanders with the direction round the burst (three waves at random
        // phases, between 60 and 100 % of the radius), and a little from block to block
        double wave2 = level.random.nextDouble() * Mth.TWO_PI;
        double wave3 = level.random.nextDouble() * Mth.TWO_PI;
        double wave5 = level.random.nextDouble() * Mth.TWO_PI;
        int r = Mth.ceil(radius);
        BlockPos centre = BlockPos.containing(at);
        Map<BlockPos, Turn> reached = new HashMap<>();
        for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-r, -r, -r), centre.offset(r, r, r))) {
            Vec3 off = Vec3.atCenterOf(pos).subtract(at);
            double angle = Math.atan2(off.z, off.x);
            double reach = radius * (0.8 + 0.09 * Math.sin(2.0 * angle + wave2) + 0.07 * Math.sin(3.0 * angle + wave3)
                    + 0.04 * Math.sin(5.0 * angle + wave5) + 0.05 * (level.random.nextDouble() - 0.5));
            if (off.lengthSqr() > reach * reach) {
                continue;
            }
            Turn turn = turn(level, level.getBlockState(pos), pos);
            if (turn != null && (player == null || level.mayInteract(player, pos))) {
                reached.put(pos.immutable(), turn);
            }
        }
        if (reached.isEmpty()) {
            return;
        }
        // when each catches: the open ones by their distance from the burst, then on through what burns away
        PriorityQueue<Catch> next = new PriorityQueue<>((a, b) -> Integer.compare(a.tick(), b.tick()));
        for (BlockPos pos : reached.keySet()) {
            if (exposed(level, pos)) {
                double distance = Math.sqrt(Vec3.atCenterOf(pos).distanceToSqr(at));
                next.add(new Catch(pos, (int) Math.round(distance * TICKS_PER_BLOCK) + level.random.nextInt(CATCH_JITTER + 1)));
            }
        }
        Map<BlockPos, Integer> caught = new HashMap<>();
        while (!next.isEmpty()) {
            Catch c = next.poll();
            if (caught.containsKey(c.pos())) {
                continue;
            }
            caught.put(c.pos(), c.tick());
            if (reached.get(c.pos()).fate() == Fate.CHAR) {
                continue;                                      // the ground burns on its surface only
            }
            for (Direction direction : Direction.values()) {
                BlockPos touching = c.pos().relative(direction);
                if (reached.containsKey(touching) && !caught.containsKey(touching)) {
                    next.add(new Catch(touching, c.tick() + SPREAD_TICKS + level.random.nextInt(SPREAD_JITTER + 1)));
                }
            }
        }
        List<BlockFire.Burn> burns = new ArrayList<>();
        long now = level.getGameTime();
        for (Map.Entry<BlockPos, Integer> c : caught.entrySet()) {
            BlockPos pos = c.getKey();
            Turn turn = reached.get(pos);
            int ticks = turn.fate() == Fate.MELT ? 0 : BURN_MIN + level.random.nextInt(BURN_MAX - BURN_MIN + 1);
            burns.add(new BlockFire.Burn(pos, level.getBlockState(pos), turn, now + 1 + c.getValue(), ticks));
        }
        BlockFire.of(level).add(burns, owner == null ? null : owner.getUUID());
    }

    /** What the fire makes of this block, or null when it does not burn. */
    @Nullable
    public static Turn turn(ServerLevel level, BlockState state, BlockPos pos) {
        if (state.isAir() || !state.getFluidState().isEmpty()) {
            return null;                                       // air; water, lava and anything waterlogged
        }
        if (state.getDestroySpeed(level, pos) < 0.0F || burnedAlready(state)) {
            return null;                                       // bedrock, barriers, portals ...; already burned
        }
        if (state.is(BlockTags.ICE)) {
            return new Turn(Fate.MELT, level.dimensionType().ultraWarm() ? Blocks.AIR.defaultBlockState() : Blocks.WATER.defaultBlockState());
        }
        if (state.is(Blocks.SNOW) || state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.POWDER_SNOW)) {
            return new Turn(Fate.MELT, Blocks.AIR.defaultBlockState());
        }
        if (soil(state)) {
            return new Turn(Fate.CHAR, ModContent.CHARRED_EARTH.defaultBlockState());
        }
        if (rock(state)) {
            return new Turn(Fate.CHAR, ModContent.SCORCHED_STONE.defaultBlockState());
        }
        return new Turn(Fate.AWAY, Blocks.AIR.defaultBlockState());
    }

    /** The natural ground that chars to Charred Earth. */
    private static boolean soil(BlockState state) {
        return state.is(BlockTags.DIRT) || state.is(Blocks.DIRT_PATH) || state.is(Blocks.FARMLAND) || state.is(BlockTags.SAND)
                || state.is(Blocks.GRAVEL) || state.is(Blocks.SUSPICIOUS_GRAVEL) || state.is(Blocks.CLAY)
                || state.is(Blocks.SOUL_SAND) || state.is(Blocks.SOUL_SOIL);
    }

    /** The natural ground that chars to Scorched Stone. */
    private static boolean rock(BlockState state) {
        return state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.BASE_STONE_NETHER) || state.is(Blocks.END_STONE)
                || state.is(Blocks.SANDSTONE) || state.is(Blocks.RED_SANDSTONE) || state.is(BlockTags.TERRACOTTA)
                || state.is(Blocks.CALCITE) || state.is(Blocks.DRIPSTONE_BLOCK) || state.is(Blocks.SMOOTH_BASALT)
                || state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.OBSIDIAN) || ore(state);
    }

    private static boolean ore(BlockState state) {
        return state.is(BlockTags.COAL_ORES) || state.is(BlockTags.IRON_ORES) || state.is(BlockTags.COPPER_ORES)
                || state.is(BlockTags.GOLD_ORES) || state.is(BlockTags.REDSTONE_ORES) || state.is(BlockTags.LAPIS_ORES)
                || state.is(BlockTags.DIAMOND_ORES) || state.is(BlockTags.EMERALD_ORES) || state.is(Blocks.NETHER_QUARTZ_ORE)
                || state.is(Blocks.ANCIENT_DEBRIS);
    }

    /** Already burned: the charred blocks and ash do not catch again. */
    public static boolean burnedAlready(BlockState state) {
        return state.is(ModContent.CHARRED_EARTH) || state.is(ModContent.SCORCHED_STONE) || state.is(ModContent.CHARRED_LOG)
                || state.is(ModContent.CHARRED_PLANKS) || state.is(ModContent.ASH);
    }

    /** True when the fire can reach it: some face of it is open (its neighbour there is not a full block). */
    static boolean exposed(ServerLevel level, BlockPos pos) {
        BlockPos.MutableBlockPos next = new BlockPos.MutableBlockPos();
        for (Direction direction : Direction.values()) {
            next.setWithOffset(pos, direction);
            if (!level.getBlockState(next).isCollisionShapeFullBlock(level, next)) {
                return true;
            }
        }
        return false;
    }
}
