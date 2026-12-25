package net.scarab.lorienlegacies.autotest;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.client.LorienLegaciesClient;
import net.scarab.lorienlegacies.client.radial.RadialMenu;
import net.scarab.lorienlegacies.client.bestowal.Stirring;
import net.scarab.lorienlegacies.ability.FireballCast;
import net.scarab.lorienlegacies.client.tutorial.Hologram;
import net.scarab.lorienlegacies.client.tutorial.HologramControls;
import net.scarab.lorienlegacies.client.tutorial.Script;
import net.scarab.lorienlegacies.client.tutorial.Tutorials;
import net.scarab.lorienlegacies.client.vr.Vr;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;

import static net.scarab.lorienlegacies.autotest.LorienAutotest.*;

/**
 * The hologram tutorial (piece 15). "tutorial", flat: a legacy you do not have is grey on the radial menu and
 * says how it is gained; a click plays how Lumen is gained (each line at its moment, screenshots along the way),
 * and it ends by itself; with Lumen, a right-click on Pyrokinesis plays how it is used without choosing it, and
 * opening the menu ends it; Human Fireball's scene; walking away ends it. "tutorialvr" (needs a Vivecraft jar):
 * the trigger on the grey Lumen plays the gain scene, the use button on Pyrokinesis the use scene, seen in the
 * eye. Screenshots: run-autotest/screenshots/tutorial_*.
 */
final class TutorialScenario {
    private TutorialScenario() {
    }

    private static RadialMenu.Entry locked(Minecraft mc, Legacy legacy) {
        return RadialMenu.layout(Legacies.data(mc.player)).entries().stream()
                .filter(e -> e.locked() && e.legacy() == legacy).findFirst().orElseThrow();
    }

    private static RadialMenu.Entry ability(Minecraft mc, Ability ability) {
        return RadialMenu.layout(Legacies.data(mc.player)).entries().stream()
                .filter(e -> e.ability() == ability).findFirst().orElseThrow();
    }

    private static String line() {
        Script script = Hologram.script();
        Component line = script == null ? null : script.line();
        return line == null ? "" : line.getString();
    }

    /** Waits for the scene to reach tick {@code at}, then checks its line and takes a screenshot. */
    private static void moment(String name, int at, String lineKey, String shot) {
        moment(name, at, Component.translatable(lineKey), shot);
    }

    private static void moment(String name, int at, Component words, String shot) {
        waitUntil("tutorial: " + name, at + 100, mc -> Hologram.script() != null && Hologram.script().time() >= at);
        step("tutorial: " + name + ", seen", 0, mc -> {
            check(name + ": the words are \"" + words.getString() + "\" (" + line() + ")", line().equals(words.getString()));
            screenshot(mc, shot);
        });
    }

