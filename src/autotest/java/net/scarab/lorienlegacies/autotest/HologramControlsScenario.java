package net.scarab.lorienlegacies.autotest;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.scarab.lorienlegacies.client.tutorial.Hologram;
import net.scarab.lorienlegacies.client.tutorial.HologramControls;
import net.scarab.lorienlegacies.client.tutorial.Script;
import net.scarab.lorienlegacies.client.tutorial.Tutorials;
import net.scarab.lorienlegacies.client.vr.Vr;
import net.scarab.lorienlegacies.legacy.Legacy;
import org.lwjgl.glfw.GLFW;

import static net.scarab.lorienlegacies.autotest.LorienAutotest.*;

/**
 * The hologram's controls and pace (piece 18). "hologramcontrols", flat: a gain scene opens its controls; it plays
 * at three quarters of the game's ticks; space pauses and plays; up makes it faster; the right arrow jumps 5 s on,
 * the left one 5 s back (building it again); Escape ends it. Also Accelix's chase, where the figure now keeps
 * running on the spot at the edge. "hologramcontrolsvr" (needs a Vivecraft jar): the controls seen in the eye.
 * Screenshots: run-autotest/screenshots/controls_*.
 */
final class HologramControlsScenario {
    private static final int[] MARK = new int[1];
    private static final Script[] SCRIPT = new Script[1];

    private HologramControlsScenario() {
    }

    private static int time() {
        Script script = Hologram.script();
        return script == null ? -1 : script.time();
    }

    private static void key(Minecraft mc, int key) {
        check("the controls are open (" + mc.screen + ")", mc.screen instanceof HologramControls);
        if (mc.screen != null) {
            mc.screen.keyPressed(key, 0, 0);
        }
    }

    private static void setUp(String who) {
        step(who + ": set up", 20, mc -> {
            mc.options.hideGui = false;
            server(mc, (level, player) -> {
                buildRange(level, player, 14);
                BlockPos o = origin;
                for (int dx = -6; dx <= 6; dx++) {
                    for (int dz = -3; dz <= 10; dz++) {
                        level.setBlock(o.offset(dx, -1, dz), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
                    }
                }
            });
        });
    }

    static void build() {
        String who = "hologramcontrols";
        setUp(who);
        step(who + ": Accelix's gain scene", 0, mc -> {
            Hologram.speed(1.0F);
            check("it plays", Tutorials.showGain(Legacy.ACCELIX));
            check("its controls open with it (" + mc.screen + ")", mc.screen instanceof HologramControls);
            check("the controls do not pause the game", mc.screen != null && !mc.screen.isPauseScreen());
            MARK[0] = time();
        });
        step(who + ": its pace", 40, mc -> {
            int played = time() - MARK[0];
            check("a gain scene plays at three quarters pace: 40 ticks played " + played + " of it", played >= 28 && played <= 32);
            screenshot(mc, "controls_1_playing");
        });
        step(who + ": pause", 0, mc -> {
            key(mc, GLFW.GLFW_KEY_SPACE);
            check("space pauses it", Hologram.paused());
            MARK[0] = time();
        });
        step(who + ": paused", 20, mc -> {
            check("paused, it stays at tick " + MARK[0] + " (" + time() + ")", time() == MARK[0]);
            screenshot(mc, "controls_2_paused");
            key(mc, GLFW.GLFW_KEY_SPACE);
            check("space plays it again", !Hologram.paused());
            for (int i = 0; i < 4; i++) {
                key(mc, GLFW.GLFW_KEY_UP);
            }
            check("up four times: twice as fast (" + Hologram.speed() + "x)", Hologram.speed() == 2.0F);
            MARK[0] = time();
        });
        step(who + ": faster", 20, mc -> {
            int played = time() - MARK[0];
            check("at 2x, 20 ticks play " + played + " of it (30)", played >= 28 && played <= 32);
            screenshot(mc, "controls_3_speed_2x");
            for (int i = 0; i < 6; i++) {
                key(mc, GLFW.GLFW_KEY_DOWN);
            }
            check("down six times: half speed (" + Hologram.speed() + "x)", Hologram.speed() == 0.5F);
            key(mc, GLFW.GLFW_KEY_SPACE);
            MARK[0] = time();
            key(mc, GLFW.GLFW_KEY_RIGHT);
            check("the right arrow jumps 5 s on (" + MARK[0] + " to " + time() + ")", time() == MARK[0] + Hologram.JUMP);
            SCRIPT[0] = Hologram.script();
            MARK[0] = time();
            key(mc, GLFW.GLFW_KEY_LEFT);
            check("the left arrow goes 5 s back (" + MARK[0] + " to " + time() + ")", time() == MARK[0] - Hologram.JUMP);
            check("going back builds the scene again", Hologram.script() != SCRIPT[0]);
            check("still paused", Hologram.paused());
        });
        step(who + ": the edge of the chase", 0, mc -> Hologram.seek(52));
        step(who + ": running on the spot", 3, mc -> screenshot(mc, "controls_4_accelix_running_at_edge"));
        step(who + ": the second chase", 0, mc -> Hologram.seek(290));
        step(who + ": running on the spot again", 3, mc -> {
            check("seeking forward lands on tick 290 (" + time() + ")", time() == 290);
            screenshot(mc, "controls_5_accelix_running_again");
            key(mc, GLFW.GLFW_KEY_ESCAPE);
        });
        waitUntil(who + ": Escape ended it", 40, mc -> !Hologram.showing() && mc.screen == null);
        step(who + ": the speed stays", 0, mc -> {
            check("the speed chosen stays for the next hologram (" + Hologram.speed() + "x)", Hologram.speed() == 0.5F);
            Hologram.speed(1.0F);
        });
    }

    static void buildVr() {
        String who = "hologramcontrolsvr";
        setUp(who);
        step(who + ": in VR", 20, mc -> {
            check("the mod sees that Vivecraft is in VR", Vr.active());
            VrScenario.restHand();
            VrScenario.turnHead(0.0F, 0.0F);
        });
        step(who + ": Accelix's gain scene", 0, mc -> {
            check("it plays", Tutorials.showGain(Legacy.ACCELIX));
            check("its controls open with it (" + mc.screen + ")", mc.screen instanceof HologramControls);
        });
        step(who + ": in the eye", 40, mc -> VrScenario.eyeShot(mc, "controls_vr_1"));
        step(who + ": paused, in the eye", 0, mc -> {
            key(mc, GLFW.GLFW_KEY_SPACE);
            check("paused", Hologram.paused());
        });
        step(who + ": paused, seen", 10, mc -> {
            VrScenario.eyeShot(mc, "controls_vr_2_paused");
            key(mc, GLFW.GLFW_KEY_ESCAPE);
        });
        waitUntil(who + ": ended", 40, mc -> !Hologram.showing() && mc.screen == null);
    }
}
