package net.scarab.lorienlegacies.autotest;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.legacy.Legacy;

import static net.scarab.lorienlegacies.autotest.LorienAutotest.*;

/** Flying with Avex mines at ground speed; off the ground without Avex flight keeps vanilla's 5x penalty. */
final class AvexMiningScenario {
    private AvexMiningScenario() {
    }

    static void build() {
        step("avexmining: give Avex", 5, mc -> server(mc, (level, player) -> {
            buildRange(level, player, 20);
            Legacies.data(player).add(Legacy.AVEX);
        }));
        step("avexmining: compare dig speeds", 20, mc -> server(mc, (level, player) -> {
            BlockState stone = Blocks.STONE.defaultBlockState();
            player.setOnGround(true);
            player.getAbilities().flying = false;
            float ground = player.getDestroySpeed(stone);
            player.setOnGround(false);
            float falling = player.getDestroySpeed(stone);
            player.getAbilities().flying = true;
            float flying = player.getDestroySpeed(stone);
            player.getAbilities().flying = false;
            player.setOnGround(true);
            check("avexmining: off the ground, not flying, is 5x slower (" + fmt(ground) + " vs " + fmt(falling) + ")",
                    Math.abs(falling - ground / 5.0F) < 1.0E-4F);
            check("avexmining: flying with Avex mines at ground speed (" + fmt(flying) + ")",
                    Math.abs(flying - ground) < 1.0E-4F);
            Legacies.data(player).remove(Legacy.AVEX);
            player.setOnGround(false);
            player.getAbilities().flying = true;
            float noAvex = player.getDestroySpeed(stone);
            player.getAbilities().flying = false;
            player.setOnGround(true);
            check("avexmining: flying without Avex keeps the penalty (" + fmt(noAvex) + ")",
                    Math.abs(noAvex - ground / 5.0F) < 1.0E-4F);
        }));
    }
}