    private static void setUp(String who) {
        step(who + ": set up", 20, mc -> {
            mc.options.hideGui = false;
            server(mc, (level, player) -> {
                buildRange(level, player, 14);
                // something behind the hologram, to see it is see-through: a floor and a wall
                BlockPos o = origin;
                for (int dx = -6; dx <= 6; dx++) {
                    for (int dz = -3; dz <= 10; dz++) {
                        level.setBlock(o.offset(dx, -1, dz), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
                    }
                    for (int dy = 0; dy <= 4; dy++) {
                        level.setBlock(o.offset(dx, dy, 9), (dx + dy) % 2 == 0 ? Blocks.BRICKS.defaultBlockState()
                                : Blocks.OAK_PLANKS.defaultBlockState(), 2);
                    }
                }
                Legacies.data(player).add(Legacy.TELEKINESIS);
                Legacies.data(player).add(Legacy.AVEX);
            });
        });
        waitUntil(who + ": legacies on the client", 200, mc -> Legacies.data(mc.player).has(Legacy.AVEX) && !Legacies.data(mc.player).has(Legacy.LUMEN));
    }

    static void build() {
        setUp("tutorial");

        // --- the menu: Lumen, not yours yet, grey, says how it is gained
        step("tutorial: hold the key", 6, mc -> LorienLegaciesClient.RADIAL_MENU.setDown(true));
        step("tutorial: point at Lumen", 0, mc -> {
            long locked = RadialMenu.layout(Legacies.data(mc.player)).entries().stream().filter(RadialMenu.Entry::locked).count();
            check("every legacy you do not have is on the menu, grey (" + locked + " of 12)", locked == 12);
            RadialMenu.Entry lumen = locked(mc, Legacy.LUMEN);
            check("Lumen's is on the inner circle, with its own picture in grey (" + lumen.icon() + ")",
                    lumen.inner() && lumen.ability() == null && lumen.icon().getPath().equals("dynamic/locked_lumen"));
            RadialMenu.pointAt(lumen);
            check("the pointer is on it", RadialMenu.hovered() != null && RadialMenu.hovered().locked() && RadialMenu.hovered().legacy() == Legacy.LUMEN);
        });
        step("tutorial: the caption", 10, mc -> screenshot(mc, "tutorial_1_menu_locked_lumen"));
        step("tutorial: click Lumen", 0, mc -> RadialMenu.click(0));
        step("tutorial: the gain scene starts", 1, mc -> {
            Script script = Hologram.script();
            check("a click on it plays how Lumen is gained (" + (script == null ? "nothing" : script.id) + ")",
                    script != null && script.id.equals("gain.lumen"));
            check("the menu closed for it", !RadialMenu.isOpen());
            Vec3 at = Hologram.anchor();
            Vec3 eyes = mc.player.getEyePosition();
            check("it stands ahead of you (" + fmt(at.z - eyes.z) + " blocks), below your eyes (" + fmt(eyes.y - at.y) + ")",
                    Math.abs(at.z - eyes.z - 2.8) < 0.05 && Math.abs(at.x - eyes.x) < 0.05 && Math.abs(eyes.y - at.y - 0.65) < 0.05);
            check("Lumen was not given", !Legacies.data(mc.player).has(Legacy.LUMEN));
        });
        step("tutorial: still holding the key", 4, mc -> check("the menu stays shut while the key is still held", !RadialMenu.isOpen()));
        step("tutorial: let go", 0, mc -> LorienLegaciesClient.RADIAL_MENU.setDown(false));
        moment("into the lava", 50, "tutorial.lorienlegacies.gain.lumen.1", "tutorial_2_gain_lava");
        moment("two hearts", 84, "tutorial.lorienlegacies.gain.close_call", "tutorial_3_gain_two_hearts");
        moment("it stirs", 124, "tutorial.lorienlegacies.gain.stirs", "tutorial_4_gain_stirs");
        moment("thirty seconds", 200, "tutorial.lorienlegacies.gain.wait", "tutorial_5_gain_thirty_seconds");
        moment("lava again", 290, "tutorial.lorienlegacies.gain.wait", "tutorial_6_gain_lava_again");
        Component yours = Component.translatable("tutorial.lorienlegacies.gain.yours", Legacy.LUMEN.displayName());
        moment("Lumen wakes", 318, yours, "tutorial_7_gain_wakes");
        moment("the hand burns", 350, yours, "tutorial_8_gain_hand");
        waitUntil("tutorial: it ends by itself", 200, mc -> !Hologram.showing());
        step("tutorial: ended", 0, mc -> check("Lumen still not given by watching it", !Legacies.data(mc.player).has(Legacy.LUMEN)));

        // --- with Lumen: a right-click on Pyrokinesis shows how it is used, without choosing it
        step("tutorial: Lumen", 0, mc -> server(mc, (level, player) -> Legacies.data(player).add(Legacy.LUMEN)));
        waitUntil("tutorial: Lumen on the client", 200, mc -> Legacies.data(mc.player).has(Legacy.LUMEN));
        step("tutorial: hold the key again", 6, mc -> LorienLegaciesClient.RADIAL_MENU.setDown(true));
        step("tutorial: point at Pyrokinesis", 0, mc -> RadialMenu.pointAt(ability(mc, Ability.LUMEN_PYROKINESIS)));
        step("tutorial: its caption", 10, mc -> screenshot(mc, "tutorial_9_menu_pyrokinesis"));
        step("tutorial: right-click it", 0, mc -> RadialMenu.click(1));
        step("tutorial: the use scene starts", 1, mc -> {
            Script script = Hologram.script();
            check("a right-click on it plays how Pyrokinesis is used (" + (script == null ? "nothing" : script.id) + ")",
                    script != null && script.id.equals("use.lumen.pyrokinesis"));
        });
        step("tutorial: let go on it", 0, mc -> LorienLegaciesClient.RADIAL_MENU.setDown(false));
        step("tutorial: not chosen", 6, mc -> check("letting go of the key did not choose Pyrokinesis",
                !Legacies.data(mc.player).isOn(Ability.LUMEN_PYROKINESIS)));
        moment("the hand burns", 40, "tutorial.lorienlegacies.use.lumen.pyrokinesis.1", "tutorial_10_pyro_hand");
        moment("up close", 82, "tutorial.lorienlegacies.use.lumen.pyrokinesis.2", "tutorial_11_pyro_up_close");
        moment("the fireball forms", 132, "tutorial.lorienlegacies.use.lumen.pyrokinesis.3", "tutorial_12_pyro_forms");
        moment("it grows", 205, "tutorial.lorienlegacies.use.lumen.pyrokinesis.4", "tutorial_13_pyro_grown");
        moment("thrown", 224, "tutorial.lorienlegacies.use.lumen.pyrokinesis.4", "tutorial_14_pyro_thrown");
        moment("it bursts", 236, "tutorial.lorienlegacies.use.lumen.pyrokinesis.5", "tutorial_15_pyro_burst");
        moment("ash", 290, "tutorial.lorienlegacies.use.lumen.pyrokinesis.5", "tutorial_16_pyro_ash");

        // --- closing its controls ends it (piece 18: they are open while it plays)
        step("tutorial: close the controls", 0, mc -> {
            check("its controls are open (" + mc.screen + ")", mc.screen instanceof HologramControls);
            mc.screen.onClose();
        });
        waitUntil("tutorial: closing the controls ended it", 40, mc -> !Hologram.showing());

        // --- the rest of Pyrokinesis's scene (piece 20): a block catches, then Human Fireball (both clicks together)
        int burst = 214 + FireballCast.RELEASE_TICK + 9;
        int block = burst + 70;
        int human = block + 70;
        step("tutorial: Pyrokinesis again", 0, mc -> check("Pyrokinesis's scene plays again", Tutorials.showUse(Ability.LUMEN_PYROKINESIS)));
        moment("a block catches", block + 30, "tutorial.lorienlegacies.use.lumen.pyrokinesis.6", "tutorial_17_pyro_block");
        moment("flames climbing", human + 24, "tutorial.lorienlegacies.use.lumen.pyrokinesis.7", "tutorial_18_human_climbing");
        moment("all over", human + 46, "tutorial.lorienlegacies.use.lumen.pyrokinesis.7", "tutorial_19_human_all_over");
        moment("touching you", human + 100, "tutorial.lorienlegacies.use.lumen.pyrokinesis.8", "tutorial_20_human_walks");
        moment("it drains", human + 170, "tutorial.lorienlegacies.use.lumen.pyrokinesis.9", "tutorial_21_human_drains");
        moment("put out", human + 215, "tutorial.lorienlegacies.use.lumen.pyrokinesis.9", "tutorial_22_human_out");

        // --- going away ends it
        step("tutorial: walk away", 0, mc -> server(mc, (level, player) ->
                player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() - 13.5, 0, 0)));
        waitUntil("tutorial: going more than 12 blocks away ended it", 60, mc -> !Hologram.showing());
        step("tutorial: every ability has its use scene", 0, mc -> {
            for (Ability each : Ability.values()) {
                check(each.id + " has a use scene", Tutorials.hasUse(each));
            }
            check("no hologram", !Hologram.showing());
        });
    }

