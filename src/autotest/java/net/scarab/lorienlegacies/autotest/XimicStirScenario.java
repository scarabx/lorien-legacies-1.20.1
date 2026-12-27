package net.scarab.lorienlegacies.autotest;

import static net.scarab.lorienlegacies.autotest.LorienAutotest.buildRange;
import static net.scarab.lorienlegacies.autotest.LorienAutotest.check;
import static net.scarab.lorienlegacies.autotest.LorienAutotest.fail;
import static net.scarab.lorienlegacies.autotest.LorienAutotest.screenshot;
import static net.scarab.lorienlegacies.autotest.LorienAutotest.server;
import static net.scarab.lorienlegacies.autotest.LorienAutotest.step;
import static net.scarab.lorienlegacies.autotest.LorienAutotest.waitUntil;

import net.minecraft.client.CameraType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.scarab.lorienlegacies.bestowal.Bestowal;
import net.scarab.lorienlegacies.client.bestowal.Stirring;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.legacy.Legacy;

/**
 * "ximicstir" (the user, 27 Dec 2026: Ximic's misses fade, "with a final goodbye message on the fifth"). At the cap, all
 * five Ximic rolls miss, a minute apart: each miss shows Ximic stirring, its line fainter each time ("Something vast
 * stirs... and sleeps again.", "It stirs again, fainter...", "Fainter still...", "Barely a flicker..."), and the fifth
 * says goodbye ("The stirring fades. It will not come again."). After it no close call rolls or stirs. Screenshots:
 * run-autotest/screenshots/ximicstir_*.
 */
final class XimicStirScenario {
    private static final String[] LINES = {
            "Something vast stirs... and sleeps again.", "It stirs again, fainter...", "Fainter still...",
            "Barely a flicker...", "The stirring fades. It will not come again."};

    private static void hurt(ServerPlayer player, DamageSource source) {
        player.setHealth(6.0F);
        player.invulnerableTime = 0;
        try {
            java.lang.reflect.Field spawn = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
            spawn.setAccessible(true);
            spawn.setInt(player, 0);
        } catch (ReflectiveOperationException e) {
            fail("cannot reach ServerPlayer.spawnInvulnerableTime: " + e);
        }
        player.hurt(source, 3.0F);
    }

    static void build() {
        step("ximicstir: set up", 5, mc -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            server(mc, (level, player) -> {
                buildRange(level, player, 10);
                LegacyData data = Legacies.data(player);
                for (Legacy legacy : Legacy.values()) {
                    data.remove(legacy);
                }
                for (Legacy legacy : new Legacy[] {Legacy.TELEKINESIS, Legacy.LUMEN, Legacy.SUBMARI, Legacy.GLACEN, Legacy.AVEX, Legacy.NOXEN}) {
                    data.add(legacy);
                }
                data.setXimicRolls(0);
                data.clearTries();
                Bestowal.dice = () -> 0.99;                      // every roll misses
                check("at the cap", Bestowal.atCap(data));
            });
        });
        for (int i = 1; i <= Bestowal.XIMIC_ROLLS; i++) {
            int roll = i;
            step("ximicstir: roll " + roll, 2, mc -> server(mc, (level, player) -> {
                LegacyData data = Legacies.data(player);
                data.setLastTry(Legacy.XIMIC, LegacyData.NEVER); // a minute has passed
                hurt(player, level.damageSources().inWall());
                check("roll " + roll + " used, missed (" + data.ximicRolls() + ")", data.ximicRolls() == roll && !data.has(Legacy.XIMIC));
            }));
            step("ximicstir: stirring " + roll, 3, mc -> {
                check("Ximic stirs (" + Stirring.showing() + ", " + Stirring.stage() + ")",
                        Stirring.showing() == Legacy.XIMIC && Stirring.stage() == roll);
                check("\"" + Stirring.line().getString() + "\"", Stirring.line().getString().equals(LINES[roll - 1]));
            });
            if (roll == 1 || roll == Bestowal.XIMIC_ROLLS) {
                step("ximicstir: picture " + roll, 10, mc -> screenshot(mc, "ximicstir_" + roll));
            }
            waitUntil("ximicstir: stirring " + roll + " gone", 90, mc -> Stirring.showing() == null);
        }
        step("ximicstir: after the last", 2, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            data.setLastTry(Legacy.XIMIC, LegacyData.NEVER);
            Bestowal.dice = () -> 0.0;
            hurt(player, level.damageSources().inWall());
            check("after all 5, even the luckiest close call: no roll, no Ximic", data.ximicRolls() == Bestowal.XIMIC_ROLLS && !data.has(Legacy.XIMIC));
        }));
        step("ximicstir: no stirring", 3, mc -> {
            check("and nothing stirs (" + Stirring.showing() + ")", Stirring.showing() == null);
            server(mc, (level, player) -> {
                Bestowal.dice = Bestowal.FAIR;
                player.setHealth(20.0F);
                LegacyData data = Legacies.data(player);
                for (Legacy legacy : Legacy.values()) {
                    data.remove(legacy);
                }
                data.add(Legacy.TELEKINESIS);
                data.setXimicRolls(0);
                data.clearTries();
            });
        });
    }
}
