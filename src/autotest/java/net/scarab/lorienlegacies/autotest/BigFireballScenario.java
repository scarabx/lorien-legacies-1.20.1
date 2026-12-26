package net.scarab.lorienlegacies.autotest;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.ability.BlockFire;
import net.scarab.lorienlegacies.ability.FireballCast;
import net.scarab.lorienlegacies.ability.Incineration;
import net.scarab.lorienlegacies.content.LumenFireball;
import net.scarab.lorienlegacies.content.ModContent;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;
import net.scarab.lorienlegacies.stamina.StaminaRules;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static net.scarab.lorienlegacies.autotest.LorienAutotest.*;

/**
 * A held fireball grows (piece 6): it starts as the normal ball, grows on the hand for 4 seconds to 2.5
 * times its size and stays there however long it is held. A grown ball flies 40 blocks before it burns out
 * in mid-air, a normal one 150. Over a grass floor, a normal ball burns only the pig it hits and chars
 * the ground round its burst within its small blast; a grown one burns a pig 4 blocks aside too and chars the ground further round the burst: grass to
 * Charred Earth (stone stands: piece 25), while a log, planks, a flower and the short grass burn away to ash
 * (piece 14: each block burns a while first, so the ground is checked once the fire has burned out). The growth is paid as it grows (the user, 4 Dec 2026):
 * 12 for the conjure, 36 in all full grown; on a short bar (overexertion off) it stops growing when the stamina runs out, the
 * same size on server and client, and that ball is still thrown, exhausted as you are. Screenshots go to
 * run-autotest/screenshots/bigfireball_*.
 */
final class BigFireballScenario {
    private static final Map<String, Mob> MOBS = new ConcurrentHashMap<>();
    /** The fireballs thrown, by name, as the server sees them (a removed one keeps its last position). */
    private static final Map<String, LumenFireball> BALLS = new ConcurrentHashMap<>();
    private static final Map<String, Vec3> STARTS = new ConcurrentHashMap<>();

    // the test ground, in blocks from the range's origin (the player stands at 0,0,0 looking along +z)
    private static final BlockPos PIG = new BlockPos(0, 0, 12);
    private static final BlockPos PIG_ASIDE = new BlockPos(4, 0, 12);
    private static final BlockPos STONE = new BlockPos(-2, 0, 10);
    private static final BlockPos LOG = new BlockPos(2, 0, 9);
    private static final BlockPos PLANKS = new BlockPos(-2, 0, 8);
    private static final BlockPos POPPY = new BlockPos(1, 0, 11);
    private static final BlockPos SHORT_GRASS = new BlockPos(-1, 0, 9);
    private static final BlockPos FAR = new BlockPos(0, -1, 18);
    private static final BlockPos FAR_CORNER = new BlockPos(-6, -1, 5);

    private BigFireballScenario() {
    }

    private static FireballCast serverCast(ServerPlayer player) {
        return Legacies.data(player).fireball;
    }

    private static FireballCast clientCast(Minecraft mc) {
        return Legacies.data(mc.player).fireball;
    }

    private static void click(String name) {
        step(name + ": press", 0, mc -> mc.options.keyAttack.setDown(true));
        step(name + ": release", 1, mc -> mc.options.keyAttack.setDown(false));
    }

    private static BlockState at(ServerLevel level, BlockPos offset) {
        return level.getBlockState(origin.offset(offset));
    }

    private static void spawnPig(ServerLevel level, BlockPos offset, String name) {
        Mob pig = EntityType.PIG.create(level);
        pig.moveTo(origin.getX() + offset.getX() + 0.5, origin.getY() + offset.getY(), origin.getZ() + offset.getZ() + 0.5, 180.0F, 0.0F);
        pig.setYHeadRot(180.0F);
        pig.setYBodyRot(180.0F);
        pig.setNoAi(true);
        pig.setPersistenceRequired();
        level.addFreshEntity(pig);
        MOBS.put(name, pig);
    }

