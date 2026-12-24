package net.scarab.lorienlegacies.client.tutorial;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * How each legacy is gained (REBORN_PLAN.md, piece 17). Every scene tells the same story on the same clock, so one
 * teaches them all: the danger, two hearts (a close call), the legacy stirring, the 30-second wait while the hearts
 * come back, the danger again, and the wake, then what the legacy does now. Lumen's is in {@link LumenScenes} and
 * uses the same steps. In the scene's units: a block each, the floor's top at y 0, x to your right, z towards you.
 */
final class GainScenes {
    private static final float RIGHT = -90.0F;
    private static final float LEFT = 90.0F;
    private static final float FRONT = 0.0F;
    /** The shared clock (ticks): the close call, the stirring, the wait, the wake, and what it does now. */
    /** The gain scenes play at three quarters of the use scenes' pace (the user, 24 Dec 2026: too fast). */
    static final float PACE = 0.75F;
    static final int CLOSE_CALL = 78;
    static final int STIRS = 108;
    static final int WAITS = 160;
    static final int WAKES = 308;
    static final int NOW = 318;

    private GainScenes() {
    }

    // ================================================================== the shared story

    /** A gain scene for {@code legacy}: its title, the hearts, and its first line (what nearly kills you). */
    static Script scene(Legacy legacy, ClientLevel level) {
        Script script = new Script("gain." + legacy.id, legacy, level,
                Component.translatable("tutorial.lorienlegacies.title.gain", legacy.displayName()));
        script.stage.heartsOn = true;
        script.line(0, key(legacy, "1"));
        script.pace = PACE;
        return script;
    }

    static String key(Legacy legacy, String part) {
        return "tutorial.lorienlegacies.gain." + legacy.id + "." + part;
    }

    /** Two hearts or less, and alive: a close call. */
    static void closeCall(Script script, int at) {
        script.line(at, "tutorial.lorienlegacies.gain.close_call");
    }

    /** Nothing yet: the legacy stirs, faintly (piece 16); the next try is likelier. */
    static void stirs(Script script, int at) {
        Stage stage = script.stage;
        script.at(at, () -> {
            stage.stir(1.0F / 3.0F);
            stage.aura = 0.35F;
        });
        script.line(at + 2, "tutorial.lorienlegacies.gain.stirs");
    }

    /** 30 seconds before a close call counts again for it, the clock counting down and the hearts coming back. */
    static void waits(Script script, int at) {
        Stage stage = script.stage;
        script.line(at, "tutorial.lorienlegacies.gain.wait");
        script.during(at + 4, at + 76, t -> {
            stage.clock = 30.0F * (1.0F - (t - at - 4) / 72.0F);
            stage.health = Math.min(20.0F, stage.health + 0.25F);
        });
        script.at(at + 77, () -> stage.clock = -1.0F);
    }

    /** Two hearts again, and this time it wakes. */
    static void wakes(Script script, int at) {
        Stage stage = script.stage;
        script.at(at, () -> {
            stage.burst();
            stage.aura = 0.0F;
        });
        script.line(at, yours(stage.legacy));
    }

    static Component yours(Legacy legacy) {
        return Component.translatable("tutorial.lorienlegacies.gain.yours", legacy.displayName());
    }

    /** What it does now, said, the hearts coming back at {@code heal} a tick; the hearts go at {@code end}. */
    static void now(Script script, int at, float heal, int end) {
        Stage stage = script.stage;
        script.line(at, key(stage.legacy, "now"));
        script.during(WAKES + 4, WAKES + 40, t -> stage.health = Math.min(20.0F, stage.health + heal));
        script.at(end, () -> stage.heartsOn = false);
        script.length(end + 20);
    }

    /** Hits on the figure every {@code period} ticks from {@code from}, two health each, the foes swinging in turn. */
    static void hits(Script script, Stage.Actor me, List<Stage.Actor> foes, int from, int count, int period) {
        Stage stage = script.stage;
        for (int i = 0; i < count; i++) {
            Stage.Actor foe = foes.isEmpty() ? null : foes.get(i % foes.size());
            script.at(from + i * period, () -> {
                if (foe != null) {
                    foe.swing();
                }
                me.hurt();
                stage.health = Math.max(0.0F, stage.health - 2.0F);
            });
        }
    }

    /** The figure swings at {@code foes} and kills them one after another from {@code from}, 6 ticks apart. */
    static void fightsOff(Script script, Stage.Actor me, List<Stage.Actor> foes, int from) {
        for (int i = 0; i < foes.size(); i++) {
            Stage.Actor foe = foes.get(i);
            int at = from + i * 6;
            script.at(at, me::swing);
            script.at(at + 2, foe::die);
        }
    }

    private static Stage.Actor zombie(Stage stage, float x, float z, float yaw, boolean shown) {
        Stage.Actor zombie = stage.mob(EntityType.ZOMBIE, x, 0.0F, z, yaw);
        zombie.shown = shown;
        return zombie;
    }

