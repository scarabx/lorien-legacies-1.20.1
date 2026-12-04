package net.scarab.lorienlegacies.autotest;

import net.minecraft.client.CameraType;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.scarab.lorienlegacies.ability.BodyLegacies;
import net.scarab.lorienlegacies.ability.VanillaEffects;
import net.scarab.lorienlegacies.client.LorienLegaciesClient;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;

import java.util.List;

import static net.scarab.lorienlegacies.autotest.LorienAutotest.*;

/**
 * Noxen's Night Vision and Submari's Water Breathing are free and keep working while exhausted (the user,
 * 4 Dec 2026), while every other legacy stops (Novis here). An exhausted player at 0 stamina sees in the
 * dark and breathes under water for three seconds without losing air or paying stamina. Screenshots:
 * freepassives_radial_exhausted (their two icons bright, Novis dimmed, the caption naming the two),
 * freepassives_night.
 */
final class FreePassivesScenario {
    private static final String DRAIN = "freepassives drain";

    private FreePassivesScenario() {
    }

    /** A one-block shaft of water, two deep at the player's feet and head, walled with glass and capped. */
    private static void shaft(net.minecraft.server.level.ServerLevel level, boolean water) {
        for (int dy = 0; dy <= 3; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    BlockPos pos = origin.offset(dx, dy, dz);
                    boolean middle = dx == 0 && dz == 0 && dy <= 2;
                    level.setBlock(pos, !water ? Blocks.AIR.defaultBlockState()
                            : middle ? Blocks.WATER.defaultBlockState() : Blocks.GLASS.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
    }

    static void build() {
        step("freepassives: set up", 5, mc -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui = false;
            server(mc, (level, player) -> {
                buildRange(level, player, 8);
                LegacyData data = Legacies.data(player);
                data.add(Legacy.NOXEN);
                data.add(Legacy.SUBMARI);
                data.add(Legacy.NOVIS);
                data.setOn(Ability.NOVIS_INVISIBILITY, true);
                // another ability ran the bar dry
                data.setStamina(0.0F);
                data.setExhausted(true);
            });
        });
        waitUntil("freepassives: the client knows", 200, mc -> {
            LegacyData data = Legacies.data(mc.player);
            return data.exhausted() && data.has(Legacy.NOXEN) && data.has(Legacy.SUBMARI) && data.isOn(Ability.NOVIS_INVISIBILITY);
        });

        step("freepassives: exhausted", 2, mc -> {
            check("exhausted, Night Vision still works", Legacies.active(mc.player, Ability.NOXEN_SIGHT));
            check("you see as with Night Vision", VanillaEffects.emulates(mc.player, MobEffects.NIGHT_VISION));
            check("at full strength (" + fmt(GameRenderer.getNightVisionScale(mc.player, 0.0F)) + ")",
                    GameRenderer.getNightVisionScale(mc.player, 0.0F) == 1.0F);
            server(mc, (level, player) -> {
                check("exhausted, Water Breathing still works", Legacies.active(player, Ability.SUBMARI_BREATHING)
                        && BodyLegacies.breathesUnderwater(player));
                check("Novis, which costs stamina, stops", !Legacies.active(player, Ability.NOVIS_INVISIBILITY) && !player.isInvisible());
            });
        });

        // --- under water for three seconds: no air lost, no stamina paid
        step("freepassives: into the water", 2, mc -> server(mc, (level, player) -> {
            shaft(level, true);
            player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, 0.0F);
            player.setAirSupply(player.getMaxAirSupply());
            NUM.put(DRAIN, (double) Legacies.data(player).lastDrainTick);
        }));
        step("freepassives: under water", 60, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            check("the player is under water", player.isEyeInFluid(net.minecraft.tags.FluidTags.WATER));
            check("three seconds under water and no air lost (" + player.getAirSupply() + " of " + player.getMaxAirSupply() + ")",
                    player.getAirSupply() == player.getMaxAirSupply());
            check("no stamina paid for it", data.lastDrainTick == NUM.get(DRAIN).intValue());
            check("still exhausted (" + fmt(data.stamina()) + " stamina)", data.exhausted());
            shaft(level, false);
        }));

        // --- the menu: the two free icons bright, Novis dimmed (the bar emptied again first: it refills
        // after a second and a half, and the menu would show the player recovered)
        step("freepassives: empty the bar again", 0, mc -> server(mc, (level, player) -> {
            Legacies.data(player).setStamina(0.0F);
            Legacies.data(player).setExhausted(true);
        }));
        waitUntil("freepassives: the client sees it empty", 40, mc -> Legacies.data(mc.player).stamina() < 1.0F);
        step("freepassives: open the menu", 0, mc -> LorienLegaciesClient.RADIAL_MENU.setDown(true));
        step("freepassives: menu screenshot", 12, mc -> {
            check("exhausted with the menu open", Legacies.data(mc.player).exhausted());
            List<String> caption = net.scarab.lorienlegacies.client.radial.RadialMenu.exhaustedCaption(Legacies.data(mc.player))
                    .stream().map(net.minecraft.network.chat.Component::getString).toList();
            check("the caption names the two that work on (" + caption + ")",
                    caption.equals(List.of("Exhausted until 20 stamina", "Night Vision and Water Breathing work on")));
            int widest = caption.stream().mapToInt(mc.font::width).max().orElse(0);
            check("each line fits the narrowest menu screen, 320 wide (" + widest + ")", widest < 300);
            screenshot(mc, "freepassives_radial_exhausted");
            LorienLegaciesClient.RADIAL_MENU.setDown(false);
        });

        // --- night: Night Vision lights it, exhausted as you are
        step("freepassives: night", 4, mc -> server(mc, (level, player) -> {
            level.setDayTime(18000);
            player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, 20.0F);
        }));
        waitUntil("freepassives: night on the client", 60, mc -> mc.level.getDayTime() % 24000 > 17000);
        step("freepassives: empty the bar for the night", 0, mc -> server(mc, (level, player) -> {
            Legacies.data(player).setStamina(0.0F);
            Legacies.data(player).setExhausted(true);
        }));
        waitUntil("freepassives: empty at night", 40, mc -> Legacies.data(mc.player).stamina() < 1.0F);
        step("freepassives: night screenshot", 4, mc -> {
            check("still exhausted at night", Legacies.data(mc.player).exhausted());
            check("and Night Vision still on", VanillaEffects.emulates(mc.player, MobEffects.NIGHT_VISION));
            screenshot(mc, "freepassives_night");
            server(mc, (level, player) -> level.setDayTime(6000));
        });
    }
}
