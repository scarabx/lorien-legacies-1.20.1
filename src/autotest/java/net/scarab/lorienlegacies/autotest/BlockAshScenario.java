package net.scarab.lorienlegacies.autotest;

import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.ability.BlockFire;
import net.scarab.lorienlegacies.ability.Incineration;
import net.scarab.lorienlegacies.ability.Scorch;
import net.scarab.lorienlegacies.client.fire.BlockFlames;
import net.scarab.lorienlegacies.content.ModContent;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.legacy.Legacy;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static net.scarab.lorienlegacies.autotest.LorienAutotest.*;

/**
 * Piece 14 (the user, 24 Dec 2026): "Make it turn all blocks to ash. Stairs, slabs, wool, everything and anything.
 * Whether it's a roof, a wall, or a floor ... First burn a while and then turn to ash ... anything that comes in
 * contact with it, it should burn to ash ... progressively." A small hut on a grass floor (a wool front, a planks
 * side, a stone-brick side (which stands: stone does not burn, piece 25), a glass back, a roof of slabs with a row of stairs, a planks floor with a carpet, a
 * chest of diamonds and a torch inside), with leaves, a poppy and a snow layer by it on one side and ice, bedrock
 * and a waterlogged slab on the other, takes a blast (radius 7, so it reaches all the hut) from inside. Measured: nothing turns at
 * once; blocks catch nearest first, the floor before the roof's far corner and the open grass outside, the ground
 * under the floor only once the floor burns; each burns 2 to 4 seconds before it turns; all the hut burns away to
 * ash (the chest's diamonds with it, nothing dropped), the grass chars, the ground under the floor chars, the dirt
 * under the open grass does not, snow is gone, ice is water, bedrock and the waterlogged slab stand; ash settles in
 * thin layers; a pig, an armour stand and a dropped item put on a burning block burn; the player (Lumen) standing
 * in it is not hurt; the client hears of the burning. Screenshots: blockash_0_before .. blockash_6_after.
 */
final class BlockAshScenario {
    /** Where the blast bursts, inside the hut, from the range's origin. */
    private static final Vec3 BURST = new Vec3(0.5, 1.0, 12.5);
    /** A blast bigger than a full-grown ball's (5), so its ragged reach takes in all the hut every time. */
    private static final double RADIUS = 7.0;

    // the hut and what is round it, from the range's origin (the player stands at 0,0,3 looking along +z)
    private static final BlockPos WOOL = new BlockPos(0, 1, 10);
    private static final BlockPos PLANKS_WALL = new BlockPos(-2, 1, 12);
    private static final BlockPos BRICKS = new BlockPos(2, 1, 12);
    private static final BlockPos GLASS = new BlockPos(0, 1, 14);
    private static final BlockPos SLAB = new BlockPos(0, 3, 12);
    private static final BlockPos ROOF_CORNER = new BlockPos(-2, 3, 14);
    private static final BlockPos STAIRS = new BlockPos(0, 3, 10);
    private static final BlockPos FLOOR = new BlockPos(0, -1, 12);
    private static final BlockPos UNDER_FLOOR = new BlockPos(0, -2, 12);
    private static final BlockPos CARPET = new BlockPos(0, 0, 12);
    private static final BlockPos CHEST = new BlockPos(-1, 0, 13);
    private static final BlockPos TORCH = new BlockPos(0, 1, 11);
    private static final BlockPos LEAVES = new BlockPos(3, 0, 12);
    private static final BlockPos POPPY = new BlockPos(3, 0, 13);
    private static final BlockPos SNOW = new BlockPos(3, 0, 11);
    private static final BlockPos UNDER_SNOW = new BlockPos(3, -1, 11);
    private static final BlockPos ICE = new BlockPos(-3, -1, 11);
    private static final BlockPos BEDROCK = new BlockPos(-3, -1, 13);
    private static final BlockPos WET_SLAB = new BlockPos(-3, 0, 12);
    private static final BlockPos GRASS = new BlockPos(0, -1, 9);
    private static final BlockPos UNDER_GRASS = new BlockPos(0, -2, 9);
    private static final BlockPos FAR_GRASS = new BlockPos(0, -1, 20);

