package net.scarab.lorienlegacies.client.tutorial;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.scarab.lorienlegacies.content.ModContent;
import net.scarab.lorienlegacies.client.vr.Vr;
import net.scarab.lorienlegacies.legacy.Ability;
import org.joml.Vector3f;

/**
 * How every ability is used, as a hologram (REBORN_PLAN.md, piece 18): all but Lumen's two (LumenScenes). Each says
 * how it is chosen on the menu (always on, switch it on, choose it for a click, use it on the menu), shows it
 * working as the game has it, and says what it costs. Each is its own short script: when an ability is overhauled,
 * only its script here is rewritten. Scene coordinates as in GainScenes: x to your right, z towards you, the floor's
 * top at y 0, the floor x -3 to 2.
 */
final class UseScenes {
    private static final float RIGHT = -90.0F;
    private static final float LEFT = 90.0F;
    private static final float FRONT = 0.0F;
    private static final int GREY = 0xB0B0B0;
    private static final int ICE = 0xBFE6FF;
    private static final int PORTAL = 0xB05CFF;

    private UseScenes() {
    }

    // ================================================================== shared

    /** The scene, its title ("Glacen: Iceball"), the first line at 0 and the ability's picture at 12. */
    private static Script scene(Ability ability, ClientLevel level) {
        Script script = new Script("use." + ability.id, ability.legacy, level,
                Component.translatable("tutorial.lorienlegacies.title.use", ability.legacy.displayName(), ability.displayName()));
        script.line(0, key(ability, 1));
        script.at(12, () -> script.stage.picture(ability.icon()));
        return script;
    }

    private static String key(Ability ability, int n) {
        return "tutorial.lorienlegacies.use." + ability.id + "." + n;
    }

    private static Stage.Actor zombie(Stage stage, float x, float z, float yaw) {
        return stage.mob(EntityType.ZOMBIE, x, 0.0F, z, yaw);
    }

    private static Stage.Actor skeleton(Stage stage, float x, float z, float yaw) {
        Stage.Actor skeleton = stage.mob(EntityType.SKELETON, x, 0.0F, z, yaw);
        skeleton.hold(new ItemStack(Items.BOW));
        return skeleton;
    }

    /** Stamina goes down by {@code by} (of the bar) over the ticks from {@code from} to {@code to}. */
    private static void drain(Script script, int from, int to, float by) {
        float each = by / (to - from + 1);
        script.during(from, to, t -> script.stage.stamina = Math.max(0.05F, script.stage.stamina - each));
    }

    /** A step off the stamina bar at {@code at}: one use's cost. */
    private static void cost(Script script, int at, float by) {
        script.at(at, () -> script.stage.stamina = Math.max(0.05F, script.stage.stamina - by));
    }

    /**
     * An arrow from {@code from} at (x, 1.2, z), flying to {@code to}'s middle over {@code ticks}: it bounces off
     * and falls ({@code bounce}), or passes through ({@code through}), or hits and hurts.
     */
    private static void arrow(Script script, Stage.Actor from, Stage.Actor to, int at, int ticks, boolean bounce, boolean through) {
        Stage stage = script.stage;
        ClientLevel level = stage.level;
        Stage.Thing[] arrow = new Stage.Thing[1];
        float[] path = new float[4];
        script.at(at, () -> {
            from.swing();
            path[0] = from.x;
            path[1] = to.x;
            path[2] = from.z;
            path[3] = to.z;
            arrow[0] = stage.thing(new Arrow(EntityType.ARROW, level), from.x, 1.3F, from.z);
            arrow[0].aim(path[1] - path[0], 0.0F, path[3] - path[2]);
        });
        int far = through ? ticks * 2 : ticks;
        script.during(at + 1, at + far, t -> {
            float k = (t - at) / (float) ticks;
            arrow[0].moveTo(Mth.lerp(k, path[0], path[1]), 1.3F, Mth.lerp(k, path[2], path[3]));
        });
        if (through) {
            script.at(at + far + 1, () -> arrow[0].shown = false);
            return;
        }
        if (!bounce) {
            script.at(at + ticks, () -> {
                arrow[0].shown = false;
                to.hurt();
            });
            return;
        }
        script.at(at + ticks, () -> {
            stage.sparkle(to.x, 1.3F, to.z, GREY, 6);
            arrow[0].aim(path[0] - path[1], 0.6F, path[2] - path[3]);
        });
        // back a little, tumbling down to the ground
        script.during(at + ticks + 1, at + ticks + 10, t -> {
            float k = (t - at - ticks) / 10.0F;
            float x = path[1] + (path[0] - path[1]) * 0.12F * k;
            arrow[0].moveTo(x, 1.3F - 1.25F * k * k, path[3]);
            arrow[0].aim(path[0] - path[1], 0.6F - 2.0F * k, 0.0F);
        });
    }

