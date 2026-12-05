package net.scarab.lorienlegacies.ability;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.content.ModContent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * A fireball chars what its blast catches (piece 6; small ones too since piece 9), for good, as fire's damage is: soil turns to
 * Charred Earth, stone to Scorched Stone, logs and planks that burn to Charred Logs and Planks; plants and
 * leaves burn away, snow melts away and ice to water. Only blocks the blast can reach (with a face open to
 * the air) change, inside a ragged ball round the burst, and only where the thrower may build.
 */
public final class Scorch {
    private Scorch() {
    }

    /** Chars round {@code at} out to about {@code radius} blocks (nothing below half a block). */
    public static void around(ServerLevel level, Vec3 at, double radius, @Nullable Entity owner) {
        if (radius < 0.5) {
            return;
        }
        ServerPlayer player = owner instanceof ServerPlayer p ? p : null;
        if (player != null && !player.mayBuild()) {
            return;
        }
        List<BlockPos> burnedAway = new ArrayList<>();
        List<BlockPos> charred = new ArrayList<>();
        List<BlockState> charredTo = new ArrayList<>();
        // a natural, ragged edge: the reach wanders with the direction round the burst (three waves at random
        // phases, between 60 and 100 % of the radius), and a little from block to block
        double wave2 = level.random.nextDouble() * Mth.TWO_PI;
        double wave3 = level.random.nextDouble() * Mth.TWO_PI;
        double wave5 = level.random.nextDouble() * Mth.TWO_PI;
        int r = Mth.ceil(radius);
        BlockPos centre = BlockPos.containing(at);
        for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-r, -r, -r), centre.offset(r, r, r))) {
            Vec3 off = Vec3.atCenterOf(pos).subtract(at);
            double angle = Math.atan2(off.z, off.x);
            double reach = radius * (0.8 + 0.09 * Math.sin(2.0 * angle + wave2) + 0.07 * Math.sin(3.0 * angle + wave3)
                    + 0.04 * Math.sin(5.0 * angle + wave5) + 0.05 * (level.random.nextDouble() - 0.5));
            if (off.lengthSqr() > reach * reach) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            BlockState after = burned(level, state);
            if (after == null || (player != null && !level.mayInteract(player, pos))) {
                continue;
            }
            if (after.isAir() || after.is(Blocks.WATER)) {
                burnedAway.add(pos.immutable());
            } else if (exposed(level, pos)) {
                charred.add(pos.immutable());
                charredTo.add(after);
            }
        }
        // plants first, so the ground under them never breaks them off (and drops them) as it chars
        for (BlockPos pos : burnedAway) {
            BlockState after = burned(level, level.getBlockState(pos));
            if (after != null) {
                level.setBlock(pos, after, Block.UPDATE_ALL);
            }
        }
        for (int i = 0; i < charred.size(); i++) {
            level.setBlock(charred.get(i), charredTo.get(i), Block.UPDATE_ALL);
        }
    }

    /** What fire leaves of this block, or null to leave it as it is. */
    @Nullable
    static BlockState burned(ServerLevel level, BlockState state) {
        if (state.is(Blocks.ICE)) {
            return level.dimensionType().ultraWarm() ? Blocks.AIR.defaultBlockState() : Blocks.WATER.defaultBlockState();
        }
        if (!state.getFluidState().isEmpty()) {
            return null;                                       // wet: water, and anything waterlogged
        }
        if (state.is(BlockTags.LEAVES) || state.is(BlockTags.FLOWERS) || state.is(BlockTags.SAPLINGS) || state.is(BlockTags.CROPS)
                || state.is(BlockTags.REPLACEABLE_BY_TREES) || state.is(Blocks.SNOW)) {
            return Blocks.AIR.defaultBlockState();
        }
        if (state.is(BlockTags.DIRT) || state.is(Blocks.DIRT_PATH) || state.is(Blocks.FARMLAND)) {
            return ModContent.CHARRED_EARTH.defaultBlockState();
        }
        if (state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(Blocks.COBBLESTONE) || state.is(Blocks.MOSSY_COBBLESTONE)) {
            return ModContent.SCORCHED_STONE.defaultBlockState();
        }
        if (state.is(BlockTags.LOGS_THAT_BURN)) {
            BlockState log = ModContent.CHARRED_LOG.defaultBlockState();
            return state.hasProperty(RotatedPillarBlock.AXIS) ? log.setValue(RotatedPillarBlock.AXIS, state.getValue(RotatedPillarBlock.AXIS)) : log;
        }
        if (state.is(BlockTags.PLANKS) && state.ignitedByLava()) {      // not crimson or warped
            return ModContent.CHARRED_PLANKS.defaultBlockState();
        }
        return null;
    }

    /** True when the fire can reach it: some face of it is open (its neighbour there is not a full block). */
    private static boolean exposed(ServerLevel level, BlockPos pos) {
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