    private static void show(Script script, int at, List<Stage.Actor> actors) {
        script.at(at, () -> actors.forEach(actor -> actor.shown = true));
    }

    /** The yaw that faces from (x, z) towards (tx, tz). */
    private static float towards(float x, float z, float tx, float tz) {
        return (float) Math.toDegrees(Math.atan2(-(tx - x), tz - z));
    }

    // ================================================================== without a fight

    /** Into a pool, under, drowning, out; under again, and it wakes: no bubbles, and the hearts stop falling. */
    static Script submari(ClientLevel level) {
        Script script = scene(Legacy.SUBMARI, level);
        Stage stage = script.stage;
        pool(stage);
        Stage.Actor me = stage.figure(-2.2F, 0.0F, 0.1F, RIGHT);
        intoThePool(script, me, 10);
        script.every(34, 78, 3, () -> stage.bubbles(me.x, me.y + 1.6F, me.z, 2));
        hits(script, me, List.of(), 40, 8, 5);
        closeCall(script, CLOSE_CALL);
        script.walk(me, 84, 92, -0.2F, 0.9F, 0.1F);
        script.walk(me, 93, 98, -0.5F, 1.0F, 0.1F);
        script.walk(me, 99, 106, -2.0F, 0.0F, 0.1F);
        stirs(script, STIRS);
        waits(script, WAITS);
        script.at(WAITS, () -> me.face(RIGHT));
        intoThePool(script, me, 240);
        script.every(264, 306, 3, () -> stage.bubbles(me.x, me.y + 1.6F, me.z, 2));
        hits(script, me, List.of(), 268, 8, 5);
        wakes(script, WAKES);
        // calm under the water: it breathes
        script.at(316, () -> me.face(FRONT));
        script.during(316, 380, t -> me.moveTo(0.6F, -1.0F + 0.06F * Mth.sin((t - 316) * 0.15F), 0.1F));
        now(script, NOW, 0.15F, 380);
        return script;
    }

    /** A pool two deep at x 0 to 1, between stone brick rims, on a stone floor (Submari). */
    static void pool(Stage stage) {
        LumenScenes.floor(stage, Blocks.STONE.defaultBlockState(), 0, 1);
        for (int x = 0; x <= 1; x++) {
            for (int z = -1; z <= 0; z++) {
                stage.block(Blocks.STONE.defaultBlockState(), x, -2, z);
                stage.water(x, -1, z);
                stage.water(x, 0, z);
            }
        }
        for (int z = -1; z <= 0; z++) {
            stage.block(Blocks.STONE_BRICKS.defaultBlockState(), -1, 0, z);
            stage.block(Blocks.STONE_BRICKS.defaultBlockState(), 2, 0, z);
        }
    }

    /** From the left, up onto the rim and into the pool, sinking to its floor by {@code from + 34}. */
    static void intoThePool(Script script, Stage.Actor me, int from) {
        script.walk(me, from, from + 8, -1.6F, 0.0F, 0.1F);
        script.walk(me, from + 9, from + 14, -0.5F, 1.0F, 0.1F);
        script.walk(me, from + 15, from + 22, 0.6F, 0.4F, 0.1F);
        script.walk(me, from + 23, from + 34, 0.6F, -1.0F, 0.1F);
        script.at(from + 23, () -> script.stage.bubbles(0.6F, 0.6F, 0.1F, 8));
    }

    /** Into powder snow up to its head, frost creeping over it, its hearts frozen; again, and the cold cannot touch it. */
    static Script glacen(ClientLevel level) {
        Script script = scene(Legacy.GLACEN, level);
        Stage stage = script.stage;
        LumenScenes.floor(stage, Blocks.STONE.defaultBlockState(), 0, 1);
        BlockState snow = Blocks.POWDER_SNOW.defaultBlockState();
        for (int x = 0; x <= 1; x++) {
            for (int z = -1; z <= 0; z++) {
                stage.block(snow, x, -1, z);
                stage.block(snow, x, 0, z);
            }
        }
        Stage.Actor me = stage.figure(-2.2F, 0.0F, 0.1F, RIGHT);
        intoTheSnow(script, me, 10);
        script.at(36, () -> {
            stage.frozenHearts = true;
            me.frost = 1.0F;
        });
        script.every(34, 78, 4, () -> stage.snow(me.x, me.y + 1.6F, me.z, 1.4F, 2));
        hits(script, me, List.of(), 42, 8, 5);
        closeCall(script, CLOSE_CALL);
        outOfTheSnow(script, me, 84);
        script.at(100, () -> me.frost = 0.0F);
        script.at(104, () -> stage.frozenHearts = false);
        stirs(script, STIRS);
        waits(script, WAITS);
        script.at(WAITS, () -> me.face(RIGHT));
        intoTheSnow(script, me, 240);
        script.at(264, () -> {
            stage.frozenHearts = true;
            me.frost = 1.0F;
        });
        script.every(264, 306, 4, () -> stage.snow(me.x, me.y + 1.6F, me.z, 1.4F, 2));
        hits(script, me, List.of(), 270, 8, 5);
        wakes(script, WAKES);
        // the frost melts away: it never freezes
        script.at(WAKES + 2, () -> {
            me.frost = 0.0F;
            stage.frozenHearts = false;
        });
        outOfTheSnow(script, me, 340);
        script.at(364, () -> me.face(FRONT));
        now(script, NOW, 0.3F, 380);
        return script;
    }

