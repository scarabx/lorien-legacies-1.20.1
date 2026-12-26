package net.scarab.lorienlegacies.autotest;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.ability.BlockFire;
import net.scarab.lorienlegacies.ability.Lumen;
import net.scarab.lorienlegacies.ability.OreSmelting;
import net.scarab.lorienlegacies.ability.Scorch;
import net.scarab.lorienlegacies.content.ModContent;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;
import net.scarab.lorienlegacies.network.Packets;
import net.scarab.lorienlegacies.stamina.StaminaRules;
import net.scarab.lorienlegacies.stamina.StaminaSettings;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static net.scarab.lorienlegacies.autotest.LorienAutotest.*;

/**
 * "lumensmelt" (piece 25, the user: "make gravel, concrete, stone, and any blocks that are familiar with this,
 * including all ores, unburnable by Lumen. But make it so that only if you flaming hands on an ore block, it breaks
 * it and smelts it and results in an ingot ... heavy on stamina"). With the burning hand: a left click on iron ore
 * breaks it and an iron ingot drops, for 25 stamina; every other kind of ore gives what a furnace makes of it, with
 * experience; an ore no furnace smelts would drop as itself; a click on stone costs nothing and leaves it; planks
 * still catch, for a burning hit. Then a blast over a grid of stone, cobblestone, bricks, deepslate, concrete,
 * concrete powder, gravel, sand, terracotta, obsidian, an iron block and ores: none of them ever catches and all
 * stand as they were, while planks, glass and wool beside them burn away and dirt chars. Screenshots:
 * run-autotest/screenshots/lumensmelt_*.
 */
final class OreSmeltingScenario {
    private static final InputConstants.Key LEFT = InputConstants.Type.MOUSE.getOrCreate(0);
    /** Where each ore is put to be smelted, from the range's origin: two blocks ahead, on the floor. */
    private static final BlockPos TARGET = new BlockPos(0, 0, 2);
    /** What a furnace makes of each kind of ore. */
    private static final Map<Block, Item> SMELTS = new LinkedHashMap<>();
    /** The grid the blast takes, from the range's origin, and what each block is. */
    private static final Map<BlockPos, BlockState> GRID = new LinkedHashMap<>();
    private static final Set<BlockPos> CAUGHT = ConcurrentHashMap.newKeySet();
    private static final Vec3 BURST = new Vec3(0.5, 0.5, 6.0);
    private static float staminaBefore;

    static {
        SMELTS.put(Blocks.DEEPSLATE_GOLD_ORE, Items.GOLD_INGOT);
        SMELTS.put(Blocks.COPPER_ORE, Items.COPPER_INGOT);
        SMELTS.put(Blocks.COAL_ORE, Items.COAL);
        SMELTS.put(Blocks.DIAMOND_ORE, Items.DIAMOND);
        SMELTS.put(Blocks.LAPIS_ORE, Items.LAPIS_LAZULI);
        SMELTS.put(Blocks.REDSTONE_ORE, Items.REDSTONE);
        SMELTS.put(Blocks.EMERALD_ORE, Items.EMERALD);
        SMELTS.put(Blocks.NETHER_QUARTZ_ORE, Items.QUARTZ);
        SMELTS.put(Blocks.NETHER_GOLD_ORE, Items.GOLD_INGOT);
        SMELTS.put(Blocks.ANCIENT_DEBRIS, Items.NETHERITE_SCRAP);

        Block[] blocks = {
                Blocks.STONE, Blocks.COBBLESTONE, Blocks.STONE_BRICKS, Blocks.DEEPSLATE, Blocks.WHITE_CONCRETE,
                Blocks.GRAY_CONCRETE_POWDER, Blocks.GRAVEL, Blocks.SAND, Blocks.TERRACOTTA, Blocks.OBSIDIAN,
                Blocks.IRON_BLOCK, Blocks.BRICKS, Blocks.IRON_ORE, Blocks.DEEPSLATE_DIAMOND_ORE, Blocks.COAL_ORE,
                Blocks.ANCIENT_DEBRIS, Blocks.OAK_PLANKS, Blocks.GLASS, Blocks.WHITE_WOOL, Blocks.DIRT};
        for (int i = 0; i < blocks.length; i++) {
            GRID.put(new BlockPos(i % 5 - 2, 0, 4 + i / 5), blocks[i].defaultBlockState());
        }
    }

    private OreSmeltingScenario() {
    }