    /** A strip of water two wide at x 0 and 1, level with the floor (Superspeed, Water Breathing, Freeze Water). */
    private static void waterStrip(Stage stage, BlockState ground, int deep) {
        LumenScenes.floor(stage, ground, 0, 1);
        for (int x = 0; x <= 1; x++) {
            for (int z = -1; z <= 0; z++) {
                for (int y = 1; y <= deep; y++) {
                    stage.water(x, -y, z);
                }
                stage.block(Blocks.STONE.defaultBlockState(), x, -deep - 1, z);
            }
        }
    }

    // ================================================================== Accelix

    /** Always on: sprint for superspeed on land; in water, Dolphin's Grace; it drains while you run fast. */
    static Script accelixSpeed(ClientLevel level) {
        Ability ability = Ability.ACCELIX_SPEED;
        Script script = scene(ability, level);
        Stage stage = script.stage;
        waterStrip(stage, Blocks.GRASS_BLOCK.defaultBlockState(), 2);
        Stage.Actor me = stage.figure(-2.6F, 0.0F, 0.1F, RIGHT);
        stage.stamina = 1.0F;
        // on land: a walk, then a sprint
        script.line(40, key(ability, 2));
        script.walk(me, 44, 64, -1.4F, 0.0F, 0.1F);
        script.at(70, () -> me.face(LEFT));
        script.during(74, 79, t -> {
            me.moveTo(Mth.lerp((t - 73) / 6.0F, -1.4F, -2.6F), 0.0F, 0.1F);
            stage.streak(me, ability.legacy.color);
            stage.dust(me.x - 0.2F, 0.0F, me.z - 0.2F, me.x + 0.2F, 0.2F, me.z + 0.2F, 0x8A7356, 1);
        });
        drain(script, 74, 79, 0.08F);
        script.at(84, () -> me.face(RIGHT));
        // in water: like a dolphin
        script.line(100, key(ability, 3));
        script.walk(me, 104, 116, -0.3F, 0.0F, 0.1F);
        script.walk(me, 117, 124, 0.2F, -1.4F, 0.1F);
        script.during(126, 136, t -> {
            me.moveTo(Mth.lerp((t - 125) / 11.0F, 0.2F, 1.7F), -1.4F, 0.1F);
            stage.streak(me, ability.legacy.color);
            stage.bubbles(me.x, -0.9F, me.z, 1);
        });
        drain(script, 126, 136, 0.08F);
        script.walk(me, 140, 152, 2.3F, 0.0F, 0.1F);
        script.line(166, key(ability, 4));
        script.at(170, () -> me.face(FRONT));
        script.length(230);
        return script;
    }

    // ================================================================== Avex

    /** Always on: double-tap jump to fly, sprint while flying for superman flight; drains while flying. */
    static Script avexFlight(ClientLevel level) {
        Ability ability = Ability.AVEX_FLIGHT;
        Script script = scene(ability, level);
        Stage stage = script.stage;
        LumenScenes.floor(stage, Blocks.GRASS_BLOCK.defaultBlockState());
        Stage.Actor me = stage.figure(-2.2F, 0.0F, 0.1F, RIGHT);
        stage.stamina = 1.0F;
        // double-tap jump: up and floating
        script.line(40, key(ability, 2));
        script.during(46, 51, t -> me.moveTo(me.x, 0.4F * Mth.sin((t - 46) / 5.0F * Mth.PI), 0.1F));
        script.during(54, 78, t -> me.moveTo(me.x, Mth.lerp((t - 53) / 25.0F, 0.0F, 1.1F), 0.1F));
        script.during(79, 110, t -> me.moveTo(me.x, 1.1F + 0.06F * Mth.sin(t * 0.25F), 0.1F));
        drain(script, 54, 200, 0.25F);
        // sprint: superman flight
        script.line(112, key(ability, 3));
        script.during(118, 126, t -> {
            me.moveTo(Mth.lerp((t - 117) / 9.0F, -2.2F, 2.2F), 1.1F, 0.1F);
            stage.streak(me, ability.legacy.color);
        });
        script.at(130, () -> me.face(LEFT));
        script.during(134, 142, t -> {
            me.moveTo(Mth.lerp((t - 133) / 9.0F, 2.2F, -1.0F), Mth.lerp((t - 133) / 9.0F, 1.1F, 0.8F), 0.1F);
            stage.streak(me, ability.legacy.color);
        });
        // down again
        script.line(160, key(ability, 4));
        script.walk(me, 164, 196, -1.0F, 0.0F, 0.1F);
        script.at(200, () -> me.face(FRONT));
        script.length(250);
        return script;
    }