    private static void intoTheSnow(Script script, Stage.Actor me, int from) {
        script.walk(me, from, from + 10, -0.9F, 0.0F, 0.1F);
        script.walk(me, from + 11, from + 16, -0.3F, 1.0F, 0.1F);
        script.walk(me, from + 17, from + 22, 0.6F, 1.0F, 0.1F);
        script.walk(me, from + 23, from + 36, 0.6F, -0.5F, 0.1F);
    }

    private static void outOfTheSnow(Script script, Stage.Actor me, int from) {
        script.at(from, () -> me.face(LEFT));
        script.walk(me, from, from + 8, 0.6F, 1.0F, 0.1F);
        script.walk(me, from + 9, from + 12, -0.3F, 1.0F, 0.1F);
        script.walk(me, from + 13, from + 20, -1.6F, 0.0F, 0.1F);
    }

    /** Sand falls on it and buries it; it digs out. Again, and it wakes: Intangibility, and it walks out through the sand. */
    static Script pondus(ClientLevel level) {
        Script script = scene(Legacy.PONDUS, level);
        Stage stage = script.stage;
        LumenScenes.floor(stage, Blocks.SANDSTONE.defaultBlockState());
        BlockState sand = Blocks.SAND.defaultBlockState();
        stage.block(sand, 0, 0, -1);
        stage.block(sand, 1, 0, -1);
        stage.block(sand, 0, 1, -1);
        Stage.Actor me = stage.figure(-2.2F, 0.0F, 0.1F, RIGHT);
        script.walk(me, 10, 24, 0.5F, 0.0F, 0.1F);
        List<Stage.Prop> first = new ArrayList<>();
        script.at(26, () -> buried(stage, first));
        hits(script, me, List.of(), 40, 8, 5);
        closeCall(script, CLOSE_CALL);
        // it digs its way out
        script.at(84, () -> me.face(LEFT));
        for (int i = 0; i < 3; i++) {
            int at = 84 + i * 5;
            int which = i;
            script.at(at, me::swing);
            script.at(at + 2, () -> {
                Stage.Prop block = first.get(which);
                block.remove();
                stage.dust(block.x, block.y, block.z, block.x + 1, block.y + 1, block.z + 1, 0xDBD3A0, 6);
            });
        }
        script.walk(me, 100, 108, -2.0F, 0.0F, 0.1F);
        stirs(script, STIRS);
        waits(script, WAITS);
        script.at(WAITS, () -> me.face(RIGHT));
        script.walk(me, 244, 256, 0.5F, 0.0F, 0.1F);
        script.at(258, () -> buried(stage, new ArrayList<>()));
        hits(script, me, List.of(), 270, 8, 5);
        wakes(script, WAKES);
        // Intangibility: it walks out through the sand
        script.at(316, () -> stage.picture(Ability.PONDUS_INTANGIBILITY.icon()));
        script.at(324, () -> me.face(RIGHT));
        script.walk(me, 326, 352, 2.3F, 0.0F, 0.1F);
        script.at(360, () -> me.face(FRONT));
        now(script, NOW, 0.6F, 380);
        return script;
    }

    /**
     * Sand falling round the figure where it stands (x 0), burying it. {@code into} gets the blocks in the order it
     * digs them away: the one over its head, the one it stands in, the one to its left (the one to its right stays).
     */
    private static void buried(Stage stage, List<Stage.Prop> into) {
        BlockState sand = Blocks.SAND.defaultBlockState();
        // x, where it lands, where it starts, how long it falls
        float[][] cells = {{0, 1, 6.5F, 13}, {0, 0, 5.0F, 10}, {-1, 0, 5.5F, 11}, {1, 0, 6.0F, 12}};
        for (float[] cell : cells) {
            Stage.Prop block = stage.block(sand, cell[0], cell[2], 0);
            block.fallTo(cell[1], (int) cell[3]);
            into.add(block);
        }
    }