    private static float cost(float price) {
        return price * StaminaSettings.get().useMultiplier();
    }

    /** What was dropped round the target, and the experience lying there; both taken away once counted. */
    private static String collect(ServerLevel level, Map<Item, Integer> items) {
        AABB round = new AABB(origin.offset(TARGET)).inflate(2.0);
        int xp = 0;
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, round)) {
            items.merge(item.getItem().getItem(), item.getItem().getCount(), Integer::sum);
            item.discard();
        }
        for (ExperienceOrb orb : level.getEntitiesOfClass(ExperienceOrb.class, round)) {
            xp += orb.getValue();
            orb.discard();
        }
        return String.valueOf(xp);
    }

    /** The burning hand's click on the target, as the click's packet does it. */
    private static void handOn(ServerPlayer player, ServerLevel level) {
        BlockPos pos = origin.offset(TARGET);
        Lumen.burnBlock(player, pos, Direction.NORTH, Vec3.atCenterOf(pos).add(0.0, 0.0, -0.5));
    }

    static void build() {
        String who = "lumensmelt";
        step(who + ": set up", 5, mc -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            CAUGHT.clear();
            server(mc, (level, player) -> {
                buildRange(level, player, 20);
                for (int dx = -5; dx <= 5; dx++) {
                    for (int dz = -3; dz <= 10; dz++) {
                        level.setBlock(origin.offset(dx, -1, dz), Blocks.STONE.defaultBlockState(), 2);
                    }
                }
                LegacyData data = Legacies.data(player);
                data.add(Legacy.LUMEN);
                data.setExhausted(false);
                data.setStamina(StaminaRules.MAX);
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                level.setBlock(origin.offset(TARGET), Blocks.IRON_ORE.defaultBlockState(), 3);
                player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, 30.0F);
            });
        });
        waitUntil(who + ": Lumen on the client", 200, mc -> Legacies.data(mc.player).has(Legacy.LUMEN));
        step(who + ": choose Pyrokinesis", 10, mc -> ClientPlayNetworking.send(new Packets.Choose(Ability.LUMEN_PYROKINESIS.id)));
        waitUntil(who + ": the hand burns", 100, mc -> Legacies.data(mc.player).burningHand);

        // --- a real left click on iron ore with the burning hand
        step(who + ": look at the iron ore", 20, mc -> {
            mc.player.setYRot(0.0F);
            mc.player.setXRot(30.0F);
            server(mc, (level, player) -> {
                Legacies.data(player).setStamina(StaminaRules.MAX);
                staminaBefore = Legacies.data(player).stamina();
            });
        });
        step(who + ": before", 5, mc -> screenshot(mc, who + "_0_iron_ore"));
        step(who + ": click", 0, mc -> {
            KeyMapping.set(LEFT, true);
            KeyMapping.click(LEFT);
        });
        step(who + ": let go", 1, mc -> KeyMapping.set(LEFT, false));
        step(who + ": smelted", 4, mc -> {
            screenshot(mc, who + "_1_ingot");
            server(mc, (level, player) -> {
                BlockState now = level.getBlockState(origin.offset(TARGET));
                Map<Item, Integer> items = new LinkedHashMap<>();
                String xp = collect(level, items);
                float spent = staminaBefore - Legacies.data(player).stamina();
                check("the burning hand's click broke the iron ore (" + now.getBlock() + ")", now.isAir());
                check("and an iron ingot dropped, nothing else (" + items + ", " + xp + " xp)",
                        items.equals(Map.of(Items.IRON_INGOT, 1)));
                check("for 25 stamina, heavy (" + fmt(spent) + ")", Math.abs(spent - cost(StaminaRules.SMELT_ORE)) < 0.6F);
            });
        });

        // --- every other kind of ore, through the same call the click makes
        step(who + ": every ore", 2, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            int xpAll = 0;
            for (Map.Entry<Block, Item> smelt : SMELTS.entrySet()) {
                data.setStamina(StaminaRules.MAX);
                level.setBlock(origin.offset(TARGET), smelt.getKey().defaultBlockState(), 3);
                handOn(player, level);
                Map<Item, Integer> items = new LinkedHashMap<>();
                xpAll += Integer.parseInt(collect(level, items));
                String name = smelt.getKey().getName().getString();
                check(name + " smelts to " + smelt.getValue() + " (" + items + "), the ore gone",
                        items.equals(Map.of(smelt.getValue(), 1)) && level.getBlockState(origin.offset(TARGET)).isAir());
                check(name + ": 25 stamina (" + fmt(StaminaRules.MAX - data.stamina()) + ")",
                        Math.abs(StaminaRules.MAX - data.stamina() - cost(StaminaRules.SMELT_ORE)) < 0.01F);
            }
            // a furnace's experience: gold, diamond, emerald and nether gold 1 each, ancient debris 2, the rest a fraction by
            // chance; orbs dropped together may merge, so at least 5 is counted
            check("with a furnace's experience (" + xpAll + " for " + SMELTS.size() + " ores)", xpAll >= 5);
            ItemStack none = OreSmelting.made(level, Blocks.GILDED_BLACKSTONE);
            check("what no furnace smelts drops as itself (" + none.getItem() + ")", none.is(Items.GILDED_BLACKSTONE));

            data.setStamina(StaminaRules.MAX);
            level.setBlock(origin.offset(TARGET), Blocks.STONE.defaultBlockState(), 3);
            handOn(player, level);
            check("the burning hand on stone: it stands, and costs nothing (" + level.getBlockState(origin.offset(TARGET)).getBlock()
                    + ", " + fmt(StaminaRules.MAX - data.stamina()) + ")",
                    level.getBlockState(origin.offset(TARGET)).is(Blocks.STONE) && data.stamina() == StaminaRules.MAX);
            level.setBlock(origin.offset(TARGET), Blocks.OAK_PLANKS.defaultBlockState(), 3);
            handOn(player, level);
            check("the burning hand on planks: a burning hit (" + fmt(StaminaRules.MAX - data.stamina()) + ")",
                    Math.abs(StaminaRules.MAX - data.stamina() - cost(StaminaRules.BURNING_HIT)) < 0.01F);
        }));
        step(who + ": the planks catch", 12, mc -> server(mc, (level, player) ->
                check("and the planks catch", BlockFire.burning(level, origin.offset(TARGET))
                        || level.getBlockState(origin.offset(TARGET)).isAir())));

        // --- a blast over stone and its kin, ores, and a few that still burn
        step(who + ": the grid", 100, mc -> server(mc, (level, player) -> {
            level.setBlock(origin.offset(TARGET), Blocks.AIR.defaultBlockState(), 3);
            for (Map.Entry<BlockPos, BlockState> block : GRID.entrySet()) {
                level.setBlock(origin.offset(block.getKey()), block.getValue(), 3);
            }
            Legacies.data(player).setStamina(StaminaRules.MAX);
        }));
        step(who + ": the grid before", 5, mc -> {
            mc.player.setXRot(35.0F);
            screenshot(mc, who + "_2_grid");
        });
        step(who + ": blast", 0, mc -> server(mc, (level, player) ->
                Scorch.around(level, Vec3.atLowerCornerOf(origin).add(BURST), 6.0, player)));
        for (int k = 0; k < 40; k++) {
            step(who + ": burning " + k, 3, mc -> server(mc, (level, player) -> {
                for (BlockPos pos : GRID.keySet()) {
                    if (BlockFire.burning(level, origin.offset(pos))) {
                        CAUGHT.add(pos);
                    }
                }
            }));
        }
        step(who + ": the grid after", 0, mc -> {
            screenshot(mc, who + "_3_after");
            server(mc, (level, player) -> {
                int stood = 0;
                for (Map.Entry<BlockPos, BlockState> block : GRID.entrySet()) {
                    BlockState was = block.getValue();
                    BlockState now = level.getBlockState(origin.offset(block.getKey()));
                    String name = was.getBlock().getName().getString();
                    if (Scorch.fireproof(was)) {
                        boolean same = now.is(was.getBlock()) && !CAUGHT.contains(block.getKey());
                        check(name + " never caught and stands as it was (" + now.getBlock().getName().getString() + ")", same);
                        stood += same ? 1 : 0;
                    } else if (was.is(Blocks.DIRT)) {
                        check("dirt beside them still chars (" + now.getBlock() + ")", now.is(ModContent.CHARRED_EARTH));
                    } else {
                        check(name + " beside them still burns away (" + now.getBlock() + ", caught " + CAUGHT.contains(block.getKey()) + ")",
                                CAUGHT.contains(block.getKey()) && !now.is(was.getBlock()));
                    }
                }
                check("16 stone-like blocks and ores stood (" + stood + ")", stood == 16);
            });
        });
    }
}
