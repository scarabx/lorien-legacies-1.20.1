package net.scarab.lorienlegacies.autotest;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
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
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import static net.scarab.lorienlegacies.autotest.LorienAutotest.*;

/**
 * Piece 9 measured (the user, 5 Dec 2026: "all sizes must burn ground and scale according to size of fireball
 * explosion"; "you test the list of 20"). A ball thrown at once, one half grown and one full grown, each
 * thrown at a fresh grass floor, char round where they burst as far as their blast reaches: 2 blocks times
 * the ball's size, with a ragged edge between about 60 and 102 % of that, each further than the last. A
 * full-grown ball bursting on a pig high in the air chars nothing; on a pig low over the ground it chars only
 * the ground within its reach of the burst. In adventure mode nothing chars. Distances are from the burst
 * point to the centre of each charred block, worked out from the ball's last tick as the ball itself does.
 * Screenshots: charring_1_normal .. charring_6_adventure, each from above.
 */
final class CharringScenario {
    private static final int LENGTH = 30;
    /** Throws at the ground look this far down: it is met about 12 blocks ahead. */
    private static final float GROUND_PITCH = 8.0F;
    /** The pigs float this far ahead. */
    private static final int PIG_Z = 14;
    /** The farthest a blast's ragged edge reaches, as a share of its radius (Scorch's waves at their peaks). */
    private static final double EDGE_MAX = 0.8 + 0.09 + 0.07 + 0.04 + 0.025;

    private static final Map<String, Mob> PIGS = new ConcurrentHashMap<>();
    private static final Map<String, AABB> BODIES = new ConcurrentHashMap<>();
    private static final Map<String, Vec3> BURSTS = new ConcurrentHashMap<>();
    /** The ball being followed, and where it was and how it moved at the end of its last whole tick. */
    private static volatile LumenFireball tracked;
    private static volatile Vec3 lastFrom;
    private static volatile Vec3 lastMove;

    private CharringScenario() {
    }

    private static FireballCast serverCast(ServerPlayer player) {
        return Legacies.data(player).fireball;
    }

    private static FireballCast clientCast(Minecraft mc) {
        return Legacies.data(mc.player).fireball;
    }

    private static ServerPlayer serverPlayer(Minecraft mc) {
        return mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
    }

    private static void click(String name) {
        step(name + ": press", 0, mc -> mc.options.keyAttack.setDown(true));
        step(name + ": release", 1, mc -> mc.options.keyAttack.setDown(false));
    }

    /** At the end of every server tick: finds the thrown ball and notes where it is while it flies. */
    private static void watch(MinecraftServer server) {
        LumenFireball ball = tracked;
        if (ball == null) {
            List<LumenFireball> balls = server.overworld().getEntitiesOfClass(LumenFireball.class, new AABB(origin).inflate(48.0));
            if (balls.isEmpty()) {
                return;
            }
            ball = balls.get(0);
            tracked = ball;
        }
        if (!ball.isRemoved()) {
            lastFrom = ball.position();
            lastMove = ball.getDeltaMovement();
        }
    }