    /** The grass floor with a stone, a log, planks, a poppy and short grass on it, and two pigs. */
    private static void ground(ServerLevel level, ServerPlayer player, String round) {
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = 5; dz <= 18; dz++) {
                level.setBlock(origin.offset(dx, -1, dz), Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
                for (int dy = 0; dy <= 3; dy++) {
                    level.setBlock(origin.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
        level.setBlock(origin.offset(STONE), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        level.setBlock(origin.offset(LOG), Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X), Block.UPDATE_CLIENTS);
        level.setBlock(origin.offset(PLANKS), Blocks.OAK_PLANKS.defaultBlockState(), Block.UPDATE_CLIENTS);
        level.setBlock(origin.offset(POPPY), Blocks.POPPY.defaultBlockState(), Block.UPDATE_CLIENTS);
        level.setBlock(origin.offset(SHORT_GRASS), Blocks.GRASS.defaultBlockState(), Block.UPDATE_CLIENTS);
        level.getEntitiesOfClass(ItemEntity.class, new AABB(origin).inflate(40)).forEach(e -> e.discard());
        spawnPig(level, PIG, round + " pig");
        spawnPig(level, PIG_ASIDE, round + " pig aside");
        Legacies.data(player).setStamina(StaminaRules.MAX);
    }

    private static int charred(ServerLevel level) {
        int n = 0;
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-6, -1, 4), origin.offset(6, 3, 18))) {
            BlockState state = level.getBlockState(pos);
            if (state.is(ModContent.CHARRED_EARTH) || state.is(ModContent.SCORCHED_STONE) || state.is(ModContent.CHARRED_LOG)
                    || state.is(ModContent.CHARRED_PLANKS)) {
                n++;
            }
        }
        return n;
    }

    /** Burned away: nothing there, or the ash settled from it. */
    private static boolean gone(BlockState state) {
        return state.isAir() || state.is(ModContent.ASH);
    }