    // ================================================================== Noxen

    /** Always on and free: in the dark you see as by day; it can be switched off on the menu. */
    static Script noxenSight(ClientLevel level) {
        Ability ability = Ability.NOXEN_SIGHT;
        Script script = scene(ability, level);
        Stage stage = script.stage;
        LumenScenes.floor(stage, Blocks.STONE.defaultBlockState());
        stage.block(Blocks.STONE_BRICKS.defaultBlockState(), 1, 0, -1);
        stage.block(Blocks.STONE_BRICKS.defaultBlockState(), 1, 1, -1);
        Stage.Actor me = stage.figure(-2.0F, 0.0F, 0.1F, RIGHT);
        Stage.Actor zombie = zombie(stage, 1.9F, 0.2F, LEFT);
        script.at(30, () -> stage.dark = 1.0F);
        // the dark: then you see
        script.line(60, key(ability, 2));
        script.at(64, () -> stage.nightSight = 1.0F);
        script.walk(zombie, 80, 120, 0.2F, 0.0F, 0.2F);
        script.at(124, me::swing);
        script.at(126, zombie::hurt);
        script.at(132, me::swing);
        script.at(134, zombie::die);
        script.line(160, key(ability, 3));
        script.at(200, () -> stage.picture(ability.icon()));
        script.at(206, () -> stage.nightSight = 0.0F);
        script.length(260);
        return script;
    }

    // ================================================================== Regeneras

    /** Always on: hurt, you heal fast; each heart healed costs stamina; exhausted, it stops. */
    static Script regenerasHealing(ClientLevel level) {
        Ability ability = Ability.REGENERAS_HEALING;
        Script script = scene(ability, level);
        Stage stage = script.stage;
        LumenScenes.floor(stage, Blocks.GRASS_BLOCK.defaultBlockState());
        Stage.Actor me = stage.figure(-1.2F, 0.0F, 0.1F, RIGHT);
        Stage.Actor zombie = zombie(stage, 2.4F, 0.1F, LEFT);
        stage.heartsOn = true;
        stage.stamina = 1.0F;
        script.walk(zombie, 30, 56, -0.3F, 0.0F, 0.1F);
        for (int i = 0; i < 4; i++) {
            script.at(60 + i * 8, () -> {
                zombie.swing();
                me.hurt();
                stage.health = Math.max(2.0F, stage.health - 3.0F);
            });
        }
        script.at(94, me::swing);
        script.at(100, me::swing);
        script.at(102, zombie::die);
        // it heals, and each heart costs
        script.line(96, key(ability, 2));
        script.every(110, 168, 3, () -> {
            if (stage.health < 20.0F) {
                stage.health = Math.min(20.0F, stage.health + 1.0F);
                stage.stamina = Math.max(0.05F, stage.stamina - 0.03F);
                stage.sparkle(me.x, me.y + 1.0F, me.z, 0xFF6B8A, 1);
            }
        });
        script.line(176, key(ability, 3));
        script.at(180, () -> me.face(FRONT));
        script.at(230, () -> stage.heartsOn = false);
        script.length(250);
        return script;
    }

    // ================================================================== Submari

    /** Always on and free: under water you never drown. */
    static Script submariBreathing(ClientLevel level) {
        Ability ability = Ability.SUBMARI_BREATHING;
        Script script = scene(ability, level);
        Stage stage = script.stage;
        GainScenes.pool(stage);
        Stage.Actor me = stage.figure(-2.4F, 0.0F, 0.1F, RIGHT);
        stage.heartsOn = true;
        GainScenes.intoThePool(script, me, 30);
        script.line(70, key(ability, 2));
        script.every(70, 200, 6, () -> stage.bubbles(me.x, me.y + 1.5F, me.z, 1));
        // long past where you would drown, the hearts stay full
        script.line(150, key(ability, 3));
        script.at(230, () -> stage.heartsOn = false);
        script.length(250);
        return script;
    }

