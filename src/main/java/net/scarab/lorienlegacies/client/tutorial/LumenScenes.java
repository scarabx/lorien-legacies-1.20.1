package net.scarab.lorienlegacies.client.tutorial;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.scarab.lorienlegacies.ability.FireballCast;
import net.scarab.lorienlegacies.content.ModContent;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Lumen's tutorials (REBORN_PLAN.md, piece 15): how it is gained (a close call in fire or lava, the growing chance,
 * the three safe minutes) and how its two abilities are used. In the scene's units: a block each, the floor's
 * top at y 0, x to your right, z towards you; a figure facing your right has yaw -90.
 */
final class LumenScenes {
    private static final float RIGHT = -90.0F;
    private static final float LEFT = 90.0F;

    private LumenScenes() {
    }

    /** A floor of {@code ground}, six blocks wide and two deep, under the middle of the stage. */
    private static List<Stage.Prop> floor(Stage stage, BlockState ground, int... skipX) {
        List<Stage.Prop> blocks = new ArrayList<>();
        for (int x = -3; x <= 2; x++) {
            boolean skip = false;
            for (int s : skipX) {
                skip |= s == x;
            }
            if (skip) {
                continue;
            }
            for (int z = -1; z <= 0; z++) {
                blocks.add(stage.block(ground, x, -1, z));
            }
        }
        return blocks;
    }

    private static Component title(String what) {
        return Component.translatable("tutorial.lorienlegacies.title." + what);
    }

    // ================================================================== how it is gained

    /**
     * Into lava, down to two hearts and out: a close call, and nothing happens but a faint surge. Three minutes
     * pass and the hearts come back, the glow of the next chance gathering. Into the lava again: at two hearts
     * Lumen wakes.
     */
    static Script gain(ClientLevel level) {
        Script script = new Script("gain.lumen", Legacy.LUMEN, level, title("gain.lumen"));
        Stage stage = script.stage;
        floor(stage, Blocks.STONE.defaultBlockState(), 0, 1);
        for (int x = 0; x <= 1; x++) {
            for (int z = -1; z <= 0; z++) {
                stage.lava(x, -1, z);
            }
        }
        stage.block(Blocks.MAGMA_BLOCK.defaultBlockState(), 2, -1, -1);
        Stage.Actor me = stage.figure(-2.2F, 0.0F, 0.1F, RIGHT);
        LegacyData data = Legacies.data((net.minecraft.world.entity.player.Player) me.entity);
        stage.heartsOn = true;

        script.line(0, "tutorial.lorienlegacies.gain.lumen.1");
        // into the lava
        script.walk(me, 14, 26, -0.2F, 0.0F, 0.1F);
        script.walk(me, 27, 34, 0.8F, -0.5F, 0.1F);
        script.at(32, () -> me.onFire(true));
        script.every(36, 78, 6, () -> {
            me.hurt();
            stage.health -= 2.0F;
        });
        // two hearts: a close call
        script.line(78, "tutorial.lorienlegacies.gain.lumen.2");
        script.at(84, () -> me.face(LEFT));
        script.walk(me, 86, 92, -0.2F, 0.0F, 0.1F);
        script.walk(me, 93, 104, -1.6F, 0.0F, 0.1F);
        script.at(96, () -> {
            me.hurt();
            stage.health -= 1.0F;
        });
        script.at(104, () -> me.onFire(false));
        // nothing yet: Lumen stirs, faintly (piece 16); the next try is likelier
        script.at(108, () -> {
            stage.stir(1.0F / 3.0F);
            stage.aura = 0.35F;
        });
        script.line(110, "tutorial.lorienlegacies.gain.lumen.3");
        // 30 seconds before it counts again, the hearts coming back
        script.line(160, "tutorial.lorienlegacies.gain.lumen.4");
        script.at(160, () -> me.face(RIGHT));
        script.during(164, 236, t -> {
            stage.clock = 30.0F * (1.0F - (t - 164) / 72.0F);
            stage.health = Math.min(20.0F, stage.health + 0.25F);
        });
        script.at(237, () -> stage.clock = -1.0F);
        // the lava again
        script.walk(me, 244, 254, -0.2F, 0.0F, 0.1F);
        script.walk(me, 255, 262, 0.8F, -0.5F, 0.1F);
        script.at(260, () -> me.onFire(true));
        script.every(264, 306, 6, () -> {
            me.hurt();
            stage.health -= 2.0F;
        });
        // two hearts again, and this time Lumen wakes: the fire cannot hurt you any more
        script.at(308, () -> {
            stage.burst();
            stage.aura = 0.0F;
            me.onFire(false);
        });
        script.line(308, "tutorial.lorienlegacies.gain.lumen.5");
        script.during(312, 340, t -> stage.health = Math.min(20.0F, stage.health + 0.6F));
        script.at(322, () -> data.burningHand = true);
        script.at(336, () -> me.face(LEFT));
        script.walk(me, 338, 344, -0.2F, 0.0F, 0.1F);
        script.walk(me, 345, 358, -1.4F, 0.0F, 0.1F);
        script.at(362, () -> me.face(0.0F));
        script.at(380, () -> stage.heartsOn = false);
        script.length(400);
        return script;
    }

    // ================================================================== Pyrokinesis

