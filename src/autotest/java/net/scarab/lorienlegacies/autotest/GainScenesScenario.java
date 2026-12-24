package net.scarab.lorienlegacies.autotest;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import net.scarab.lorienlegacies.client.tutorial.Hologram;
import net.scarab.lorienlegacies.client.tutorial.Script;
import net.scarab.lorienlegacies.client.tutorial.Tutorials;
import net.scarab.lorienlegacies.client.vr.Vr;
import net.scarab.lorienlegacies.legacy.Legacy;

import static net.scarab.lorienlegacies.autotest.LorienAutotest.*;

/**
 * How every legacy is gained (piece 17). "gainscenes", flat: every legacy but Telekinesis has a gain scene; each is
 * played and jumped to three of its moments (the danger, the stirring, what it does once it wakes), its words
 * checked against the lines and a screenshot taken at each. "gainscenesvr" (needs a Vivecraft jar): two of them
 * seen in the eye, the water and the storm. Screenshots: run-autotest/screenshots/gain_*.
 */
final class GainScenesScenario {
    private static final String G = "tutorial.lorienlegacies.gain.";

    private GainScenesScenario() {
    }

    private static Component key(String key) {
        return Component.translatable(G + key);
    }

    private static Component yours(Legacy legacy) {
        return Component.translatable(G + "yours", legacy.displayName());
    }

    private static String line() {
        Script script = Hologram.script();
        Component line = script == null ? null : script.line();
        return line == null ? "" : line.getString();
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

    /** Plays {@code legacy}'s gain scene and checks it is the one. */
    private static void start(String who, Legacy legacy) {
        step(who + ": " + legacy.id + " starts", 0, mc -> {
            check(legacy.id + " has a gain scene", Tutorials.hasGain(legacy));
            check("it plays", Tutorials.showGain(legacy));
            Script script = Hologram.script();
            check("it is " + legacy.id + "'s (" + (script == null ? "nothing" : script.id) + ")",
                    script != null && script.id.equals("gain." + legacy.id));
        });
    }

    /** Jumps the scene to tick {@code at}, lets it play a few ticks, checks the words and takes a picture. */
    private static void moment(String who, Legacy legacy, int at, Component words, String what, boolean vr) {
        step(who + ": " + legacy.id + " " + what, 0, mc -> {
            Script script = Hologram.script();
            check(legacy.id + " is still playing", script != null && script.id.equals("gain." + legacy.id));
            script.skipTo(at);
        });
        step(who + ": " + legacy.id + " " + what + ", seen", 4, mc -> {
            String shown = line();
            check(legacy.id + " " + what + ": the words are \"" + words.getString() + "\" (" + shown + ")",
                    shown.equals(words.getString()) && !shown.startsWith("tutorial."));
            String name = "gain_" + legacy.id + "_" + what.replace(' ', '_');
            if (vr) {
                VrScenario.eyeShot(mc, name + "_vr");
            } else {
                screenshot(mc, name);
            }
        });
    }

    private static void end(String who, Legacy legacy) {
        step(who + ": " + legacy.id + " ends", 0, mc -> {
            Script script = Hologram.script();
            check(legacy.id + "'s scene ends by itself", script != null);
            script.skipTo(10000);
            check("it is done (" + script.time() + " ticks)", script.done());
        });
        waitUntil(who + ": " + legacy.id + " gone", 60, mc -> !Hologram.showing());
    }

    static void build() {
        String who = "gainscenes";
        setUp(who);
        step(who + ": which legacies", 0, mc -> {
            for (Legacy legacy : Legacy.values()) {
                boolean telekinesis = legacy == Legacy.TELEKINESIS;
                check(legacy.id + (telekinesis ? " (everyone has it) has no gain scene" : " has a gain scene"),
                        Tutorials.hasGain(legacy) != telekinesis);
            }
        });
        Component stirs = key("stirs");
        scene(who, Legacy.SUBMARI, 60, key("submari.1"), 118, stirs, 340, key("submari.now"));
        scene(who, Legacy.GLACEN, 60, key("glacen.1"), 118, stirs, 330, key("glacen.now"));
        scene(who, Legacy.PONDUS, 60, key("pondus.1"), 118, stirs, 338, key("pondus.now"));
        scene(who, Legacy.AVEX, 66, key("avex.2"), 100, key("avex.3"), 322, key("avex.now"));
        scene(who, Legacy.KINETIC_DETONATION, 60, key("kinetic_detonation.1"), 118, stirs, 350, key("kinetic_detonation.now"));
        scene(who, Legacy.ACCELIX, 60, key("accelix.1"), 118, stirs, 319, key("accelix.now"));
        scene(who, Legacy.NOVIS, 60, key("novis.1"), 118, stirs, 326, key("novis.now"));
        scene(who, Legacy.TELETRAS, 60, key("teletras.1"), 118, stirs, 328, key("teletras.now"));
        scene(who, Legacy.NOXEN, 60, key("noxen.1"), 118, stirs, 330, key("noxen.now"));
        scene(who, Legacy.STURMA, 57, key("sturma.1"), 118, stirs, 327, key("sturma.now"));
        scene(who, Legacy.REGENERAS, 60, key("regeneras.1"), 118, key("regeneras.3"), 322, key("regeneras.now"));
        scene(who, Legacy.XIMIC, 60, key("ximic.1"), 118, stirs, 422, yours(Legacy.ACCELIX));
        // the wake itself, once: Submari's, with its name in the words
        start(who, Legacy.SUBMARI);
        moment(who, Legacy.SUBMARI, 312, yours(Legacy.SUBMARI), "wakes", false);
        end(who, Legacy.SUBMARI);
    }

    private static void scene(String who, Legacy legacy, int danger, Component dangerWords, int stir, Component stirWords,
                              int now, Component nowWords) {
        start(who, legacy);
        moment(who, legacy, danger, dangerWords, "1 danger", false);
        moment(who, legacy, stir, stirWords, "2 stirs", false);
        moment(who, legacy, now, nowWords, "3 woken", false);
        end(who, legacy);
    }

    /** In VR: the water and the storm, seen in the eye. */
    static void buildVr() {
        String who = "gainscenesvr";
        setUp(who);
        step(who + ": in VR", 20, mc -> {
            check("the mod sees that Vivecraft is in VR", Vr.active());
            VrScenario.restHand();
            VrScenario.turnHead(0.0F, 0.0F);
        });
        start(who, Legacy.SUBMARI);
        moment(who, Legacy.SUBMARI, 60, key("submari.1"), "1 danger", true);
        end(who, Legacy.SUBMARI);
        start(who, Legacy.STURMA);
        moment(who, Legacy.STURMA, 327, key("sturma.now"), "3 woken", true);
        end(who, Legacy.STURMA);
        start(who, Legacy.NOXEN);
        moment(who, Legacy.NOXEN, 60, key("noxen.1"), "1 danger", true);
        end(who, Legacy.NOXEN);
    }
}
