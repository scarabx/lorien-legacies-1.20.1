package net.scarab.lorienlegacies.ability;

import net.fabricmc.fabric.api.tag.convention.v1.ConventionalBlockTags;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

/**
 * The burning hand smelts an ore (piece 25; the user: "only if you flaming hands on an ore block, it breaks it and
 * smelts it and results in an ingot, or whatever the smelted form is of that ore. And if it is an ore that can't be
 * smelted ... the ore just drops"): the ore breaks and what a furnace would make of it drops, with the experience a
 * furnace gives for it; an ore no furnace smelts drops as itself.
 */
public final class OreSmelting {
    private OreSmelting() {
    }

    /** An ore: the game's and every mod's that tags its ores as ores. */
    public static boolean ore(BlockState state) {
        return state.is(ConventionalBlockTags.ORES) || state.is(BlockTags.COAL_ORES) || state.is(BlockTags.IRON_ORES)
                || state.is(BlockTags.COPPER_ORES) || state.is(BlockTags.GOLD_ORES) || state.is(BlockTags.REDSTONE_ORES)
                || state.is(BlockTags.LAPIS_ORES) || state.is(BlockTags.DIAMOND_ORES) || state.is(BlockTags.EMERALD_ORES)
                || state.is(Blocks.NETHER_QUARTZ_ORE) || state.is(Blocks.ANCIENT_DEBRIS);
    }

    /** The ore at {@code pos} breaks, and what a furnace makes of it drops there. */
    public static void smelt(ServerLevel level, BlockPos pos, BlockState state, @Nullable Entity by) {
        ItemStack ore = new ItemStack(state.getBlock());
        Optional<SmeltingRecipe> recipe = recipe(level, ore);
        level.destroyBlock(pos, false, by);
        Block.popResource(level, pos, recipe.map(r -> r.getResultItem(level.registryAccess()).copy()).orElse(ore));
        recipe.ifPresent(r -> experience(level, Vec3.atCenterOf(pos), r.getExperience()));
    }

    /** What a furnace makes of {@code block}: itself when no furnace smelts it. */
    public static ItemStack made(ServerLevel level, Block block) {
        ItemStack item = new ItemStack(block);
        return recipe(level, item).map(r -> r.getResultItem(level.registryAccess()).copy()).orElse(item);
    }

    private static Optional<SmeltingRecipe> recipe(ServerLevel level, ItemStack item) {
        return item.isEmpty() ? Optional.empty()
                : level.getRecipeManager().getRecipeFor(RecipeType.SMELTING, new SimpleContainer(item), level);
    }

    /** A furnace's experience for one smelting: the whole of it, and the fraction left over by chance. */
    private static void experience(ServerLevel level, Vec3 at, float amount) {
        int whole = Mth.floor(amount);
        if (level.random.nextFloat() < Mth.frac(amount)) {
            whole++;
        }
        ExperienceOrb.award(level, at, whole);
    }
}