    /**
     * Up a pillar and off it: a fall that would kill you counts while you fall (piece 12). It stirs, and the fall
     * kills you; the second time it wakes in the air, and you fly.
     */
    static Script avex(ClientLevel level) {
        Script script = scene(Legacy.AVEX, level);
        Stage stage = script.stage;
        LumenScenes.floor(stage, Blocks.GRASS_BLOCK.defaultBlockState());
        BlockState ladder = Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.WEST);
        for (int y = 0; y <= 2; y++) {
            stage.block(Blocks.STONE_BRICKS.defaultBlockState(), 1, y, 0);
            stage.block(Blocks.STONE_BRICKS.defaultBlockState(), 1, y, -1);
            stage.block(ladder, 0, y, 0);
        }
        Stage.Actor me = stage.figure(-1.8F, 0.0F, 0.5F, RIGHT);
        upAndOff(script, me, 8, 14);
        script.line(58, key(Legacy.AVEX, "2"));
        script.at(64, () -> {
            stage.stir(1.0F / 3.0F);
            stage.aura = 0.35F;
        });
        script.at(72, () -> {
            stage.health = 0.0F;
            me.die();
        });
        script.line(84, key(Legacy.AVEX, "3"));
        script.at(116, () -> {
            me.revive(-1.8F, 0.0F, 0.5F);
            me.face(RIGHT);
            stage.health = 20.0F;
        });
        script.line(120, "tutorial.lorienlegacies.gain.stirs");
        waits(script, WAITS);
        // it wakes in the air, before the ground, and flies
        upAndOff(script, me, 244, 6);
        wakes(script, 300);
        script.walk(me, 302, 312, 2.7F, 1.2F, 1.2F);
        script.line(312, key(Legacy.AVEX, "now"));
        script.at(314, () -> me.face(LEFT));
        script.walk(me, 316, 344, -0.6F, 1.4F, 1.2F);
        script.walk(me, 345, 368, -1.8F, 0.0F, 0.6F);
        script.at(372, () -> me.face(FRONT));
        script.during(304, 340, t -> stage.health = Math.min(20.0F, stage.health + 0.2F));
        script.at(384, () -> stage.heartsOn = false);
        script.length(404);
        return script;
    }

    /**
     * Up the ladder, over the top and off the far edge, falling from {@code from + 50} for {@code falling} ticks (14
     * reach the ground).
     */
    private static void upAndOff(Script script, Stage.Actor me, int from, int falling) {
        script.walk(me, from, from + 8, 0.45F, 0.0F, 0.5F);
        script.walk(me, from + 9, from + 36, 0.45F, 3.0F, 0.5F);
        script.walk(me, from + 37, from + 42, 1.4F, 3.0F, 0.5F);
        script.walk(me, from + 43, from + 49, 2.2F, 3.0F, 0.5F);
        script.during(from + 50, from + 50 + falling, t -> {
            float k = (t - from - 50) / 14.0F;
            me.moveTo(2.2F + 0.4F * k, 3.0F * (1.0F - k * k), 0.5F);
        });
    }

    /** A creeper walks up and blows up beside it. Again, and it wakes: a stone thrown with Charge blows up a zombie. */
    static Script kineticDetonation(ClientLevel level) {
        Script script = scene(Legacy.KINETIC_DETONATION, level);
        Stage stage = script.stage;
        LumenScenes.floor(stage, Blocks.GRASS_BLOCK.defaultBlockState());
        Stage.Actor me = stage.figure(-0.9F, 0.0F, 0.1F, RIGHT);
        Stage.Actor first = stage.mob(EntityType.CREEPER, 2.8F, 0.0F, 0.1F, LEFT);
        Stage.Actor second = stage.mob(EntityType.CREEPER, 2.8F, 0.0F, 0.1F, LEFT);
        second.shown = false;
        creeper(script, me, first, 12);
        closeCall(script, CLOSE_CALL);
        stirs(script, STIRS);
        waits(script, WAITS);
        script.walk(me, 228, 236, -0.9F, 0.0F, 0.1F);
        script.at(238, () -> second.shown = true);
        creeper(script, me, second, 244);
        wakes(script, WAKES);
        // Charge: a stone thrown blows up where it lands
        Stage.Actor zombie = zombie(stage, 2.8F, 0.1F, LEFT, false);
        script.at(316, () -> stage.picture(Ability.KINETIC_CHARGE.icon()));
        script.at(320, () -> zombie.shown = true);
        script.walk(zombie, 322, 344, 1.6F, 0.0F, 0.1F);
        script.at(338, () -> stage.throwBlock(Blocks.COBBLESTONE.defaultBlockState(), me, new Vector3f(1.6F, 0.6F, 0.1F), 10));
        script.at(348, () -> {
            stage.explode(1.6F, 0.6F, 0.1F);
            zombie.die();
        });
        now(script, NOW, 0.6F, 380);
        return script;
    }

    /** A creeper walks up from {@code from}, hisses, and blows up beside the figure, throwing it back to two hearts. */
    private static void creeper(Script script, Stage.Actor me, Stage.Actor creeper, int from) {
        Stage stage = script.stage;
        script.walk(creeper, from, from + 28, 0.7F, 0.0F, 0.1F);
        script.every(from + 30, from + 44, 3, () -> stage.sparkle(0.7F, 0.4F, 0.1F, 0xFFFFFF, 3));
        script.at(from + 46, () -> {
            creeper.shown = false;
            stage.explode(0.7F, 0.6F, 0.1F);
            me.hurt();
            stage.health = 4.0F;
        });
        script.walk(me, from + 46, from + 52, -2.1F, 0.0F, 0.1F);
    }

    // ================================================================== fights

    /** Chased by zombies, it runs, and they catch it. Again, and it wakes: it is gone in a streak. */
    static Script accelix(ClientLevel level) {
        Script script = scene(Legacy.ACCELIX, level);
        Stage stage = script.stage;
        LumenScenes.floor(stage, Blocks.GRASS_BLOCK.defaultBlockState());
        Stage.Actor me = stage.figure(1.6F, 0.0F, 0.1F, LEFT);
        List<Stage.Actor> first = List.of(zombie(stage, 2.9F, -0.5F, LEFT, true), zombie(stage, 3.0F, 0.7F, LEFT, true));
        List<Stage.Actor> second = List.of(zombie(stage, 2.9F, -0.5F, LEFT, false), zombie(stage, 3.0F, 0.7F, LEFT, false));
        chase(script, me, first, 10);
        closeCall(script, CLOSE_CALL);
        fightsOff(script, me, first, 84);
        stirs(script, STIRS);
        waits(script, WAITS);
        script.at(172, () -> me.face(RIGHT));
        script.at(82, () -> {
            me.running = false;
            me.face(RIGHT);
        });
        script.walk(me, 174, 204, 1.6F, 0.0F, 0.1F);
        script.at(206, () -> me.face(LEFT));
        show(script, 236, second);
        chase(script, me, second, 240);
        wakes(script, WAKES);
        // superspeed: between them and away, too fast to catch
        script.at(314, () -> {
            me.running = false;
            me.face(RIGHT);
        });
        script.during(316, 322, t -> {
            me.moveTo(Mth.lerp((t - 315) / 7.0F, -2.4F, 2.5F), 0.0F, 0.1F);
            stage.streak(me, Legacy.ACCELIX.color);
        });
        script.at(326, () -> second.forEach(zombie -> zombie.face(RIGHT)));
        script.walk(second.get(0), 328, 370, -0.6F, 0.0F, -0.5F);
        script.walk(second.get(1), 330, 370, -0.6F, 0.0F, 0.7F);
        script.at(340, () -> me.face(FRONT));
        now(script, NOW, 0.6F, 380);
        return script;
    }

    /**
     * It runs left from {@code from}, dust at its heels, the zombies after it; at the edge it keeps running on the
     * spot (the user, 24 Dec 2026: it stopped there) and they catch it, hitting it from behind.
     */
    private static void chase(Script script, Stage.Actor me, List<Stage.Actor> zombies, int from) {
        Stage stage = script.stage;
        script.walk(me, from, from + 24, -2.4F, 0.0F, 0.1F);
        script.at(from + 24, () -> me.running = true);
        script.every(from, from + 70, 2, () -> {
            if (from + 24 > script.time() || me.running) {
                stage.dust(me.x - 0.2F, 0.0F, me.z - 0.2F, me.x + 0.2F, 0.2F, me.z + 0.2F, 0x8A7356, 1);
            }
        });
        script.walk(zombies.get(0), from + 2, from + 30, -1.4F, 0.0F, -0.5F);
        script.walk(zombies.get(1), from + 4, from + 32, -1.3F, 0.0F, 0.7F);
        hits(script, me, zombies, from + 32, 8, 5);
    }

    /** Hemmed in a corner by walls and zombies. Again, and it wakes: Invisibility, and they lose it. */
    static Script novis(ClientLevel level) {
        Script script = scene(Legacy.NOVIS, level);
        Stage stage = script.stage;
        LumenScenes.floor(stage, Blocks.STONE.defaultBlockState());
        BlockState wall = Blocks.STONE_BRICKS.defaultBlockState();
        for (int y = 0; y <= 1; y++) {
            stage.block(wall, -3, y, 0);
            stage.block(wall, -3, y, -1);
            stage.block(wall, -2, y, -1);
        }
        Stage.Actor me = stage.figure(-1.5F, 0.0F, 0.35F, RIGHT);
        List<Stage.Actor> first = hemmers(stage, true);
        List<Stage.Actor> second = hemmers(stage, false);
        hemIn(script, me, first, 10);
        closeCall(script, CLOSE_CALL);
        fightsOff(script, me, first, 84);
        stirs(script, STIRS);
        waits(script, WAITS);
        show(script, 236, second);
        hemIn(script, me, second, 238);
        wakes(script, WAKES);
        // Invisibility: gone, and they look round for it
        script.at(314, () -> stage.picture(Ability.NOVIS_INVISIBILITY.icon()));
        script.at(322, () -> {
            stage.sparkle(me.x, me.y, me.z, 0xC8D8FF, 10);
            me.invisible(true);
            stage.heartsOn = false;
        });
        script.at(330, () -> second.get(0).face(RIGHT));
        script.at(336, () -> second.get(1).face(FRONT));
        script.at(342, () -> second.get(2).face(180.0F));
        script.walk(me, 330, 360, 2.3F, 0.0F, 0.35F);
        script.at(366, () -> {
            me.invisible(false);
            me.face(FRONT);
            stage.sparkle(me.x, me.y, me.z, 0xC8D8FF, 10);
        });
        script.line(NOW, key(Legacy.NOVIS, "now"));
        script.during(WAKES + 4, 320, t -> stage.health = Math.min(20.0F, stage.health + 0.6F));
        script.length(400);
        return script;
    }

    /** Three zombies to stand round the corner: to its right, in front and behind; hidden unless {@code shown}. */
    private static List<Stage.Actor> hemmers(Stage stage, boolean shown) {
        return List.of(zombie(stage, 2.8F, 0.35F, LEFT, shown), zombie(stage, 2.9F, 0.9F, LEFT, shown),
                zombie(stage, 2.9F, -0.55F, LEFT, shown));
    }

    private static void hemIn(Script script, Stage.Actor me, List<Stage.Actor> zombies, int from) {
        float[][] spots = {{-0.4F, 0.35F}, {-0.8F, 0.95F}, {-0.6F, -0.55F}};
        for (int i = 0; i < 3; i++) {
            Stage.Actor zombie = zombies.get(i);
            float[] spot = spots[i];
            script.walk(zombie, from + i * 2, from + 24 + i * 2, spot[0], 0.0F, spot[1]);
            script.at(from + 25 + i * 2, () -> zombie.face(towards(spot[0], spot[1], me.x, me.z)));
        }
        hits(script, me, zombies, from + 30, 8, 5);
        script.at(from + 40, me::swing);
        script.at(from + 54, me::swing);
    }

    /** Cornered by zombies on three sides. Again, and it wakes: Teleport, across the stage. */
    static Script teletras(ClientLevel level) {
        Script script = scene(Legacy.TELETRAS, level);
        Stage stage = script.stage;
        LumenScenes.floor(stage, Blocks.STONE.defaultBlockState());
        Stage.Actor me = stage.figure(-0.3F, 0.0F, 0.45F, FRONT);
        List<Stage.Actor> first = corner(stage, true);
        List<Stage.Actor> second = corner(stage, false);
        closeIn(script, me, first, 10);
        closeCall(script, CLOSE_CALL);
        fightsOff(script, me, first, 84);
        stirs(script, STIRS);
        waits(script, WAITS);
        script.at(WAITS, () -> me.face(FRONT));
        show(script, 236, second);
        closeIn(script, me, second, 238);
        wakes(script, WAKES);
        // Teleport: gone, and there across the stage
        script.at(314, () -> stage.picture(Ability.TELETRAS_TELEPORT.icon()));
        script.at(326, () -> {
            stage.sparkle(me.x, me.y, me.z, 0xB45CFF, 12);
            me.jumpTo(2.4F, 0.0F, 0.1F);
            me.face(LEFT);
            stage.sparkle(2.4F, 0.0F, 0.1F, 0xB45CFF, 12);
        });
        script.at(334, () -> second.forEach(zombie -> zombie.face(towards(zombie.x, zombie.z, 2.4F, 0.1F))));
        script.at(350, () -> me.face(FRONT));
        now(script, NOW, 0.6F, 380);
        return script;
    }

    /** Three zombies to close in from the left, the right and behind; hidden unless {@code shown}. */
    private static List<Stage.Actor> corner(Stage stage, boolean shown) {
        return List.of(zombie(stage, -3.0F, 0.45F, RIGHT, shown), zombie(stage, 3.0F, 0.45F, LEFT, shown),
                zombie(stage, 2.8F, -0.7F, LEFT, shown));
    }

    private static void closeIn(Script script, Stage.Actor me, List<Stage.Actor> zombies, int from) {
        float[][] spots = {{-1.4F, 0.45F}, {0.8F, 0.45F}, {-0.4F, -0.6F}};
        for (int i = 0; i < 3; i++) {
            Stage.Actor zombie = zombies.get(i);
            float[] spot = spots[i];
            script.walk(zombie, from, from + 22, spot[0], 0.0F, spot[1]);
            script.at(from + 23, () -> zombie.face(towards(spot[0], spot[1], me.x, me.z)));
        }
        script.at(from + 4, () -> me.face(LEFT));
        script.at(from + 12, () -> me.face(RIGHT));
        script.at(from + 20, () -> me.face(180.0F));
        script.at(from + 26, () -> me.face(FRONT));
        hits(script, me, zombies, from + 28, 8, 5);
        script.at(from + 40, me::swing);
        script.at(from + 54, me::swing);
    }

    /** The torch goes out and a zombie attacks in the dark. Again, and it wakes: the dark turns to pale night sight. */
    static Script noxen(ClientLevel level) {
        Script script = scene(Legacy.NOXEN, level);
        Stage stage = script.stage;
        LumenScenes.floor(stage, Blocks.STONE.defaultBlockState());
        Stage.Prop[] torch = {stage.block(Blocks.TORCH.defaultBlockState(), -2, 0, -1)};
        Stage.Actor me = stage.figure(-0.9F, 0.0F, 0.1F, RIGHT);
        Stage.Actor first = zombie(stage, 2.8F, 0.1F, LEFT, true);
        Stage.Actor second = zombie(stage, 2.8F, 0.1F, LEFT, false);
        script.at(12, () -> lightsOut(stage, torch));
        inTheDark(script, me, first, 16);
        closeCall(script, CLOSE_CALL);
        fightsOff(script, me, List.of(first), 90);
        stirs(script, STIRS);
        waits(script, WAITS);
        script.at(170, () -> {
            torch[0] = stage.block(Blocks.TORCH.defaultBlockState(), -2, 0, -1);
            stage.dark = 0.0F;
        });
        script.at(236, () -> lightsOut(stage, torch));
        script.at(238, () -> second.shown = true);
        inTheDark(script, me, second, 242);
        wakes(script, WAKES);
        // night sight: the dark turns pale, and it sees what it fights
        script.at(314, () -> stage.nightSight = 1.0F);
        fightsOff(script, me, List.of(second), 326);
        script.at(360, () -> me.face(FRONT));
        now(script, NOW, 0.6F, 380);
        return script;
    }

    private static void lightsOut(Stage stage, Stage.Prop[] torch) {
        torch[0].remove();
        stage.smoke(-1.5F, 0.6F, -0.5F, 0.2F, 3);
        stage.dark = 1.0F;
    }

    private static void inTheDark(Script script, Stage.Actor me, Stage.Actor zombie, int from) {
        script.walk(zombie, from, from + 20, 0.3F, 0.0F, 0.1F);
        hits(script, me, List.of(zombie), from + 24, 8, 5);
        script.at(from + 34, me::swing);
        script.at(from + 50, me::swing);
    }

    /** A fight outside in a thunderstorm. Again, and it wakes: Lightning strikes the zombies. */
    static Script sturma(ClientLevel level) {
        Script script = scene(Legacy.STURMA, level);
        Stage stage = script.stage;
        LumenScenes.floor(stage, Blocks.GRASS_BLOCK.defaultBlockState());
        stage.raining = true;
        Stage.Actor me = stage.figure(-0.9F, 0.0F, 0.1F, RIGHT);
        List<Stage.Actor> first = List.of(zombie(stage, 2.8F, -0.4F, LEFT, true), zombie(stage, 3.0F, 0.6F, LEFT, true));
        List<Stage.Actor> second = List.of(zombie(stage, 2.8F, -0.4F, LEFT, false), zombie(stage, 3.0F, 0.6F, LEFT, false));
        script.at(20, () -> stage.bolt(-2.6F, -0.9F));
        script.at(56, () -> stage.bolt(2.5F, -0.9F));
        script.at(190, () -> stage.bolt(-2.4F, -0.8F));
        script.at(250, () -> stage.bolt(2.6F, -0.9F));
        storm(script, me, first, 10);
        closeCall(script, CLOSE_CALL);
        fightsOff(script, me, first, 84);
        stirs(script, STIRS);
        waits(script, WAITS);
        show(script, 236, second);
        storm(script, me, second, 238);
        wakes(script, WAKES);
        // Lightning: a strike where it looks
        script.at(314, () -> stage.picture(Ability.STURMA_LIGHTNING.icon()));
        for (int i = 0; i < 2; i++) {
            Stage.Actor zombie = second.get(i);
            int at = 326 + i * 12;
            script.at(at, () -> {
                me.swing();
                stage.bolt(zombie.x, zombie.z);
                zombie.die();
            });
        }
        script.at(360, () -> me.face(FRONT));
        now(script, NOW, 0.6F, 380);
        return script;
    }

    private static void storm(Script script, Stage.Actor me, List<Stage.Actor> zombies, int from) {
        script.walk(zombies.get(0), from, from + 24, 0.2F, 0.0F, -0.4F);
        script.walk(zombies.get(1), from + 2, from + 26, 0.3F, 0.0F, 0.6F);
        hits(script, me, zombies, from + 28, 8, 5);
        script.at(from + 38, me::swing);
        script.at(from + 52, me::swing);
    }

    /**
     * Regeneras is its own story: a rare 1% that neither grows nor stirs, on any close call at all. A fight gives
     * nothing and nothing stirs; the next close call wakes it, and its hearts fill fast.
     */
    static Script regeneras(ClientLevel level) {
        Script script = scene(Legacy.REGENERAS, level);
        Stage stage = script.stage;
        LumenScenes.floor(stage, Blocks.GRASS_BLOCK.defaultBlockState());
        Stage.Actor me = stage.figure(-0.9F, 0.0F, 0.1F, RIGHT);
        List<Stage.Actor> first = List.of(zombie(stage, 2.8F, -0.4F, LEFT, true), zombie(stage, 3.0F, 0.6F, LEFT, true));
        List<Stage.Actor> second = List.of(zombie(stage, 2.8F, -0.4F, LEFT, false), zombie(stage, 3.0F, 0.6F, LEFT, false));
        storm(script, me, first, 10);
        closeCall(script, CLOSE_CALL);
        fightsOff(script, me, first, 84);
        script.line(110, key(Legacy.REGENERAS, "3"));
        waits(script, WAITS);
        show(script, 236, second);
        storm(script, me, second, 238);
        wakes(script, WAKES);
        fightsOff(script, me, second, 312);
        // its wounds heal fast
        script.every(WAKES + 4, 336, 3, () -> stage.sparkle(me.x, me.y, me.z, 0x5BE36B, 3));
        script.at(350, () -> me.face(FRONT));
        script.line(NOW, key(Legacy.REGENERAS, "now"));
        script.during(WAKES + 4, 336, t -> stage.health = Math.min(20.0F, stage.health + 0.8F));
        script.at(380, () -> stage.heartsOn = false);
        script.length(400);
        return script;
    }

    /**
     * With five legacies a close call tries for Ximic instead: into lava with five legacies over it, the stirring,
     * the wake; then an ocelot runs past three times and Accelix wakes from watching it.
     */
    static Script ximic(ClientLevel level) {
        Script script = scene(Legacy.XIMIC, level);
        Stage stage = script.stage;
        stage.owned.addAll(List.of(Legacy.SUBMARI, Legacy.AVEX, Legacy.GLACEN, Legacy.NOXEN, Legacy.PONDUS));
        LumenScenes.floor(stage, Blocks.STONE.defaultBlockState(), 0, 1);
        for (int x = 0; x <= 1; x++) {
            for (int z = -1; z <= 0; z++) {
                stage.lava(x, -1, z);
            }
        }
        stage.block(Blocks.MAGMA_BLOCK.defaultBlockState(), 2, -1, -1);
        Stage.Actor me = stage.figure(-2.2F, 0.0F, 0.1F, RIGHT);
        intoTheLava(script, me, 14);
        closeCall(script, CLOSE_CALL);
        script.at(84, () -> me.face(LEFT));
        script.walk(me, 86, 92, -0.2F, 0.0F, 0.1F);
        script.walk(me, 93, 104, -1.6F, 0.0F, 0.1F);
        script.at(104, () -> me.onFire(false));
        stirs(script, STIRS);
        waits(script, WAITS);
        script.at(WAITS, () -> me.face(RIGHT));
        intoTheLava(script, me, 242);
        wakes(script, WAKES);
        script.at(WAKES, () -> me.onFire(false));
        script.at(312, () -> me.face(LEFT));
        script.walk(me, 314, 320, -0.2F, 0.0F, 0.1F);
        script.walk(me, 321, 332, -1.6F, 0.0F, 0.1F);
        script.at(334, () -> {
            me.face(FRONT);
            stage.owned.add(Legacy.XIMIC);
        });
        script.line(336, key(Legacy.XIMIC, "now"));
        script.during(WAKES + 4, 340, t -> stage.health = Math.min(20.0F, stage.health + 0.6F));
        // an ocelot runs past three times: three sightings of Accelix
        Stage.Actor ocelot = stage.mob(EntityType.OCELOT, 3.0F, 0.0F, 0.9F, LEFT);
        ocelot.shown = false;
        for (int i = 0; i < 3; i++) {
            int from = 350 + i * 28;
            script.at(from, () -> {
                ocelot.jumpTo(3.0F, 0.0F, 0.9F);
                ocelot.shown = true;
            });
            script.walk(ocelot, from, from + 12, -3.0F, 0.0F, 0.9F);
            script.at(from + 6, () -> stage.picture(Legacy.ACCELIX.icon()));
            script.at(from + 13, () -> ocelot.shown = false);
        }
        script.at(420, () -> stage.burst(Legacy.ACCELIX));
        script.line(420, yours(Legacy.ACCELIX));
        script.at(446, () -> stage.owned.add(Legacy.ACCELIX));
        script.at(470, () -> stage.heartsOn = false);
        script.length(490);
        return script;
    }

    /** Into the lava from {@code from} (as Lumen's scene), burning, down to two hearts by {@code from + 64}. */
    private static void intoTheLava(Script script, Stage.Actor me, int from) {
        script.walk(me, from, from + 12, -0.2F, 0.0F, 0.1F);
        script.walk(me, from + 13, from + 20, 0.8F, -0.5F, 0.1F);
        script.at(from + 18, () -> me.onFire(true));
        hits(script, me, List.of(), from + 22, 8, 6);
    }
}