    /**
     * Where the followed ball burst: what it met first on its last tick, a block or (if given) the pig's body,
     * worked out as LumenFireball.fly does.
     */
    private static @Nullable Vec3 burst(ServerLevel level, @Nullable AABB body) {
        LumenFireball ball = tracked;
        Vec3 from = lastFrom;
        Vec3 move = lastMove;
        if (ball == null || from == null || move == null) {
            return null;
        }
        Vec3 to = from.add(move);
        Vec3 at = null;
        double first = Double.MAX_VALUE;
        BlockHitResult block = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, ball));
        if (block.getType() != HitResult.Type.MISS) {
            at = block.getLocation();
            first = from.distanceTo(at);
        }
        if (body != null) {
            double size = ball.size();
            Optional<Vec3> hit = body.inflate(0.2 * size).clip(from, to);
            if (hit.isEmpty()) {
                hit = body.inflate(LumenFireball.NEAR * size).clip(from, to);
            }
            if (hit.isEmpty() && body.inflate(LumenFireball.NEAR * size).contains(from)) {
                hit = Optional.of(from);
            }
            if (hit.isPresent() && from.distanceTo(hit.get()) < first) {
                at = hit.get();
            }
        }
        return at;
    }

    private static boolean charred(BlockState state) {
        return state.is(ModContent.CHARRED_EARTH) || state.is(ModContent.SCORCHED_STONE) || state.is(ModContent.CHARRED_LOG)
                || state.is(ModContent.CHARRED_PLANKS);
    }

    /** Counts the charred blocks of the range, and how far the farthest is from {@code at}; kept under the round's name. */
    private static void measure(ServerLevel level, String round, @Nullable Vec3 at) {
        int n = 0;
        double far = 0.0;
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-6, -1, -8), origin.offset(6, 14, LENGTH))) {
            if (charred(level.getBlockState(pos))) {
                n++;
                if (at != null) {
                    far = Math.max(far, Vec3.atCenterOf(pos).distanceTo(at));
                }
            }
        }
        NUM.put(round + " count", (double) n);
        NUM.put(round + " far", far);
        NUM.put(round + " size", (double) tracked.size());
        if (at != null) {
            BURSTS.put(round, at);
        }
    }

    /** A fresh grass floor ahead, the stone pad again, nothing left of the last round; the player back on the pad. */
    private static void floor(ServerLevel level, ServerPlayer player, float pitch) {
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = 4; dz <= LENGTH; dz++) {
                level.setBlock(origin.offset(dx, -1, dz), Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
                for (int dy = 0; dy <= 14; dy++) {
                    level.setBlock(origin.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                level.setBlock(origin.offset(dx, -1, dz), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        level.getEntitiesOfClass(ItemEntity.class, new AABB(origin).inflate(48.0)).forEach(e -> e.discard());
        level.getEntitiesOfClass(LumenFireball.class, new AABB(origin).inflate(48.0)).forEach(e -> e.discard());
        PIGS.values().forEach(e -> e.discard());
        PIGS.clear();
        tracked = null;
        lastFrom = null;
        lastMove = null;
        player.getAbilities().flying = false;
        player.getAbilities().mayfly = false;
        player.onUpdateAbilities();
        player.setHealth(player.getMaxHealth());
        LegacyData data = Legacies.data(player);
        data.setExhausted(false);
        data.setStamina(StaminaRules.MAX);
        player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, pitch);
    }

    /** A still pig floating with its feet {@code feet} blocks over the floor, {@link #PIG_Z} ahead. */
    private static void spawnPig(ServerLevel level, String round, double feet) {
        Mob pig = EntityType.PIG.create(level);
        pig.moveTo(origin.getX() + 0.5, origin.getY() + feet, origin.getZ() + PIG_Z + 0.5, 180.0F, 0.0F);
        pig.setNoAi(true);
        pig.setNoGravity(true);
        pig.setPersistenceRequired();
        level.addFreshEntity(pig);
        PIGS.put(round, pig);
        BODIES.put(round, pig.getBoundingBox());
    }

    /** Looking from the eyes at the middle of a pig with its feet {@code feet} up. */
    private static float pitchAtPig(double feet) {
        double rise = feet + 0.45 - 1.62;
        return (float) -Math.toDegrees(Math.atan2(rise, PIG_Z));
    }

    /** Conjures, holds the ball {@code growTicks} on the hand (0: throws it at once), throws, and waits for the burst. */
    private static void throwBall(String round, int growTicks) {
        click("charring: conjure the " + round + " ball");
        waitUntil("charring: the " + round + " ball hovers", 40, mc -> clientCast(mc).phase() == FireballCast.Phase.HOVER);
        if (growTicks > 0) {
            waitUntil("charring: the " + round + " ball grows", growTicks + 40, mc -> serverCast(serverPlayer(mc)).charge() >= growTicks);
        }
        click("charring: throw the " + round + " ball");
        waitUntil("charring: the " + round + " ball bursts", 80, mc -> tracked != null && tracked.isRemoved());
    }

    /** From above, flying: the charred patch round the burst. */
    private static void shotFromAbove(String name) {
        step("charring: up for " + name, 12, mc -> server(mc, (level, player) -> {
            player.getAbilities().mayfly = true;
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            player.connection.teleport(origin.getX() + 0.5, origin.getY() + 11.0, origin.getZ() + 4.0, 0.0F, 58.0F);
        }));
        step("charring: " + name, 6, mc -> screenshot(mc, name));
    }

    private static void groundRound(String round, int growTicks, String shot) {
        step("charring: " + round + ": set up", 2, mc -> server(mc, (level, player) -> floor(level, player, GROUND_PITCH)));
        throwBall(round, growTicks);
        waitUntil("charring: " + round + ": the fire has burned out", 300, mc -> !BlockFire.busy(mc.getSingleplayerServer().overworld()));
        step("charring: " + round + ": measure", 1, mc -> server(mc, (level, player) -> {
            Vec3 at = burst(level, null);
            measure(level, round, at);
            double size = NUM.get(round + " size");
            double radius = Incineration.RADIUS * size;
            int count = NUM.get(round + " count").intValue();
            double far = NUM.get(round + " far");
            check(round + ": it burst on the ground ahead (" + (at == null ? "nowhere" : fmt(at.y - origin.getY()) + " up, "
                    + fmt(at.z - origin.getZ()) + " ahead") + ")", at != null && Math.abs(at.y - origin.getY()) < 0.01
                    && at.z - origin.getZ() > 8.0 && at.z - origin.getZ() < 18.0);
            check(round + ": a ball of size " + fmt(size) + " chars the ground round its burst (" + count + " blocks)", count >= 3);
            check(round + ": no further than its blast of " + fmt(radius) + " reaches (farthest " + fmt(far) + ", edge at most "
                    + fmt(radius * EDGE_MAX) + ")", far <= radius * EDGE_MAX + 0.01);
            check(round + ": and most of the way to it (farthest " + fmt(far) + ", at least " + fmt(radius * 0.5) + ")", far >= radius * 0.5);
        }));
        shotFromAbove(shot);
    }

    private static void pigRound(String round, double feet, String shot) {
        step("charring: " + round + ": set up", 2, mc -> server(mc, (level, player) -> {
            floor(level, player, pitchAtPig(feet));
            spawnPig(level, round, feet);
        }));
        throwBall(round, FireballCast.GROW_TICKS);
        waitUntil("charring: " + round + ": the fire has burned out", 300, mc -> !BlockFire.busy(mc.getSingleplayerServer().overworld()));
        step("charring: " + round + ": measure", 1, mc -> server(mc, (level, player) -> {
            Vec3 at = burst(level, BODIES.get(round));
            measure(level, round, at);
            check(round + ": the full-grown ball burst on the pig, " + (at == null ? "nowhere" : fmt(at.y - origin.getY()) + " blocks up"),
                    at != null && at.y - origin.getY() > 1.5 && PIGS.get(round).isDeadOrDying());
        }));
        shotFromAbove(shot);
    }

    static void build() {
        step("charring: set up", 5, mc -> {
            PIGS.clear();
            BODIES.clear();
            BURSTS.clear();
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui = true;
            server(mc, (level, player) -> {
                buildRange(level, player, LENGTH);
                LegacyData data = Legacies.data(player);
                data.add(Legacy.LUMEN);
                data.setOn(Ability.LUMEN_PYROKINESIS, true);
            });
            serverTick = CharringScenario::watch;
        });
        waitUntil("charring: Pyrokinesis chosen on the client", 200, mc -> Legacies.data(mc.player).isOn(Ability.LUMEN_PYROKINESIS));

        // --- three sizes at the ground: each chars as far as its blast reaches, each further than the last
        groundRound("normal", 0, "charring_1_normal");
        groundRound("half grown", FireballCast.GROW_TICKS / 2, "charring_2_half");
        groundRound("full grown", FireballCast.GROW_TICKS, "charring_3_full");
        step("charring: the sizes compared", 0, mc -> {
            double n = NUM.get("normal size");
            double h = NUM.get("half grown size");
            double f = NUM.get("full grown size");
            check("thrown at once, the normal ball (" + fmt(n) + "): a blast of " + fmt(Incineration.RADIUS * n), n < 1.03);
            check("half grown (" + fmt(h) + "): a blast of " + fmt(Incineration.RADIUS * h), h > 1.6 && h < 1.95);
            check("full grown (" + fmt(f) + "): a blast of " + fmt(Incineration.RADIUS * f), Math.abs(f - FireballCast.MAX_SIZE) < 0.01);
            check("each reaches further: farthest charred " + fmt(NUM.get("normal far")) + ", " + fmt(NUM.get("half grown far"))
                    + ", " + fmt(NUM.get("full grown far")), NUM.get("normal far") < NUM.get("half grown far")
                    && NUM.get("half grown far") < NUM.get("full grown far"));
            check("and chars more: " + NUM.get("normal count").intValue() + ", " + NUM.get("half grown count").intValue() + ", "
                    + NUM.get("full grown count").intValue() + " blocks", NUM.get("normal count") < NUM.get("half grown count")
                    && NUM.get("half grown count") < NUM.get("full grown count"));
        });

        // --- a full-grown ball bursting on a pig in the air: only ground within its reach chars
        pigRound("high pig", 8.0, "charring_4_high_pig");
        step("charring: high pig checks", 0, mc -> check("a pig 8 blocks up: the ground is out of the blast's reach, nothing chars ("
                + NUM.get("high pig count").intValue() + " blocks)", NUM.get("high pig count") == 0.0));
        pigRound("low pig", 2.0, "charring_5_low_pig");
        step("charring: low pig checks", 0, mc -> {
            double radius = Incineration.RADIUS * NUM.get("low pig size");
            int count = NUM.get("low pig count").intValue();
            Vec3 at = BURSTS.get("low pig");
            check("a pig 2 blocks up: the ground under the burst chars (" + count + " blocks, the burst "
                    + (at == null ? "unknown" : fmt(at.y - origin.getY()) + " up") + ")", count > 0);
            check("only within the blast's reach of the burst (farthest " + fmt(NUM.get("low pig far")) + ", edge at most "
                    + fmt(radius * EDGE_MAX) + ")", NUM.get("low pig far") <= radius * EDGE_MAX + 0.01);
            check("less than the same ball on the ground (" + count + ", " + NUM.get("full grown count").intValue() + ")",
                    count < NUM.get("full grown count"));
        });

        // --- adventure mode: the ball bursts, nothing chars
        step("charring: adventure", 0, mc -> server(mc, (level, player) -> player.setGameMode(GameType.ADVENTURE)));
        groundRoundAdventure();

        step("charring: done", 0, mc -> {
            serverTick = null;
            mc.options.hideGui = false;
            server(mc, (level, player) -> {
                player.getAbilities().flying = false;
                player.getAbilities().mayfly = false;
                player.onUpdateAbilities();
                player.setGameMode(GameType.SURVIVAL);
                LegacyData data = Legacies.data(player);
                data.setOn(Ability.LUMEN_PYROKINESIS, false);
                data.remove(Legacy.LUMEN);
                data.setStamina(StaminaRules.MAX);
                player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, 0.0F);
            });
        });
    }

    private static void groundRoundAdventure() {
        String round = "adventure";
        step("charring: adventure: set up", 2, mc -> server(mc, (level, player) -> floor(level, player, GROUND_PITCH)));
        throwBall(round, FireballCast.GROW_TICKS);
        step("charring: adventure: measure", 1, mc -> server(mc, (level, player) -> {
            Vec3 at = burst(level, null);
            measure(level, round, at);
            check("in adventure mode the full-grown ball still bursts on the ground (" + (at == null ? "nowhere" : fmt(at.z - origin.getZ()) + " ahead") + ")",
                    at != null && Math.abs(at.y - origin.getY()) < 0.01);
            check("and chars nothing (" + NUM.get("adventure count").intValue() + " blocks)", NUM.get("adventure count") == 0.0);
            check("the grass where it burst is grass", at != null && level.getBlockState(BlockPos.containing(at).below()).is(Blocks.GRASS_BLOCK));
        }));
        shotFromAbove("charring_6_adventure");
    }
}
