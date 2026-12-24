package net.scarab.lorienlegacies.autotest;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import net.scarab.lorienlegacies.client.tutorial.Hologram;
import net.scarab.lorienlegacies.client.tutorial.Script;
import net.scarab.lorienlegacies.client.tutorial.Tutorials;
import net.scarab.lorienlegacies.client.vr.Vr;
import net.scarab.lorienlegacies.legacy.Ability;

import static net.scarab.lorienlegacies.autotest.LorienAutotest.*;

/**
 * How every ability is used (piece 18). "usescenes", flat: every ability has a use scene; each of the 20 new ones is
 * played and jumped to each of its lines, the words checked against the lines and a screenshot taken at each.
 * "usescenesvr" (needs a Vivecraft jar): three of them seen in the eye. Screenshots: run-autotest/screenshots/use_*.
 */
final class UseScenesScenario {
    private static final Ability[] NEW = {
            Ability.ACCELIX_SPEED, Ability.AVEX_FLIGHT, Ability.NOXEN_SIGHT, Ability.REGENERAS_HEALING,
            Ability.SUBMARI_BREATHING, Ability.GLACEN_ICEBALL, Ability.GLACEN_ICICLES, Ability.GLACEN_ICE_HANDS,
            Ability.GLACEN_FREEZE_WATER, Ability.KINETIC_CHARGE, Ability.NOVIS_INVISIBILITY, Ability.PONDUS_SKIN,
            Ability.PONDUS_INTANGIBILITY, Ability.STURMA_LIGHTNING, Ability.STURMA_WEATHER, Ability.TELEKINESIS_PUSH,
            Ability.TELEKINESIS_PULL, Ability.TELEKINESIS_MOVE, Ability.TELEKINESIS_DEFLECT, Ability.TELETRAS_TELEPORT};

    private UseScenesScenario() {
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

    private static void start(String who, Ability ability) {
        step(who + ": " + ability.id + " starts", 0, mc -> {
            check(ability.id + " plays", Tutorials.showUse(ability));
            Script script = Hologram.script();
            check("it is " + ability.id + "'s (" + (script == null ? "nothing" : script.id) + ")",
                    script != null && script.id.equals("use." + ability.id));
            String title = script == null ? "" : script.title.getString();
            check("its title (" + title + ")", title.equals(ability.legacy.displayName().getString() + ": " + ability.displayName().getString()));
        });
    }

    /** Jumps to {@code at}, plays a few ticks, checks the words are line {@code n} and takes a picture. */
    private static void moment(String who, Ability ability, int n, int at, boolean vr) {
        step(who + ": " + ability.id + " line " + n, 0, mc -> {
            Script script = Hologram.script();
            check(ability.id + " is still playing", script != null && script.id.equals("use." + ability.id));
            script.skipTo(at);
        });
        step(who + ": " + ability.id + " line " + n + ", seen", 4, mc -> {
            String words = Component.translatable("tutorial.lorienlegacies.use." + ability.id + "." + n).getString();
            String shown = line();
            check(ability.id + " " + n + ": the words are \"" + words + "\" (" + shown + ")",
                    shown.equals(words) && !shown.startsWith("tutorial."));
            String name = "use_" + ability.id.replace('.', '_') + "_" + n;
            if (vr) {
                VrScenario.eyeShot(mc, name + "_vr");
            } else {
                screenshot(mc, name);
            }
        });
    }

    private static void end(String who, Ability ability) {
        step(who + ": " + ability.id + " ends", 0, mc -> {
            Script script = Hologram.script();
            check(ability.id + "'s scene is playing", script != null);
            script.skipTo(10000);
            check("it is done (" + script.time() + " ticks)", script.done());
        });
        waitUntil(who + ": " + ability.id + " gone", 60, mc -> !Hologram.showing() && mc.screen == null);
    }

    static void build() {
        String who = "usescenes";
        setUp(who);
        step(who + ": every ability", 0, mc -> {
            for (Ability each : Ability.values()) {
                check(each.id + " has a use scene", Tutorials.hasUse(each));
            }
        });
        for (Ability ability : NEW) {
            start(who, ability);
            // the times of the lines are read once it plays: line n at its start, plus 14 ticks into it
            for (int n = 1; n <= 4; n++) {
                int line = n;
                step(who + ": " + ability.id + " line " + n, 0, mc -> {
                    Script script = Hologram.script();
                    int[] times = script.lineTimes();
                    if (line > times.length) {
                        return;
                    }
                    int to = line < times.length ? Math.min(times[line - 1] + 14, times[line] - 1) : times[line - 1] + 14;
                    script.skipTo(to);
                });
                step(who + ": " + ability.id + " line " + n + ", seen", 4, mc -> {
                    Script script = Hologram.script();
                    if (line > script.lineTimes().length) {
                        return;
                    }
                    String words = Component.translatable("tutorial.lorienlegacies.use." + ability.id + "." + line).getString();
                    String shown = line();
                    check(ability.id + " " + line + ": the words are \"" + words + "\" (" + shown + ")",
                            shown.equals(words) && !shown.startsWith("tutorial."));
                    screenshot(mc, "use_" + ability.id.replace('.', '_') + "_" + line);
                });
            }
            end(who, ability);
        }
    }

    static void buildVr() {
        String who = "usescenesvr";
        setUp(who);
        step(who + ": in VR", 20, mc -> {
            check("the mod sees that Vivecraft is in VR", Vr.active());
            VrScenario.restHand();
            VrScenario.turnHead(0.0F, 0.0F);
        });
        start(who, Ability.GLACEN_FREEZE_WATER);
        moment(who, Ability.GLACEN_FREEZE_WATER, 3, 130, true);
        end(who, Ability.GLACEN_FREEZE_WATER);
        start(who, Ability.PONDUS_SKIN);
        moment(who, Ability.PONDUS_SKIN, 2, 66, true);
        end(who, Ability.PONDUS_SKIN);
        start(who, Ability.TELEKINESIS_PUSH);
        moment(who, Ability.TELEKINESIS_PUSH, 2, 68, true);
        end(who, Ability.TELEKINESIS_PUSH);
    }
}