    // ================================================================== Glacen

    /** Switched on: water under you, and water you look at, turns to ice; it costs as it freezes. */
    static Script glacenFreezeWater(ClientLevel level) {
        Ability ability = Ability.GLACEN_FREEZE_WATER;
        Script script = scene(ability, level);
        Stage stage = script.stage;
        waterStrip(stage, Blocks.SNOW_BLOCK.defaultBlockState(), 1);
        Stage.Actor me = stage.figure(-2.4F, 0.0F, 0.0F, RIGHT);
        stage.stamina = 1.0F;
        // under you: it freezes as you walk out onto it
        script.line(40, key(ability, 2));
        script.walk(me, 44, 84, 0.6F, 0.0F, 0.0F);
        script.at(62, () -> {
            stage.freeze(0, -1, 0);
            stage.freeze(0, -1, -1);
        });
        cost(script, 62, 0.04F);
        // where you look: the rest of it
        script.line(96, key(ability, 3));
        script.at(100, () -> me.face(FRONT));
        script.at(112, () -> {
            stage.freeze(1, -1, 0);
            stage.freeze(1, -1, -1);
        });
        cost(script, 112, 0.04F);
        script.at(120, () -> me.face(RIGHT));
        script.walk(me, 124, 150, 2.4F, 0.0F, 0.0F);
        script.line(160, key(ability, 4));
        script.length(220);
        return script;
    }

    // ================================================================== Kinetic Detonation

    /** Switched on: a block of cobblestone, dirt, sand or gravel in your hand is charged; right click throws it. */
    static Script kineticCharge(ClientLevel level) {
        Ability ability = Ability.KINETIC_CHARGE;
        Script script = scene(ability, level);
        Stage stage = script.stage;
        LumenScenes.floor(stage, Blocks.GRASS_BLOCK.defaultBlockState());
        Stage.Actor me = stage.figure(-2.3F, 0.0F, 0.1F, RIGHT);
        Stage.Actor creeper = stage.mob(EntityType.CREEPER, 1.8F, 0.0F, 0.0F, LEFT);
        Stage.Actor zombie = zombie(stage, 2.4F, -0.6F, LEFT);
        stage.stamina = 1.0F;
        script.at(30, () -> me.hold(new ItemStack(Items.COBBLESTONE)));
        // charged: it glows and is an explosive now
        script.line(56, key(ability, 2));
        script.at(62, () -> {
            stage.sparkle(me.x + 0.3F, 1.0F, me.z, ability.legacy.color, 10);
            me.hold(new ItemStack(ModContent.KINETIC_PROJECTILE));
        });
        cost(script, 62, 0.08F);
        // thrown, it blows up where it lands
        script.line(104, key(ability, 3));
        script.at(114, () -> {
            me.hold(ItemStack.EMPTY);
            stage.throwItem(new ItemStack(ModContent.KINETIC_PROJECTILE), me, new Vector3f(1.9F, 0.2F, -0.2F), 10, 0.8F);
        });
        script.at(124, () -> {
            stage.explode(1.9F, 0.5F, -0.2F);
            creeper.die();
            zombie.die();
        });
        script.line(150, key(ability, 4));
        script.at(156, () -> me.hold(new ItemStack(Items.COBBLESTONE)));
        script.at(176, () -> {
            stage.sparkle(me.x + 0.3F, 1.0F, me.z, ability.legacy.color, 10);
            me.hold(new ItemStack(ModContent.KINETIC_PROJECTILE));
        });
        cost(script, 176, 0.08F);
        script.length(230);
        return script;
    }

    // ================================================================== Novis

