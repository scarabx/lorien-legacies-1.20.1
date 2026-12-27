package net.scarab.lorienlegacies.autotest;

import static net.scarab.lorienlegacies.autotest.LorienAutotest.check;
import static net.scarab.lorienlegacies.autotest.LorienAutotest.server;
import static net.scarab.lorienlegacies.autotest.LorienAutotest.step;

import net.scarab.lorienlegacies.bestowal.Bestowal;
import net.scarab.lorienlegacies.command.LegacyCommand;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.legacy.Legacy;

/**
 * "legacylist" (the user, 27 Dec 2026: "make the list command name the time you have to wait, the time left"): the op
 * command's line shows each legacy's wait with the seconds left, soonest first; a legacy you have, or whose wait is
 * over, is left out; with no waits it says so; at the cap it shows Ximic's roll. The command itself runs.
 */
final class LegacyListScenario {
    static void build() {
        step("legacylist: the waits", 5, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            for (Legacy legacy : Legacy.values()) {
                data.remove(legacy);
            }
            data.add(Legacy.TELEKINESIS);
            data.clearTries();
            String line = LegacyCommand.line(player);
            check("no waits: the list says so (" + line + ")", line.contains("no waits"));

            long now = level.getGameTime();
            data.setLastTry(Legacy.LUMEN, now - 20 * 12);      // 18 s left
            data.setLastTry(Legacy.REGENERAS, now - 20 * 25);  // 5 s left
            data.setLastTry(Legacy.SUBMARI, now - 20 * 40);    // over
            data.add(Legacy.AVEX);
            data.setLastTry(Legacy.AVEX, now - 20);            // you have it
            line = LegacyCommand.line(player);
            check("the waits with the seconds left, soonest first (" + line + ")", line.contains("waits: regeneras 5 s, lumen 18 s"));
            String waits = line.substring(line.indexOf("waits:"));
            check("a wait that is over, and a legacy you have, are left out (" + waits + ")", !waits.contains("submari") && !waits.contains("avex"));

            int ran = level.getServer().getCommands().performPrefixedCommand(
                    level.getServer().createCommandSourceStack(), "ll legacy list " + player.getGameProfile().getName());
            check("the command runs (" + ran + ")", ran == 1);

            for (Legacy legacy : new Legacy[] {Legacy.LUMEN, Legacy.SUBMARI, Legacy.GLACEN, Legacy.NOXEN}) {
                data.add(legacy);
            }
            line = LegacyCommand.line(player);
            check("at the cap: Ximic's rolls instead (" + line + ")", Bestowal.atCap(data) && line.contains("Ximic 0 of 5 rolls used (2% each), the next close call in a danger rolls"));
            data.setXimicRolls(2);
            data.setLastTry(Legacy.XIMIC, now - 20 * 12);      // 48 s left
            line = LegacyCommand.line(player);
            check("Ximic's rolls used and the time to the next (" + line + ")", line.contains("Ximic 2 of 5 rolls used (2% each), next roll in 48 s"));
            data.setXimicRolls(5);
            line = LegacyCommand.line(player);
            check("all 5 used: no more (" + line + ")", line.contains("5 of 5 rolls used (2% each), no more"));
            data.setXimicRolls(0);
            for (Legacy legacy : Legacy.values()) {
                data.remove(legacy);
            }
            data.add(Legacy.TELEKINESIS);
            data.clearTries();
        }));
    }
}