    /**
     * The hand lights; a pig up close is struck and burns to ash; further off a zombie: a click conjures a
     * fireball over the hand, it grows while held, the next click throws it, and where it bursts the zombie and
     * the blocks round it burn to ash.
     */
    static Script pyrokinesis(ClientLevel level) {
        Script script = new Script("use.lumen.pyrokinesis", Legacy.LUMEN, level, title("use.lumen.pyrokinesis"));
        Stage stage = script.stage;
        List<Stage.Prop> ground = floor(stage, Blocks.GRASS_BLOCK.defaultBlockState());
        Stage.Prop planks = stage.block(Blocks.OAK_PLANKS.defaultBlockState(), 2, 0, -1);
        Stage.Prop poppy = stage.block(Blocks.POPPY.defaultBlockState(), 1, 0, 0);
        Stage.Prop grass = stage.block(Blocks.GRASS.defaultBlockState(), 2, 0, 0);
        Stage.Actor me = stage.figure(-2.3F, 0.0F, 0.2F, RIGHT);
        LegacyData data = Legacies.data((net.minecraft.world.entity.player.Player) me.entity);
        Stage.Actor pig = stage.mob(EntityType.PIG, -0.7F, 0.0F, 0.2F, LEFT);
        Stage.Actor zombie = stage.mob(EntityType.ZOMBIE, 2.3F, 0.0F, 0.0F, LEFT);

        script.line(0, "tutorial.lorienlegacies.use.lumen.pyrokinesis.1");
        script.at(12, () -> stage.picture(Ability.LUMEN_PYROKINESIS.icon()));
        script.at(22, () -> data.burningHand = true);
        // a mob up close
        script.line(56, "tutorial.lorienlegacies.use.lumen.pyrokinesis.2");
        script.walk(me, 56, 66, -1.6F, 0.0F, 0.2F);
        script.at(70, me::swing);
        script.at(72, pig::incinerate);
        // further off: the fireball forms over the hand
        script.line(112, "tutorial.lorienlegacies.use.lumen.pyrokinesis.3");
        script.at(122, () -> {
            me.swing();
            data.fireball.conjureFrom(FireballCast.HANDS_HOLD_TICKS);
        });
        // held, it grows; the next click throws it
        script.line(150, "tutorial.lorienlegacies.use.lumen.pyrokinesis.4");
        script.at(214, () -> {
            me.swing();
            data.fireball.click();
        });
        float[] size = new float[1];
        script.at(214 + FireballCast.RELEASE_TICK - 1, () -> size[0] = data.fireball.size(0.0F));
        script.at(214 + FireballCast.RELEASE_TICK, () -> {
            Vector3f from = stage.hand(me);
            stage.throwBall(from, new Vector3f(2.2F, 1.0F, 0.0F), 9, Math.max(1.0F, size[0]));
        });
        // the burst: everything it reaches burns to ash
        int burst = 214 + FireballCast.RELEASE_TICK + 9;
        script.at(burst, () -> {
            stage.blast(2.2F, 1.0F, 0.0F);
            zombie.incinerate();
            planks.burnAway(46);
            poppy.burnAway(14);
            grass.burnAway(10);
            for (Stage.Prop block : ground) {
                float dx = block.x + 0.5F - 2.2F;
                float dz = block.z + 0.5F;
                float d = Mth.sqrt(dx * dx + dz * dz);
                if (d < 2.2F) {
                    block.charInto(20 + (int) (d * 10.0F), ModContent.CHARRED_EARTH.defaultBlockState());
                }
            }
        });
        script.line(burst, "tutorial.lorienlegacies.use.lumen.pyrokinesis.5");
        script.at(burst + 70, () -> data.burningHand = false);
        script.length(burst + 110);
        return script;
    }

    // ================================================================== Human Fireball

    /** Switched on, you burn; a pig touching you burns and dies, fire springs up where you walk; it drains fast. */
    static Script humanFireball(ClientLevel level) {
        Script script = new Script("use.lumen.human_fireball", Legacy.LUMEN, level, title("use.lumen.human_fireball"));
        Stage stage = script.stage;
        floor(stage, Blocks.GRASS_BLOCK.defaultBlockState());
        Stage.Actor me = stage.figure(-2.3F, 0.0F, 0.0F, RIGHT);
        Stage.Actor pig = stage.mob(EntityType.PIG, 0.6F, 0.0F, 0.0F, LEFT);
        stage.stamina = 1.0F;

        script.line(0, "tutorial.lorienlegacies.use.lumen.human_fireball.1");
        script.at(12, () -> stage.picture(Ability.LUMEN_HUMAN_FIREBALL.icon()));
        script.at(20, () -> me.onFire(true));
        script.during(20, 201, t -> stage.stamina = Math.max(0.12F, stage.stamina - 0.0048F));
        // what touches you burns and dies; fire springs up at your feet
        script.line(52, "tutorial.lorienlegacies.use.lumen.human_fireball.2");
        script.walk(me, 56, 96, -0.1F, 0.0F, 0.0F);
        List<Stage.Prop> fires = new ArrayList<>();
        script.every(60, 150, 12, () -> fires.add(stage.block(Blocks.FIRE.defaultBlockState(), Mth.floor(me.x), 0.0F, -0.5F)));
        script.at(96, () -> {
            pig.onFire(true);
            pig.die();
        });
        script.walk(me, 122, 152, 1.8F, 0.0F, 0.0F);
        // it drains fast: switch it off on the menu
        script.line(156, "tutorial.lorienlegacies.use.lumen.human_fireball.3");
        script.at(160, () -> me.face(0.0F));
        script.at(196, () -> stage.picture(Ability.LUMEN_HUMAN_FIREBALL.icon()));
        script.at(202, () -> me.onFire(false));
        script.at(216, () -> fires.forEach(Stage.Prop::remove));
        script.length(260);
        return script;
    }
}
