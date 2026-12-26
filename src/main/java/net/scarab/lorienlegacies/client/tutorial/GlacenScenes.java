package net.scarab.lorienlegacies.client.tutorial;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.scarab.lorienlegacies.ability.Freezing;
import net.scarab.lorienlegacies.ability.IcicleCast;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;

/**
 * Glacen's Cryokinesis tutorial (piece 22), as Lumen's Pyrokinesis has its own (LumenScenes): the frost hand, a mob
 * frozen in ice and shattered, icicles formed over the hand and launched, a mob impaled on spikes from the ground.
 * In the scene's units: a block each, the floor's top at y 0, x to your right, z towards you.
 */
final class GlacenScenes {
    private static final float RIGHT = -90.0F;
    private static final float LEFT = 90.0F;

    private GlacenScenes() {
    }

    private static String line(int n) {
        return "tutorial.lorienlegacies.use.glacen.cryokinesis." + n;
    }

    static Script cryokinesis(ClientLevel level) {
        Script script = new Script("use.glacen.cryokinesis", Legacy.GLACEN, level,
                Component.translatable("tutorial.lorienlegacies.title.use.glacen.cryokinesis"));
        Stage stage = script.stage;
        LumenScenes.floor(stage, Blocks.SNOW_BLOCK.defaultBlockState());
        Stage.Actor me = stage.figure(-2.3F, 0.0F, 0.2F, RIGHT);
        LegacyData data = Legacies.data((net.minecraft.world.entity.player.Player) me.entity);
        Stage.Actor pig = stage.mob(EntityType.PIG, -0.7F, 0.0F, 0.2F, LEFT);
        Stage.Actor zombie = stage.mob(EntityType.ZOMBIE, 2.3F, 0.0F, 0.0F, LEFT);

        // the frost hand
        script.line(0, line(1));
        script.at(12, () -> stage.picture(Ability.GLACEN_CRYOKINESIS.icon()));
        script.at(22, () -> data.frostHand = true);
        // a mob up close: frozen in a block of ice
        script.line(56, line(2));
        script.walk(me, 56, 66, -1.6F, 0.0F, 0.2F);
        script.at(70, me::swing);
        script.at(72, () -> stage.glacen.encase(pig, me));
        // hit again: the ice cracks and shatters, and the mob with it (as Freezing.strike)
        script.line(104, line(3));
        script.at(128, me::swing);
        script.at(130, () -> stage.glacen.crack(pig));
        script.at(130 + Freezing.STRIKE_TICKS, () -> stage.glacen.shatter(pig));
        // further off: an icicle forms over the hand; held, more form, up to three
        script.line(170, line(4));
        script.at(180, () -> {
            me.swing();
            data.icicles.conjureFrom(0);
        });
        script.line(206, line(5));
        int launch = 262;
        script.at(launch, () -> {
            me.swing();
            data.icicles.click();
        });
        int fly = 7;
        script.at(launch + IcicleCast.RELEASE_TICK, () -> stage.glacen.throwIcicles(stage.hand(me), zombie.centre(), fly, IcicleCast.MAX));
        script.at(launch + IcicleCast.RELEASE_TICK + fly, () -> stage.glacen.struck(zombie, stage.hand(me)));
        // both clicks, looking at it: spikes of ice burst from the ground and impale it
        int impale = launch + 60;
        script.line(impale, line(6));
        script.at(impale + 16, me::swing);
        // it dies at once on the spikes: no red flash, as in the game
        script.at(impale + 16, () -> stage.glacen.impale(zombie, me, 0.62F));
        script.at(impale + 16 + Freezing.ERUPT_TICKS + Freezing.IMPALE_HOLD_TICKS, () -> {
            stage.glacen.shatterSpikes();
            zombie.die();
            zombie.entity.hurtTime = 0;
        });
        script.line(impale + 100, line(7));
        script.at(impale + 170, () -> data.frostHand = false);
        script.length(impale + 200);
        return script;
    }
}
