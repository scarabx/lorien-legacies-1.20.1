package net.scarab.lorienlegacies.autotest;

import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;
import net.scarab.lorienlegacies.stamina.StaminaRules;

import static net.scarab.lorienlegacies.autotest.LorienAutotest.*;

/**
 * The player's legacy data (no status effects): it reaches the client, and it survives death, a trip
 * to another dimension, and saving and loading the world, including an id this build does not know.
 */
final class DataScenario {
    private static final String UNKNOWN = "lorienlegacies_test_unknown";

    private DataScenario() {
    }

    static void build() {
        step("data: set up", 5, mc -> server(mc, (level, player) -> {
            buildRange(level, player, 8);
            LegacyData data = Legacies.data(player);
            data.add(Legacy.AVEX);
            data.add(Legacy.PONDUS);
            data.addRawLegacyId(UNKNOWN);
            data.setOn(Ability.PONDUS_SKIN, true);
            data.setStamina(50.0F);
        }));
        waitUntil("data: the client has its copy", 100, mc -> {
            LegacyData data = Legacies.data(mc.player);
            return data.has(Legacy.PONDUS) && data.isOn(Ability.PONDUS_SKIN) && data.stamina() < 60.0F;
        });
        step("data: client copy", 0, mc -> {
            LegacyData data = Legacies.data(mc.player);
            check("client: Avex and Pondus", data.has(Legacy.AVEX) && data.has(Legacy.PONDUS));
            check("client: Avex flight starts switched on (a passive)", data.isOn(Ability.AVEX_FLIGHT));
            check("client: unknown id carried along", data.legacyIds().contains(UNKNOWN));
            check("client: no status effects on the player", mc.player.getActiveEffects().isEmpty());
        });

        // --- death
        step("data: die", 5, mc -> server(mc, (level, player) -> player.kill()));
        waitUntil("data: death screen", 100, mc -> mc.player.isDeadOrDying());
        step("data: respawn", 5, mc -> mc.player.respawn());
        waitUntil("data: alive again", 200, mc -> mc.player.isAlive() && Legacies.data(mc.player).has(Legacy.PONDUS));
        step("data: after death", 10, mc -> {
            check("client after death: legacies back", Legacies.data(mc.player).has(Legacy.AVEX));
            server(mc, (level, player) -> {
                LegacyData data = Legacies.data(player);
                check("after death: legacies kept", data.has(Legacy.AVEX) && data.has(Legacy.PONDUS));
                check("after death: switches kept", data.isOn(Ability.PONDUS_SKIN));
                check("after death: unknown id kept", data.legacyIds().contains(UNKNOWN));
                check("after death: a fresh body has a full bar (" + fmt(data.stamina()) + ")", data.stamina() > StaminaRules.MAX - 5.0F);
            });
        });

        // --- another dimension
        step("data: to the Nether", 5, mc -> server(mc, (level, player) -> {
            ServerLevel nether = level.getServer().getLevel(Level.NETHER);
            player.teleportTo(nether, 0.5, 128.0, 0.5, 0.0F, 0.0F);
        }));
        waitUntil("data: in the Nether", 300, mc -> mc.level.dimension() == Level.NETHER && Legacies.data(mc.player).has(Legacy.PONDUS));
        step("data: in the Nether", 10, mc -> {
            check("client in the Nether: legacies there", Legacies.data(mc.player).has(Legacy.AVEX));
            server(mc, (level, player) -> check("server in the Nether: legacies there", Legacies.data(player).has(Legacy.PONDUS)
                    && Legacies.data(player).legacyIds().contains(UNKNOWN)));
        });
        step("data: back home", 5, mc -> server(mc, (level, player) -> {
            ServerLevel overworld = level.getServer().getLevel(Level.OVERWORLD);
            player.teleportTo(overworld, origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, 0.0F);
        }));
        waitUntil("data: back in the Overworld", 300, mc -> mc.level.dimension() == Level.OVERWORLD && Legacies.data(mc.player).has(Legacy.PONDUS));

        // --- save and load
        step("data: before saving", 5, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            data.setOn(Ability.PONDUS_SKIN, false);
            data.setOn(Ability.AVEX_FLIGHT, false); // a passive switched off: not the default, and it drains nothing
            data.setStamina(33.0F);
            data.lastDrainTick = player.tickCount;
        }));
        saveAndReload("data");
        step("data: after loading", 5, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            check("after loading: legacies kept", data.has(Legacy.AVEX) && data.has(Legacy.PONDUS));
            check("after loading: switches kept as they were", !data.isOn(Ability.AVEX_FLIGHT) && !data.isOn(Ability.PONDUS_SKIN));
            check("after loading: unknown id kept", data.legacyIds().contains(UNKNOWN));
            check("after loading: stamina kept (" + fmt(data.stamina()) + ")", data.stamina() >= 30.0F && data.stamina() <= 50.0F);
            data.setOn(Ability.AVEX_FLIGHT, true);
        }));
        step("data: client after loading", 5, mc ->
                check("client after loading: legacies there", Legacies.data(mc.player).has(Legacy.PONDUS)));
    }
}