    /** In VR: the trigger on the grey Lumen, then the use button on Pyrokinesis. */
    static void buildVr() {
        setUp("tutorialvr");
        step("tutorialvr: in VR", 20, mc -> {
            check("the mod sees that Vivecraft is in VR", Vr.active());
            VrScenario.restHand();
            VrScenario.turnHead(0.0F, 0.0F);
        });
        step("tutorialvr: hold the key", 6, mc -> LorienLegaciesClient.RADIAL_MENU.setDown(true));
        step("tutorialvr: point at Lumen", 0, mc -> {
            RadialMenu.Entry lumen = locked(mc, Legacy.LUMEN);
            VrScenario.pointAt(mc, lumen.x(), lumen.y());
        });
        step("tutorialvr: on Lumen", 8, mc -> {
            check("the hand is on the grey Lumen", RadialMenu.hovered() != null && RadialMenu.hovered().locked()
                    && RadialMenu.hovered().legacy() == Legacy.LUMEN);
            VrScenario.eyeShot(mc, "tutorial_vr_1_menu_locked");
        });
        step("tutorialvr: the trigger", 0, mc -> KeyMapping.click(mc.options.keyAttack.getDefaultKey()));
        step("tutorialvr: the gain scene", 2, mc -> {
            Script script = Hologram.script();
            check("the trigger on it plays how Lumen is gained (" + (script == null ? "nothing" : script.id) + ")",
                    script != null && script.id.equals("gain.lumen"));
            check("the menu closed for it", !RadialMenu.isOpen());
            LorienLegaciesClient.RADIAL_MENU.setDown(false);
            VrScenario.restHand();
        });
        waitUntil("tutorialvr: into the lava", 200, mc -> Hologram.script() != null && Hologram.script().time() >= 60);
        step("tutorialvr: seen in the eye", 0, mc -> VrScenario.eyeShot(mc, "tutorial_vr_2_gain_lava"));
        waitUntil("tutorialvr: Lumen wakes", 400, mc -> Hologram.script() != null && Hologram.script().time() >= 318);
        step("tutorialvr: wakes, in the eye", 0, mc -> {
            VrScenario.eyeShot(mc, "tutorial_vr_3_gain_wakes");
            Hologram.stop();
        });
        waitUntil("tutorialvr: ended", 60, mc -> !Hologram.showing());

        step("tutorialvr: Lumen", 0, mc -> server(mc, (level, player) -> Legacies.data(player).add(Legacy.LUMEN)));
        waitUntil("tutorialvr: Lumen on the client", 200, mc -> Legacies.data(mc.player).has(Legacy.LUMEN));
        step("tutorialvr: hold the key again", 6, mc -> LorienLegaciesClient.RADIAL_MENU.setDown(true));
        step("tutorialvr: point at Pyrokinesis", 0, mc -> {
            RadialMenu.Entry pyro = ability(mc, Ability.LUMEN_PYROKINESIS);
            VrScenario.pointAt(mc, pyro.x(), pyro.y());
        });
        step("tutorialvr: on Pyrokinesis", 8, mc -> {
            check("the hand is on Pyrokinesis", RadialMenu.hovered() != null && RadialMenu.hovered().ability() == Ability.LUMEN_PYROKINESIS);
            VrScenario.eyeShot(mc, "tutorial_vr_4_menu_pyrokinesis");
        });
        step("tutorialvr: the use button", 0, mc -> KeyMapping.click(mc.options.keyUse.getDefaultKey()));
        step("tutorialvr: the use scene", 2, mc -> {
            Script script = Hologram.script();
            check("the use button on it plays how Pyrokinesis is used (" + (script == null ? "nothing" : script.id) + ")",
                    script != null && script.id.equals("use.lumen.pyrokinesis"));
            check("...and did not choose it", !Legacies.data(mc.player).isOn(Ability.LUMEN_PYROKINESIS));
            LorienLegaciesClient.RADIAL_MENU.setDown(false);
            VrScenario.restHand();
        });
        waitUntil("tutorialvr: the fireball grown", 300, mc -> Hologram.script() != null && Hologram.script().time() >= 205);
        step("tutorialvr: grown, in the eye", 0, mc -> VrScenario.eyeShot(mc, "tutorial_vr_5_pyro_grown"));
        waitUntil("tutorialvr: burst", 100, mc -> Hologram.script() != null && Hologram.script().time() >= 238);
        step("tutorialvr: burst, in the eye", 0, mc -> {
            VrScenario.eyeShot(mc, "tutorial_vr_6_pyro_burst");
            check("still not chosen", !Legacies.data(mc.player).isOn(Ability.LUMEN_PYROKINESIS));
            Hologram.stop();
        });
        waitUntil("tutorialvr: ended", 60, mc -> !Hologram.showing());
        // a legacy stirring after a close call (piece 16) hangs in front of the eyes too
        step("tutorialvr: before the stirring", 5, mc -> VrScenario.eyeShot(mc, "tutorial_vr_6b_before_stirring"));
        step("tutorialvr: Lumen stirs", 5, mc -> Stirring.start(Legacy.LUMEN, 3));
        step("tutorialvr: stirring, in the eye", 17, mc -> {
            check("a stirring shows in VR (" + Stirring.showing() + ")", Stirring.showing() == Legacy.LUMEN);
            VrScenario.eyeShot(mc, "tutorial_vr_7_stirring");
        });
        waitUntil("tutorialvr: the stirring gone", 80, mc -> Stirring.showing() == null);
    }
}