    /** How far the charred block farthest from {@code offset} (a block of the test ground) is, in blocks. */
    private static double farthestCharred(ServerLevel level, BlockPos offset) {
        Vec3 from = Vec3.atCenterOf(origin.offset(offset));
        double far = 0.0;
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-6, -1, 4), origin.offset(6, 3, 18))) {
            BlockState state = level.getBlockState(pos);
            if (state.is(ModContent.CHARRED_EARTH) || state.is(ModContent.SCORCHED_STONE) || state.is(ModContent.CHARRED_LOG)
                    || state.is(ModContent.CHARRED_PLANKS)) {
                far = Math.max(far, Vec3.atCenterOf(pos).distanceTo(from));
            }
        }
        return far;
    }

    private static int count(ServerLevel level, Block block) {
        int n = 0;
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-6, -1, 4), origin.offset(6, 3, 18))) {
            if (level.getBlockState(pos).is(block)) {
                n++;
            }
        }
        return n;
    }

    private static int drops(ServerLevel level, net.minecraft.world.item.Item item) {
        int n = 0;
        for (ItemEntity drop : level.getEntitiesOfClass(ItemEntity.class, new AABB(origin).inflate(30))) {
            if (drop.getItem().is(item)) {
                n += drop.getItem().getCount();
            }
        }
        return n;
    }

    /** The server's player, read from the client thread (for a waitUntil). */
    private static ServerPlayer serverPlayer(Minecraft mc) {
        return mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
    }

    /** Throws the ball on the hand looking straight up, and follows it until it burns out. */
    private static void throwUp(String name) {
        step("bigfireball: look up for the " + name, 2, mc -> server(mc, (level, player) ->
                player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, -90.0F)));
        click("bigfireball: throw the " + name + " up");
        followUp(name);
    }

    /** Waits for the thrown ball to fly, keeps it as the named ball, and follows it until it burns out. */
    private static void followUp(String name) {
        waitUntil("bigfireball: the " + name + " flies", 30, mc -> {
            List<LumenFireball> flying = mc.getSingleplayerServer().overworld().getEntitiesOfClass(LumenFireball.class,
                    new AABB(origin).inflate(10));
            if (flying.isEmpty()) {
                return false;
            }
            BALLS.put(name, flying.get(0));
            STARTS.put(name, flying.get(0).position());
            return true;
        });
        waitUntil("bigfireball: the " + name + " burns out", 160, mc -> BALLS.get(name).isRemoved());
    }

    static void build() {
        step("bigfireball: set up", 5, mc -> {
            MOBS.clear();
            BALLS.clear();
            STARTS.clear();
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui = false; // F1 would hide the hand too
            server(mc, (level, player) -> {
                buildRange(level, player, 24);
                LegacyData data = Legacies.data(player);
                data.add(Legacy.LUMEN);
                data.setOn(Ability.LUMEN_PYROKINESIS, true);
                player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
                ground(level, player, "first");
                player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, 0.0F);
            });
        });
        waitUntil("bigfireball: Pyrokinesis chosen on the client", 200, mc -> Legacies.data(mc.player).isOn(Ability.LUMEN_PYROKINESIS));

        // --- held, it grows to its cap and stays there
        click("bigfireball: conjure");
        waitUntil("bigfireball: hovering", 40, mc -> clientCast(mc).phase() == FireballCast.Phase.HOVER);
        step("bigfireball: hover start", 0, mc -> {
            float size = clientCast(mc).size(0.0F);
            check("it starts as the normal ball (" + fmt(size) + ")", size < 1.03F);
            server(mc, (level, player) -> {
                float stamina = Legacies.data(player).stamina();
                float paid = StaminaRules.FIREBALL + StaminaRules.FIREBALL_FULL_GROWTH * FireballCast.growthFor(serverCast(player).charge());
                check("the conjure cost 12, and the growth so far its share (" + fmt(stamina) + ")",
                        Math.abs(StaminaRules.MAX - paid - stamina) < 0.05F && StaminaRules.MAX - stamina < StaminaRules.FIREBALL + 0.5F);
            });
            screenshot(mc, "bigfireball_1_hover_start");
        });
        step("bigfireball: hover 2 s", 38, mc -> {
            float size = clientCast(mc).size(0.0F);
            check("held two seconds, it has grown about halfway (" + fmt(size) + ")", size > 1.5F && size < 2.1F);
            server(mc, (level, player) -> {
                float stamina = Legacies.data(player).stamina();
                float growth = FireballCast.growthFor(serverCast(player).charge());
                check("the growth is paid as it grows (" + fmt(stamina) + " at " + fmt(growth) + " grown)",
                        Math.abs(StaminaRules.MAX - StaminaRules.FIREBALL - StaminaRules.FIREBALL_FULL_GROWTH * growth - stamina) < 0.05F);
            });
            screenshot(mc, "bigfireball_2_hover_mid");
        });
        // full grown on the server (it runs ahead of the client while a screenshot is taken)
        waitUntil("bigfireball: full grown on the server", 80, mc -> serverCast(serverPlayer(mc)).charge() >= FireballCast.GROW_TICKS);
        step("bigfireball: full grown costs 36", 0, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            check("full grown, it cost 36 in all (" + fmt(StaminaRules.MAX - data.stamina()) + "; "
                            + (player.tickCount - data.lastDrainTick) + " ticks since the last payment)",
                    Math.abs(StaminaRules.MAX - StaminaRules.FIREBALL - StaminaRules.FIREBALL_FULL_GROWTH - data.stamina()) < 0.05F);
        }));
        step("bigfireball: hover 5 s", 18, mc -> {
            float size = clientCast(mc).size(0.0F);
            check("held five seconds, it is full grown (" + fmt(size) + ")", Math.abs(size - FireballCast.MAX_SIZE) < 0.01F);
            screenshot(mc, "bigfireball_3_hover_full");
        });
        step("bigfireball: third person", 1, mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        step("bigfireball: third person shot", 3, mc -> screenshot(mc, "bigfireball_4_hover_full_third_person"));
        step("bigfireball: first person again", 0, mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        step("bigfireball: held 10 s", 100, mc -> {
            check("held ten seconds, it still hovers", clientCast(mc).phase() == FireballCast.Phase.HOVER);
            float client = clientCast(mc).size(0.0F);
            check("and grows no more (" + fmt(client) + ")", Math.abs(client - FireballCast.MAX_SIZE) < 0.01F);
            server(mc, (level, player) -> {
                check("the server holds it too (" + serverCast(player).phase() + ")", serverCast(player).phase() == FireballCast.Phase.HOVER);
                float server = serverCast(player).size(0.0F);
                check("the same size on both sides (" + fmt(server) + ", " + fmt(client) + ")", Math.abs(server - client) < 0.01F);
            });
        });

        // --- a grown ball flies 40 blocks and burns out in mid-air
        throwUp("grown ball");
        step("bigfireball: the grown ball's range", 0, mc -> {
            LumenFireball ball = BALLS.get("grown ball");
            double flown = ball.position().distanceTo(STARTS.get("grown ball"));
            check("the grown ball left the hand full size (" + fmt(ball.size()) + ")", Math.abs(ball.size() - FireballCast.MAX_SIZE) < 0.01F);
            check("it flew about 40 blocks (" + fmt(flown) + ") and burned out in mid-air", flown > 37.0 && flown < 44.0);
            server(mc, (level, player) -> check("its burn-out charred nothing (" + charred(level) + ")", charred(level) == 0));
        });

        // --- a ball thrown at once is the normal one: 150 blocks
        step("bigfireball: conjure a normal ball", 2, mc -> server(mc, (level, player) -> Legacies.data(player).setStamina(StaminaRules.MAX)));
        click("bigfireball: conjure the normal ball");
        waitUntil("bigfireball: the normal ball hovers", 40, mc -> clientCast(mc).phase() == FireballCast.Phase.HOVER);
        throwUp("normal ball");
        step("bigfireball: the normal ball's range", 0, mc -> {
            LumenFireball ball = BALLS.get("normal ball");
            double flown = ball.position().distanceTo(STARTS.get("normal ball"));
            check("thrown at once, it is the normal ball (" + fmt(ball.size()) + ")", ball.size() < 1.03F);
            check("it flew about 150 blocks (" + fmt(flown) + ")", flown > 145.0 && flown < 155.0);
        });

        // --- a short bar: 20 stamina pays the conjure (12) and a third of the growth; then it stops growing,
        // the same size on both sides, and is thrown exhausted (overexertion off: past an empty bar it would
        // grow on, paid in health, which the overexertion scenario tests)
        step("bigfireball: a short bar", 2, mc -> server(mc, (level, player) -> {
            overexertion(false);
            LegacyData data = Legacies.data(player);
            data.setExhausted(false);
            data.setStamina(StaminaRules.RECOVER_AT);
            data.lastDrainTick = player.tickCount; // no regaining before the conjure
            player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, 0.0F);
        }));
        click("bigfireball: conjure on a short bar");
        waitUntil("bigfireball: hovering on a short bar", 40, mc -> clientCast(mc).phase() == FireballCast.Phase.HOVER);
        waitUntil("bigfireball: the growth stops", 80, mc -> clientCast(mc).stalled());
        step("bigfireball: it stopped growing", 0, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            float size = serverCast(player).size(0.0F);
            NUM.put("bigfireball stalled", (double) size);
            check("the stamina ran out paying for the growth (" + fmt(data.stamina()) + ")", data.exhausted() && data.stamina() <= 0.0F);
            check("the ball stopped growing about a third of the way (" + fmt(size) + ")", size > 1.4F && size < 1.65F);
            check("it still hovers (" + serverCast(player).phase() + ")", serverCast(player).phase() == FireballCast.Phase.HOVER);
        }));
        step("bigfireball: a second later", 20, mc -> {
            float client = clientCast(mc).size(0.5F);
            float stalled = NUM.get("bigfireball stalled").floatValue();
            check("a second later it has not grown on the client (" + fmt(client) + ")", Math.abs(client - stalled) < 0.01F);
            server(mc, (level, player) -> {
                float server = serverCast(player).size(0.0F);
                check("nor on the server (" + fmt(server) + ")", Math.abs(server - stalled) < 0.01F);
                check("still exhausted (" + fmt(Legacies.data(player).stamina()) + ")", Legacies.data(player).exhausted());
            });
            screenshot(mc, "bigfireball_14_stalled");
        });
        step("bigfireball: look up for the stalled ball", 2, mc -> server(mc, (level, player) -> {
            check("exhausted before the throw (" + fmt(Legacies.data(player).stamina()) + ")", Legacies.data(player).exhausted());
            player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, -90.0F);
        }));
        click("bigfireball: throw the stalled ball exhausted");
        followUp("stalled ball");
        step("bigfireball: the stalled ball", 0, mc -> {
            LumenFireball ball = BALLS.get("stalled ball");
            float stalled = NUM.get("bigfireball stalled").floatValue();
            check("exhausted, the ball on the hand was thrown as it was (" + fmt(ball.size()) + ")", Math.abs(ball.size() - stalled) < 0.01F);
            server(mc, (level, player) -> {
                LegacyData data = Legacies.data(player);
                check("and the cast is done (" + serverCast(player).phase() + ")", !serverCast(player).active());
                net.scarab.lorienlegacies.stamina.StaminaSettings.load();
                data.setExhausted(false);
                data.setStamina(StaminaRules.MAX);
                // exhausted, Pyrokinesis was put away once the ball had gone (piece 13): chosen again
                check("exhausted, Pyrokinesis was put away after the throw", !data.isOn(Ability.LUMEN_PYROKINESIS));
                data.setOn(Ability.LUMEN_PYROKINESIS, true);
            });
        });
        waitUntil("bigfireball: the hand burns again", 40, mc -> Legacies.data(mc.player).burningHand);

        // --- a normal ball at a pig over grass: one pig burns, and the ground round its burst chars, only
        // as far as its blast reaches (the user, 5 Dec 2026: "all sizes must burn ground and scale according
        // to size of fireball explosion")
        step("bigfireball: hide the hud", 0, mc -> mc.options.hideGui = true);
        step("bigfireball: aim at the pig", 2, mc -> server(mc, (level, player) -> {
            player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, 5.0F);
            Legacies.data(player).setStamina(StaminaRules.MAX);
        }));
        click("bigfireball: conjure for the normal blast");
        waitUntil("bigfireball: hovering for the normal blast", 40, mc -> clientCast(mc).phase() == FireballCast.Phase.HOVER);
        click("bigfireball: throw the normal ball");
        waitUntil("bigfireball: the first pig burns", 40, mc -> MOBS.containsKey("first pig") && Incineration.kind(MOBS.get("first pig")) == Incineration.ASH);
        step("bigfireball: normal blast shot", 1, mc -> {
            server(mc, (level, player) -> {
                check("the pig hit burns", MOBS.get("first pig").isDeadOrDying());
                check("the pig 4 blocks aside is out of a normal blast's reach", MOBS.get("first pig aside").isAlive());
            });
            screenshot(mc, "bigfireball_5_normal_blast");
        });
        step("bigfireball: normal smoulder shot", 20, mc -> screenshot(mc, "bigfireball_5b_normal_smoulder"));
        waitUntil("bigfireball: the normal blast's fire has burned out", 300, mc -> !BlockFire.busy(mc.getSingleplayerServer().overworld()));
        step("bigfireball: normal ground checks", 0, mc -> {
            server(mc, (level, player) -> {
                int charred = charred(level);
                NUM.put("bigfireball normal charred", (double) charred);
                check("a normal ball chars the ground round its burst too (" + charred + " blocks)", charred >= 3);
                double far = farthestCharred(level, PIG);
                check("only as far as its small blast reaches: all within 3.5 blocks of the pig (farthest " + fmt(far) + ")", far <= 3.5);
                check("the grass far from the burst is untouched", at(level, FAR).is(Blocks.GRASS_BLOCK) && at(level, FAR_CORNER).is(Blocks.GRASS_BLOCK));
            });
        });
        waitUntil("bigfireball: the first pig's ash is gone", 80, mc -> MOBS.get("first pig").isRemoved());
        step("bigfireball: normal charred shot", 0, mc -> screenshot(mc, "bigfireball_5c_normal_charred"));

        // --- a grown ball at the same ground: both pigs burn and the ground chars
        step("bigfireball: second round", 2, mc -> server(mc, (level, player) -> {
            MOBS.get("first pig aside").discard();
            ground(level, player, "second");
            player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, 5.0F);
        }));
        step("bigfireball: hud for the hand", 0, mc -> mc.options.hideGui = false);
        click("bigfireball: conjure for the big blast");
        waitUntil("bigfireball: hovering for the big blast", 40, mc -> clientCast(mc).phase() == FireballCast.Phase.HOVER);
        step("bigfireball: grow it", FireballCast.GROW_TICKS + 4, mc -> screenshot(mc, "bigfireball_6_aim_full"));
        step("bigfireball: hide the hud again", 0, mc -> mc.options.hideGui = true);
        click("bigfireball: throw the grown ball");
        step("bigfireball: flight shot", 6, mc -> screenshot(mc, "bigfireball_7_flight"));
        waitUntil("bigfireball: the second pig burns", 40, mc -> MOBS.containsKey("second pig") && Incineration.kind(MOBS.get("second pig")) == Incineration.ASH);
        step("bigfireball: big blast checks", 1, mc -> server(mc, (level, player) -> {
            check("the pig hit burns", MOBS.get("second pig").isDeadOrDying());
            check("so does the pig 4 blocks aside: a grown ball's blast reaches further",
                    MOBS.get("second pig aside").isDeadOrDying() && Incineration.kind(MOBS.get("second pig aside")) == Incineration.ASH);
        }));
        step("bigfireball: big blast shot", 0, mc -> screenshot(mc, "bigfireball_8_blast"));
        step("bigfireball: big blast shot 2", 4, mc -> screenshot(mc, "bigfireball_9_blast_late"));
        waitUntil("bigfireball: the big blast's fire has burned out", 300, mc -> !BlockFire.busy(mc.getSingleplayerServer().overworld()));
        step("bigfireball: big blast ground checks", 0, mc -> server(mc, (level, player) -> {
            int earth = count(level, ModContent.CHARRED_EARTH);
            check("the grass round the burst turned to Charred Earth (" + earth + " blocks)", earth >= 15);
            int normal = NUM.get("bigfireball normal charred").intValue();
            check("a grown ball chars far more than a normal one (" + charred(level) + " blocks, the normal one " + normal + ")",
                    charred(level) > 2 * normal);
            // piece 25: stone does not burn (it charred to Scorched Stone before)
            check("the stone stands, unburned (" + at(level, STONE) + ")", at(level, STONE).is(Blocks.STONE));
            // piece 14: wood burns to ash and is gone (it used to char to Charred Logs and Planks)
            check("the log burned away to ash (" + at(level, LOG) + ")", gone(at(level, LOG)));
            check("so did the planks (" + at(level, PLANKS) + ")", gone(at(level, PLANKS)));
            check("the poppy burned away (" + at(level, POPPY) + ")", gone(at(level, POPPY)));
            check("so did the short grass (" + at(level, SHORT_GRASS) + ")", gone(at(level, SHORT_GRASS)));
            check("they dropped nothing", drops(level, Items.POPPY) == 0 && drops(level, Items.GRASS_BLOCK) == 0 && drops(level, Items.DIRT) == 0);
            check("the grass far from the burst is untouched", at(level, FAR).is(Blocks.GRASS_BLOCK) && at(level, FAR_CORNER).is(Blocks.GRASS_BLOCK));
            check("the player's stone pad is untouched", at(level, new BlockPos(0, -1, 0)).is(Blocks.STONE));
        }));
        step("bigfireball: look at the ground", 0, mc -> server(mc, (level, player) -> {
            // flying: the camera spots are over open sky
            player.getAbilities().mayfly = true;
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            player.connection.teleport(origin.getX() + 6.5, origin.getY() + 4.0, origin.getZ() + 4.5, 50.0F, 30.0F);
        }));
        step("bigfireball: smoulder shot", 8, mc -> screenshot(mc, "bigfireball_10_smoulder"));
        step("bigfireball: smoulder shot 2", 30, mc -> screenshot(mc, "bigfireball_11_smoulder_late"));
        step("bigfireball: charred ground shot", 70, mc -> screenshot(mc, "bigfireball_12_charred_ground"));
        step("bigfireball: from above", 0, mc -> server(mc, (level, player) ->
                player.connection.teleport(origin.getX() + 0.5, origin.getY() + 12.0, origin.getZ() + 4.0, 0.0F, 62.0F)));
        step("bigfireball: from above shot", 5, mc -> {
            screenshot(mc, "bigfireball_13_from_above");
            mc.options.hideGui = false;
            server(mc, (level, player) -> {
                player.getAbilities().flying = false;
                player.getAbilities().mayfly = false;
                player.onUpdateAbilities();
            });
        });
    }
}