    /** Switched on: you vanish and monsters lose you; drains, faster while you move. */
    static Script novisInvisibility(ClientLevel level) {
        Ability ability = Ability.NOVIS_INVISIBILITY;
        Script script = scene(ability, level);
        Stage stage = script.stage;
        LumenScenes.floor(stage, Blocks.GRASS_BLOCK.defaultBlockState());
        Stage.Actor me = stage.figure(-1.0F, 0.0F, 0.1F, RIGHT);
        Stage.Actor zombie = zombie(stage, 2.4F, 0.1F, LEFT);
        stage.stamina = 1.0F;
        script.walk(zombie, 20, 50, 1.0F, 0.0F, 0.1F);
        script.at(30, () -> {
            stage.sparkle(me.x, 1.0F, me.z, 0xC8D8FF, 10);
            me.invisible(true);
        });
        // it loses you
        script.line(56, key(ability, 2));
        script.at(60, () -> zombie.face(FRONT));
        script.at(76, () -> zombie.face(180.0F));
        script.at(92, () -> zombie.face(RIGHT));
        script.walk(zombie, 96, 126, 2.4F, 0.0F, -0.4F);
        drain(script, 30, 100, 0.08F);
        // moving drains it faster
        script.line(110, key(ability, 3));
        script.walk(me, 116, 150, -2.4F, 0.0F, 0.1F);
        drain(script, 116, 150, 0.12F);
        script.at(170, () -> stage.picture(ability.icon()));
        script.at(176, () -> {
            me.invisible(false);
            stage.sparkle(me.x, 1.0F, me.z, 0xC8D8FF, 10);
            me.face(FRONT);
        });
        script.length(230);
        return script;
    }

    // ================================================================== Pondus

    /** Switched on: almost nothing hurts you, arrows bounce off, you hit as with Strength V; drains per hit stopped. */
    static Script pondusSkin(ClientLevel level) {
        Ability ability = Ability.PONDUS_SKIN;
        Script script = scene(ability, level);
        Stage stage = script.stage;
        LumenScenes.floor(stage, Blocks.STONE.defaultBlockState());
        Stage.Actor me = stage.figure(-2.0F, 0.0F, 0.1F, RIGHT);
        Stage.Actor skeleton = skeleton(stage, 2.2F, 0.1F, LEFT);
        stage.heartsOn = true;
        stage.stamina = 1.0F;
        script.at(26, () -> stage.sparkle(me.x, 1.0F, me.z, GREY, 12));
        drain(script, 26, 200, 0.12F);
        // arrows bounce off, the hearts stay full
        script.line(48, key(ability, 2));
        arrow(script, skeleton, me, 56, 8, true, false);
        cost(script, 64, 0.04F);
        arrow(script, skeleton, me, 90, 8, true, false);
        cost(script, 98, 0.04F);
        // a hit as with Strength V
        script.line(120, key(ability, 3));
        script.walk(me, 124, 150, 1.4F, 0.0F, 0.1F);
        script.at(154, me::swing);
        script.at(156, () -> {
            stage.sparkle(skeleton.x, 1.0F, skeleton.z, GREY, 8);
            skeleton.die();
        });
        script.line(176, key(ability, 4));
        script.at(240, () -> stage.heartsOn = false);
        script.length(250);
        return script;
    }

    /** Switched on: through blocks, monsters and arrows, unhurt; twice the drain inside blocks. */
    static Script pondusIntangibility(ClientLevel level) {
        Ability ability = Ability.PONDUS_INTANGIBILITY;
        Script script = scene(ability, level);
        Stage stage = script.stage;
        LumenScenes.floor(stage, Blocks.STONE.defaultBlockState());
        for (int z = -1; z <= 0; z++) {
            stage.block(Blocks.STONE_BRICKS.defaultBlockState(), 0, 0, z);
            stage.block(Blocks.STONE_BRICKS.defaultBlockState(), 0, 1, z);
        }
        Stage.Actor me = stage.figure(-2.4F, 0.0F, 0.0F, RIGHT);
        Stage.Actor skeleton = skeleton(stage, 2.3F, 0.0F, LEFT);
        stage.heartsOn = true;
        stage.stamina = 1.0F;
        script.at(26, () -> stage.sparkle(me.x, 1.0F, me.z, 0xD0F0FF, 12));
        script.every(26, 200, 8, () -> stage.sparkle(me.x, 1.0F, me.z, 0xD0F0FF, 1));
        // through the wall
        script.line(44, key(ability, 2));
        script.walk(me, 50, 66, -0.5F, 0.0F, 0.0F);
        script.walk(me, 67, 87, 1.5F, 0.0F, 0.0F);
        drain(script, 26, 66, 0.05F);
        drain(script, 67, 87, 0.05F);
        // arrows pass through you
        arrow(script, skeleton, me, 100, 6, false, true);
        script.line(120, key(ability, 3));
        drain(script, 88, 200, 0.06F);
        script.at(200, () -> stage.heartsOn = false);
        script.length(230);
        return script;
    }