    /** Blocks that burn away, by name. */
    private static final Map<String, BlockPos> AWAY = new LinkedHashMap<>();
    /** When each watched block caught and when it turned (server ticks), and what it was. */
    private static final Map<BlockPos, Long> CAUGHT = new ConcurrentHashMap<>();
    private static final Map<BlockPos, Long> TURNED = new ConcurrentHashMap<>();
    private static final Map<BlockPos, BlockState> WAS = new ConcurrentHashMap<>();
    private static volatile long blastTick;
    private static Mob pig;
    private static ArmorStand stand;
    private static ItemEntity item;

    static {
        AWAY.put("the wool wall", WOOL);
        AWAY.put("the planks wall", PLANKS_WALL);
        AWAY.put("the glass", GLASS);
        AWAY.put("a roof slab", SLAB);
        AWAY.put("the roof's far corner", ROOF_CORNER);
        AWAY.put("the stairs", STAIRS);
        AWAY.put("the planks floor", FLOOR);
        AWAY.put("the carpet", CARPET);
        AWAY.put("the chest", CHEST);
        AWAY.put("the torch", TORCH);
        AWAY.put("the leaves", LEAVES);
        AWAY.put("the poppy", POPPY);
    }

    private BlockAshScenario() {
    }

    private static BlockPos at(BlockPos offset) {
        return origin.offset(offset);
    }

    private static void set(ServerLevel level, BlockPos offset, BlockState state) {
        level.setBlock(at(offset), state, Block.UPDATE_CLIENTS);
    }

