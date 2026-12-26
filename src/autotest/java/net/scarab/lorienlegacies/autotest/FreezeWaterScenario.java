package net.scarab.lorienlegacies.autotest;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;
import net.scarab.lorienlegacies.network.Packets;
import net.scarab.lorienlegacies.stamina.StaminaRules;

import static net.scarab.lorienlegacies.autotest.LorienAutotest.*;

/**
 * Glacen's Freeze Water (the user, 26 Dec 2026: "make it melt, just like frost walker ice"). "freezewater": its own
 * ability on the menu, apart from Cryokinesis; switched on, the still water looked at turns to the game's frosted ice
 * (not lasting ice), for stamina; switched off, the frosted ice melts back into water. Screenshots:
 * run-autotest/screenshots/freezewater_*.
 */
final class FreezeWaterScenario {
    /** The pond's middle, where the player looks. */
    private static BlockPos pond;

    private FreezeWaterScenario() {
    }

    static void build() {
        String who = "freezewater";
        step(who + ": set up", 5, mc -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            server(mc, (level, player) -> {
                buildRange(level, player, 10);
                // a pond of still water three blocks ahead, in a stone basin
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dz = 1; dz <= 5; dz++) {
                        level.setBlock(origin.offset(dx, -2, dz), Blocks.STONE.defaultBlockState(), 2);
                        level.setBlock(origin.offset(dx, -1, dz), Blocks.STONE.defaultBlockState(), 2);
                    }
                }
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = 2; dz <= 4; dz++) {
                        level.setBlock(origin.offset(dx, -1, dz), Blocks.WATER.defaultBlockState(), 2);
                    }
                }
                pond = origin.offset(0, -1, 3);
                Legacies.data(player).add(Legacy.GLACEN);
                player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, 30.0F);
            });
        });
        waitUntil(who + ": Glacen on the client", 200, mc -> mc.player != null && Legacies.data(mc.player).has(Legacy.GLACEN));
        step(who + ": its own icon", 0, mc -> {
            check("Freeze Water is its own switch under Glacen, not part of Cryokinesis",
                    Ability.GLACEN_FREEZE_WATER.legacy == Legacy.GLACEN && Ability.GLACEN_FREEZE_WATER.kind == Ability.Kind.SWITCH
                            && Ability.GLACEN_FREEZE_WATER != Ability.GLACEN_CRYOKINESIS);
            screenshot(mc, "freezewater_0_pond");
        });
        step(who + ": switch it on", 0, mc -> ClientPlayNetworking.send(new Packets.Choose(Ability.GLACEN_FREEZE_WATER.id)));
        waitUntil(who + ": the water freezes", 60, mc -> mc.getSingleplayerServer() != null
                && mc.getSingleplayerServer().overworld().getBlockState(pond).is(Blocks.FROSTED_ICE));
        step(who + ": frosted ice", 5, mc -> {
            screenshot(mc, "freezewater_1_frozen");
            server(mc, (level, player) -> {
                check("it is the game's frosted ice, which melts, not lasting ice", level.getBlockState(pond).is(Blocks.FROSTED_ICE));
                check("freezing it cost stamina (" + fmt(Legacies.data(player).stamina()) + ")",
                        Legacies.data(player).stamina() <= StaminaRules.MAX - StaminaRules.FREEZE_WATER_PER_BLOCK + 0.01F);
            });
        });
        step(who + ": switch it off", 0, mc -> ClientPlayNetworking.send(new Packets.Choose(Ability.GLACEN_FREEZE_WATER.id)));
        step(who + ": off", 5, mc -> server(mc, (level, player) ->
                check("Freeze Water is off", !Legacies.data(player).isOn(Ability.GLACEN_FREEZE_WATER))));
        step(who + ": melting", 80, mc -> screenshot(mc, "freezewater_2_melting"));
        waitUntil(who + ": melted", 600, mc -> mc.getSingleplayerServer() != null
                && mc.getSingleplayerServer().overworld().getBlockState(pond).is(Blocks.WATER));
        step(who + ": water again", 5, mc -> {
            screenshot(mc, "freezewater_3_melted");
            server(mc, (level, player) -> check("the frosted ice melted back into still water, as Frost Walker's does",
                    level.getBlockState(pond) == Blocks.WATER.defaultBlockState()));
        });
    }
}