    // ================================================================== Sturma

    /** Chosen for left click: lightning strikes the creature you look at, up to 10 blocks off; 12 a strike. */
    static Script sturmaLightning(ClientLevel level) {
        Ability ability = Ability.STURMA_LIGHTNING;
        Script script = scene(ability, level);
        Stage stage = script.stage;
        LumenScenes.floor(stage, Blocks.GRASS_BLOCK.defaultBlockState());
        Stage.Actor me = stage.figure(-2.3F, 0.0F, 0.1F, RIGHT);
        Stage.Actor zombie = zombie(stage, 1.2F, 0.1F, LEFT);
        Stage.Actor creeper = stage.mob(EntityType.CREEPER, 2.2F, 0.0F, -0.5F, LEFT);
        stage.stamina = 1.0F;
        script.line(40, key(ability, 2));
        script.at(60, () -> {
            me.swing();
            stage.bolt(zombie.x, zombie.z);
            stage.flash();
        });
        script.at(62, () -> {
            zombie.onFire(true);
            zombie.die();
        });
        cost(script, 60, 0.12F);
        script.at(100, () -> {
            me.swing();
            stage.bolt(creeper.x, creeper.z);
            stage.flash();
        });
        script.at(102, () -> {
            creeper.onFire(true);
            creeper.die();
        });
        cost(script, 100, 0.12F);
        script.line(130, key(ability, 3));
        script.length(200);
        return script;
    }

    /** Used on the menu: the weather takes a step, clear to rain, rain to thunder, thunder to clear; 30 a step. */
    static Script sturmaWeather(ClientLevel level) {
        Ability ability = Ability.STURMA_WEATHER;
        Script script = scene(ability, level);
        Stage stage = script.stage;
        LumenScenes.floor(stage, Blocks.GRASS_BLOCK.defaultBlockState());
        Stage.Actor me = stage.figure(-0.5F, 0.0F, 0.1F, FRONT);
        stage.stamina = 1.0F;
        script.line(40, key(ability, 2));
        script.at(46, () -> stage.picture(ability.icon()));
        script.at(50, () -> {
            stage.raining = true;
            stage.dark = 0.3F;
        });
        cost(script, 50, 0.3F);
        script.line(100, key(ability, 3));
        script.at(106, () -> stage.picture(ability.icon()));
        script.at(110, () -> stage.dark = 0.55F);
        cost(script, 110, 0.3F);
        script.every(120, 160, 20, () -> {
            stage.bolt(1.6F, -0.6F);
            stage.flash();
        });
        script.line(170, key(ability, 4));
        script.at(176, () -> stage.picture(ability.icon()));
        script.at(180, () -> {
            stage.raining = false;
            stage.dark = 0.0F;
        });
        cost(script, 180, 0.3F);
        script.at(190, me::swing);
        script.length(240);
        return script;
    }

    // ================================================================== Telekinesis