    /** The hut on its grass floor, and what is round it. */
    private static void hut(ServerLevel level) {
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = 5; dz <= 22; dz++) {
                set(level, new BlockPos(dx, -4, dz), Blocks.STONE.defaultBlockState());
                set(level, new BlockPos(dx, -3, dz), Blocks.STONE.defaultBlockState());
                set(level, new BlockPos(dx, -2, dz), Blocks.DIRT.defaultBlockState());
                set(level, new BlockPos(dx, -1, dz), Blocks.GRASS_BLOCK.defaultBlockState());
            }
        }
        for (int y = 0; y <= 2; y++) {
            for (int x = -2; x <= 2; x++) {
                set(level, new BlockPos(x, y, 10), Blocks.WHITE_WOOL.defaultBlockState());
                set(level, new BlockPos(x, y, 14), Blocks.GLASS.defaultBlockState());
            }
            for (int z = 11; z <= 13; z++) {
                set(level, new BlockPos(-2, y, z), Blocks.OAK_PLANKS.defaultBlockState());
                set(level, new BlockPos(2, y, z), Blocks.STONE_BRICKS.defaultBlockState());
            }
        }
        for (int x = -2; x <= 2; x++) {
            set(level, new BlockPos(x, 3, 10), Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH));
            for (int z = 11; z <= 14; z++) {
                set(level, new BlockPos(x, 3, z), Blocks.OAK_SLAB.defaultBlockState());
            }
        }
        for (int x = -1; x <= 1; x++) {
            for (int z = 11; z <= 13; z++) {
                set(level, new BlockPos(x, -1, z), Blocks.OAK_PLANKS.defaultBlockState());
            }
        }
        set(level, CARPET, Blocks.WHITE_CARPET.defaultBlockState());
        set(level, CHEST, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH));
        if (level.getBlockEntity(at(CHEST)) instanceof ChestBlockEntity chest) {
            chest.setItem(0, new ItemStack(Items.DIAMOND, 3));
        }
        set(level, TORCH, Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.SOUTH));
        set(level, LEAVES, Blocks.OAK_LEAVES.defaultBlockState().setValue(BlockStateProperties.PERSISTENT, true));
        set(level, POPPY, Blocks.POPPY.defaultBlockState());
        set(level, SNOW, Blocks.SNOW.defaultBlockState());
        set(level, ICE, Blocks.ICE.defaultBlockState());
        set(level, BEDROCK, Blocks.BEDROCK.defaultBlockState());
        set(level, WET_SLAB, Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.WATERLOGGED, true));
    }

    /** At the end of every server tick: when each watched block caught, and when it turned. */
    private static void watch(MinecraftServer server) {
        ServerLevel level = server.overworld();
        long now = level.getGameTime();
        for (Map.Entry<BlockPos, BlockState> was : WAS.entrySet()) {
            BlockPos pos = was.getKey();
            if (!CAUGHT.containsKey(pos) && BlockFire.burning(level, pos)) {
                CAUGHT.put(pos, now);
            }
            if (!TURNED.containsKey(pos) && !level.getBlockState(pos).is(was.getValue().getBlock())) {
                TURNED.put(pos, now);
            }
        }
    }

    private static long caught(BlockPos offset) {
        return CAUGHT.getOrDefault(at(offset), -1L) - blastTick;
    }

    private static long burned(BlockPos offset) {
        Long caught = CAUGHT.get(at(offset));
        Long turned = TURNED.get(at(offset));
        return caught == null || turned == null ? -1L : turned - caught;
    }

    private static boolean gone(BlockState state) {
        return state.isAir() || state.is(ModContent.ASH);
    }

    /** A grass block in front of the hut that burns now, with air above it, or null. */
    private static BlockPos burningGrass(ServerLevel level, int dx) {
        for (int dz = 6; dz <= 9; dz++) {
            BlockPos pos = at(new BlockPos(dx, -1, dz));
            if (BlockFire.burning(level, pos) && level.getBlockState(pos.above()).isAir()) {
                return pos;
            }
        }
        return null;
    }

    static void build() {
        step("blockash: set up", 5, mc -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui = true;
            CAUGHT.clear();
            TURNED.clear();
            WAS.clear();
            server(mc, (level, player) -> {
                buildRange(level, player, 24);
                hut(level);
                Legacies.data(player).add(Legacy.LUMEN);
                player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 3.5, 0.0F, 8.0F);
            });
        });
        step("blockash: before shot", 30, mc -> screenshot(mc, "blockash_0_before"));

        step("blockash: the blast", 0, mc -> server(mc, (level, player) -> {
            for (int dx = -5; dx <= 5; dx++) {
                for (int dy = -2; dy <= 4; dy++) {
                    for (int dz = 5; dz <= 22; dz++) {
                        BlockPos pos = at(new BlockPos(dx, dy, dz));
                        WAS.put(pos, level.getBlockState(pos));
                    }
                }
            }
            blastTick = level.getGameTime();
            serverTick = BlockAshScenario::watch;
            Scorch.around(level, Vec3.atLowerCornerOf(origin).add(BURST), RADIUS, player);
            check("nothing turns at once: the wool is wool", level.getBlockState(at(WOOL)).is(Blocks.WHITE_WOOL));
            check("the fire is set to come", BlockFire.busy(level));
        }));
        step("blockash: a moment later", 3, mc -> server(mc, (level, player) -> check("3 ticks on, the wall still stands, the roof too",
                level.getBlockState(at(WOOL)).is(Blocks.WHITE_WOOL) && level.getBlockState(at(SLAB)).is(Blocks.OAK_SLAB))));
        step("blockash: catching shot", 9, mc -> {
            screenshot(mc, "blockash_1_catching");
            server(mc, (level, player) -> {
                int burning = 0;
                int total = 0;
                for (BlockPos pos : WAS.keySet()) {
                    if (Scorch.turn(level, WAS.get(pos), pos) != null) {
                        total++;
                        if (BlockFire.burning(level, pos)) {
                            burning++;
                        }
                    }
                }
                check("12 ticks in, some blocks burn, not all yet (" + burning + " of about " + total + ")", burning > 0 && burning < total / 2);
            });
        });

        // --- anything touching it burns
        waitUntil("blockash: the grass in front burns", 80, mc -> {
            ServerLevel level = mc.getSingleplayerServer().overworld();
            return burningGrass(level, 0) != null && burningGrass(level, -1) != null && burningGrass(level, 1) != null;
        });
        step("blockash: things on the burning grass", 0, mc -> server(mc, (level, player) -> {
            BlockPos under = burningGrass(level, 0);
            pig = EntityType.PIG.create(level);
            pig.moveTo(under.getX() + 0.5, under.getY() + 1.0, under.getZ() + 0.5, 180.0F, 0.0F);
            pig.setNoAi(true);
            level.addFreshEntity(pig);
            BlockPos standOn = burningGrass(level, -1);
            stand = EntityType.ARMOR_STAND.create(level);
            stand.moveTo(standOn.getX() + 0.5, standOn.getY() + 1.0, standOn.getZ() + 0.5, 180.0F, 0.0F);
            level.addFreshEntity(stand);
            BlockPos dropOn = burningGrass(level, 1);
            item = new ItemEntity(level, dropOn.getX() + 0.5, dropOn.getY() + 1.05, dropOn.getZ() + 0.5, new ItemStack(Items.COBBLESTONE));
            item.setDeltaMovement(Vec3.ZERO);
            item.setPickUpDelay(200);
            level.addFreshEntity(item);
        }));
        step("blockash: they burn", 5, mc -> {
            server(mc, (level, player) -> {
                check("a pig put on the burning grass burns to ash", pig.isDeadOrDying() && Incineration.kind(pig) == Incineration.ASH);
                check("an armour stand burns to ash and is gone", stand.isRemoved());
                check("a dropped item burns to ash and is gone", item.isRemoved());
            });
            screenshot(mc, "blockash_2_burning");
        });
        step("blockash: the player in it", 0, mc -> server(mc, (level, player) -> {
            BlockPos under = burningGrass(level, 0);
            BlockPos into = under == null ? at(GRASS) : under;
            player.setHealth(player.getMaxHealth());
            player.connection.teleport(into.getX() + 0.5, into.getY() + 1.0, into.getZ() + 0.5, 0.0F, 8.0F);
        }));
        step("blockash: the player is not hurt", 10, mc -> server(mc, (level, player) -> {
            check("the player (Lumen) standing in the fire is not hurt (" + fmt(player.getHealth()) + " health, on fire "
                    + player.getRemainingFireTicks() + ")", player.getHealth() >= player.getMaxHealth() && player.getRemainingFireTicks() <= 0);
            player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 3.5, 0.0F, 8.0F);
        }));
        step("blockash: the client draws it", 0, mc -> {
            int drawn = 0;
            for (BlockPos pos : WAS.keySet()) {
                if (BlockFlames.burning(pos)) {
                    drawn++;
                }
            }
            check("the client draws the blocks burning (" + drawn + ")", drawn > 0);
        });
        step("blockash: cracking shot", 14, mc -> screenshot(mc, "blockash_3_cracking"));
        step("blockash: crumbling shot", 20, mc -> screenshot(mc, "blockash_4_crumbling"));
        step("blockash: late shot", 30, mc -> screenshot(mc, "blockash_5_late"));
        waitUntil("blockash: the fire has burned out", 400, mc -> !BlockFire.busy(mc.getSingleplayerServer().overworld()));

        step("blockash: after", 20, mc -> {
            screenshot(mc, "blockash_6_after");
            server(mc, (level, player) -> {
                serverTick = null;
                check("the floor caught before the roof's far corner (" + caught(FLOOR) + ", " + caught(ROOF_CORNER) + " ticks)",
                        caught(FLOOR) >= 0 && caught(FLOOR) < caught(ROOF_CORNER));
                check("and before the open grass further out (" + caught(GRASS) + ")", caught(FLOOR) < caught(GRASS));
                check("the ground under the floor caught only after the floor did (" + caught(UNDER_FLOOR) + ")",
                        caught(UNDER_FLOOR) >= caught(FLOOR) + 6);
                for (Map.Entry<String, BlockPos> away : AWAY.entrySet()) {
                    BlockState now = level.getBlockState(at(away.getValue()));
                    check(away.getKey() + " burned " + burned(away.getValue()) + " ticks, then was gone (" + now + ")", gone(now));
                }
                // the torch, the carpet and the poppy may go sooner, popping off as what holds them up burns away
                for (BlockPos own : new BlockPos[] {WOOL, GLASS, SLAB, CHEST, LEAVES}) {
                    long ticks = burned(own);
                    check("a block standing on its own burns 2 to 4 seconds first (" + ticks + " ticks at " + own.toShortString() + ")",
                            ticks >= Scorch.BURN_MIN && ticks <= Scorch.BURN_MAX + 2);
                }
                int hutLeft = 0;
                int bricksLeft = 0;
                for (int x = -2; x <= 2; x++) {
                    for (int y = 0; y <= 3; y++) {
                        for (int z = 10; z <= 14; z++) {
                            BlockState now = level.getBlockState(at(new BlockPos(x, y, z)));
                            if (x == 2 && y <= 2 && z >= 11 && z <= 13) {
                                bricksLeft += now.is(Blocks.STONE_BRICKS) ? 1 : 0;   // piece 25: stone does not burn
                            } else if (!gone(now)) {
                                hutLeft++;
                            }
                        }
                    }
                }
                check("all the hut burned away but its stone: walls, roof, stairs, glass, chest (" + hutLeft + " blocks left)", hutLeft == 0);
                check("the stone-brick wall stands whole, never caught (" + bricksLeft + " of 9, caught " + CAUGHT.containsKey(at(BRICKS)) + ")",
                        bricksLeft == 9 && !CAUGHT.containsKey(at(BRICKS)));
                int diamonds = 0;
                int fire = 0;
                int ash = 0;
                int deepest = 0;
                for (ItemEntity drop : level.getEntitiesOfClass(ItemEntity.class, new AABB(origin).inflate(30.0))) {
                    if (drop.getItem().is(Items.DIAMOND)) {
                        diamonds += drop.getItem().getCount();
                    }
                }
                for (BlockPos pos : BlockPos.betweenClosed(at(new BlockPos(-5, -2, 5)), at(new BlockPos(5, 4, 22)))) {
                    BlockState state = level.getBlockState(pos);
                    if (state.is(Blocks.FIRE)) {
                        fire++;
                    }
                    if (state.is(ModContent.ASH)) {
                        ash++;
                        deepest = Math.max(deepest, state.getValue(SnowLayerBlock.LAYERS));
                    }
                }
                int dropped = level.getEntitiesOfClass(ItemEntity.class, new AABB(origin).inflate(30.0)).size();
                check("the chest's diamonds burned with it: none dropped (" + diamonds + ")", diamonds == 0);
                check("nothing popped off as an item: the torch, carpet and poppy burned too (" + dropped + " items lying about)", dropped == 0);
                check("ash settled in thin layers (" + ash + " blocks of ash, the deepest " + deepest + " layers)", ash >= 1 && deepest <= 3);
                check("no vanilla fire anywhere (" + fire + ")", fire == 0);
                check("the open grass charred (" + level.getBlockState(at(GRASS)) + ")", level.getBlockState(at(GRASS)).is(ModContent.CHARRED_EARTH));
                check("the dirt under it did not: the fire goes no deeper into the ground", level.getBlockState(at(UNDER_GRASS)).is(Blocks.DIRT));
                check("the ground under the floor that burned away charred", level.getBlockState(at(UNDER_FLOOR)).is(ModContent.CHARRED_EARTH));
                check("the snow is gone (" + level.getBlockState(at(SNOW)) + ")", gone(level.getBlockState(at(SNOW))));
                check("the grass under it charred", level.getBlockState(at(UNDER_SNOW)).is(ModContent.CHARRED_EARTH));
                check("the ice is water", level.getBlockState(at(ICE)).is(Blocks.WATER));
                check("the bedrock stands", level.getBlockState(at(BEDROCK)).is(Blocks.BEDROCK));
                check("the waterlogged slab stands", level.getBlockState(at(WET_SLAB)).is(Blocks.OAK_SLAB));
                check("the grass out of the blast's reach is grass", level.getBlockState(at(FAR_GRASS)).is(Blocks.GRASS_BLOCK));
                player.getAbilities().mayfly = true;
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
                player.connection.teleport(origin.getX() + 0.5, origin.getY() + 7.0, origin.getZ() + 6.0, 0.0F, 50.0F);
            });
        });
        step("blockash: from above shot", 10, mc -> screenshot(mc, "blockash_7_from_above"));
    }
}