    /**
     * Grab (piece 23): right click a zombie and it is held where it is, just off the ground; pushed away, pulled back,
     * lifted; let go, it falls. Grabbed again and pushed hard into a wall, it dies. Then Deflect: sneak and right click
     * just before a skeleton's arrow, and it bounces off.
     */
    static Script telekinesisGrab(ClientLevel level) {
        Ability ability = Ability.TELEKINESIS_GRAB;
        Script script = scene(ability, level);
        Stage stage = script.stage;
        LumenScenes.floor(stage, Blocks.GRASS_BLOCK.defaultBlockState());
        stage.block(Blocks.STONE_BRICKS.defaultBlockState(), 3, 0, 0);
        stage.block(Blocks.STONE_BRICKS.defaultBlockState(), 3, 1, 0);
        Stage.Actor me = stage.figure(-2.0F, 0.0F, 0.1F, RIGHT);
        Stage.Actor zombie = zombie(stage, 0.9F, 0.1F, LEFT);
        Stage.Actor skeleton = skeleton(stage, 2.0F, -1.4F, LEFT);
        skeleton.shown = false;
        stage.stamina = 1.0F;
        float[] at = {0.9F, 0.0F};
        // grabbed: held where it is, a little off the ground
        script.line(40, key(ability, 2));
        script.at(60, me::swing);
        script.during(60, 68, t -> {
            at[1] = 0.6F * (t - 59) / 9.0F;
            zombie.moveTo(at[0], at[1], 0.1F);
        });
        // pushed away, pulled back, lifted
        script.line(100, Vr.active() ? "tutorial.lorienlegacies.use.telekinesis.grab.vr.3" : key(ability, 3));
        glide(script, zombie, at, 110, 125, 2.0F, 0.6F);
        glide(script, zombie, at, 132, 146, 0.9F, 0.6F);
        glide(script, zombie, at, 152, 166, 0.9F, 1.7F);
        // let go: it falls
        script.line(180, key(ability, 4));
        script.at(190, me::swing);
        script.during(191, 198, t -> {
            float k = (t - 190) / 8.0F;
            zombie.moveTo(at[0], 1.7F * (1.0F - k * k), 0.1F);
        });
        script.at(199, zombie::hurt);
        // grabbed again and pushed hard into the wall: dead at once
        script.at(214, me::swing);
        script.during(214, 220, t -> zombie.moveTo(0.9F, 0.6F * (t - 213) / 7.0F, 0.1F));
        script.during(226, 229, t -> zombie.moveTo(Mth.lerp((t - 225) / 4.0F, 0.9F, 2.45F), 0.6F, 0.1F));
        script.at(230, zombie::die);
        drain(script, 60, 230, 0.06F);
        // Deflect: just before the arrow
        script.at(250, () -> skeleton.shown = true);
        script.line(256, key(ability, 5));
        script.at(282, () -> {
            me.swing();
            stage.sparkle(me.x + 0.4F, 1.1F, me.z, 0xC9A6F0, 6);
        });
        cost(script, 282, 0.04F);
        arrow(script, skeleton, me, 278, 8, true, false);
        script.length(340);
        return script;
    }

    /** The held {@code actor} goes from where it is to ({@code x}, {@code y}) over the ticks from {@code from} to {@code to}. */
    private static void glide(Script script, Stage.Actor actor, float[] at, int from, int to, float x, float y) {
        float[] start = new float[2];
        script.at(from - 1, () -> {
            start[0] = at[0];
            start[1] = at[1];
        });
        script.during(from, to, t -> {
            float k = (t - from + 1) / (float) (to - from + 1);
            k = k * k * (3.0F - 2.0F * k);
            at[0] = Mth.lerp(k, start[0], x);
            at[1] = Mth.lerp(k, start[1], y);
            actor.moveTo(at[0], at[1], 0.1F);
            if (t % 5 == 0) {
                // the hologram has no haze: a faint sparkle shows the force at work (the user: fine for visibility)
                script.stage.sparkle(at[0], at[1] + 1.0F, 0.1F, 0xC9A6F0, 1);
            }
        });
    }

    // ================================================================== Teletras

    /** Right click: you stand on the block you look at, up to 10 blocks off; further costs more. */
    static Script teletrasTeleport(ClientLevel level) {
        Ability ability = Ability.TELETRAS_TELEPORT;
        Script script = scene(ability, level);
        Stage stage = script.stage;
        LumenScenes.floor(stage, Blocks.GRASS_BLOCK.defaultBlockState());
        stage.block(Blocks.STONE_BRICKS.defaultBlockState(), 1, 0, -1);
        Stage.Actor me = stage.figure(-2.3F, 0.0F, -0.5F, RIGHT);
        stage.stamina = 1.0F;
        script.line(40, key(ability, 2));
        script.every(50, 64, 3, () -> stage.sparkle(1.5F, 1.1F, -0.5F, PORTAL, 1));
        script.at(66, () -> {
            me.swing();
            stage.sparkle(me.x, 1.0F, me.z, PORTAL, 14);
            me.jumpTo(1.5F, 1.0F, -0.5F);
            stage.sparkle(1.5F, 1.5F, -0.5F, PORTAL, 14);
        });
        cost(script, 66, 0.1F);
        script.at(80, () -> me.face(LEFT));
        // a short hop costs less
        script.line(110, key(ability, 3));
        script.at(130, () -> {
            me.swing();
            stage.sparkle(me.x, 1.5F, me.z, PORTAL, 10);
            me.jumpTo(-0.5F, 0.0F, 0.1F);
            stage.sparkle(-0.5F, 0.5F, 0.1F, PORTAL, 10);
        });
        cost(script, 130, 0.06F);
        script.at(140, () -> me.face(FRONT));
        script.length(200);
        return script;
    }
}
