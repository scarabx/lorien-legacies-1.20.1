package net.scarab.lorienlegacies.autotest;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;
import net.scarab.lorienlegacies.stamina.StaminaRules;

import static net.scarab.lorienlegacies.autotest.LorienAutotest.*;

/**
 * Stamina drain of the quiet legacies (the user, 4 Dec 2026): Novis drains slowly standing still and
 * as fast as before while moving; Submari's water breathing and Noxen's night vision cost nothing.
 */
final class DrainScenario {
    private static final int TICKS = 40;

    private DrainScenario() {
    }

    private static void full(LegacyData data) {
        data.setStamina(StaminaRules.MAX);
        data.setExhausted(false);
    }

    static void build() {
        step("drain: set up", 5, mc -> server(mc, (level, player) -> {
            buildRange(level, player, 24);
            for (int dz = 0; dz <= 22; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    level.setBlock(origin.offset(dx, -1, dz), Blocks.STONE.defaultBlockState(), 2);
                }
            }
            LegacyData data = Legacies.data(player);
            data.add(Legacy.NOVIS);
            data.add(Legacy.SUBMARI);
            data.add(Legacy.NOXEN);
            data.setOn(Ability.NOVIS_INVISIBILITY, true);
            full(data);
            markServerTick(level, "still");
        }));

        // --- Novis standing still: slow
        waitUntil("drain: Novis still for 2 s", 200, mc -> serverTicksSince(mc, "still", TICKS));
        step("drain: Novis still", 0, mc -> server(mc, (level, player) -> {
            float used = StaminaRules.MAX - Legacies.data(player).stamina();
            NUM.put("still", (double) used);
            check("Novis standing still drains slowly: " + fmt(used) + " in 2 s (about 0.32; was 0.8)", used > 0.15F && used < 0.5F);
            check("...and the player is invisible", player.isInvisible());
            full(Legacies.data(player));
            markServerTick(level, "walk");
        }));

        // --- Novis walking: as fast as before
        step("drain: walk", 0, mc -> {
            mc.player.setYRot(0.0F);
            mc.options.keyUp.setDown(true);
        });
        waitUntil("drain: walked for 2 s", 200, mc -> serverTicksSince(mc, "walk", TICKS));
        step("drain: Novis walking", 0, mc -> {
            mc.options.keyUp.setDown(false);
            server(mc, (level, player) -> {
                float used = StaminaRules.MAX - Legacies.data(player).stamina();
                check("Novis walking drains as before: " + fmt(used) + " in 2 s (about 1.1-1.2)", used > 0.9F && used < 1.6F);
                check("...far faster than standing still", used > NUM.get("still") * 2.5);
                Legacies.data(player).setOn(Ability.NOVIS_INVISIBILITY, false);
            });
        });

        // --- Submari under water and Noxen: free
        step("drain: under water", 5, mc -> server(mc, (level, player) -> {
            BlockPos at = origin.offset(0, 0, 4);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    for (int dy = 0; dy <= 2; dy++) {
                        level.setBlock(at.offset(dx, dy, dz), Blocks.WATER.defaultBlockState(), 2);
                    }
                }
            }
            player.connection.teleport(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
            full(Legacies.data(player));
            markServerTick(level, "water");
        }));
        waitUntil("drain: 2 s under water", 200, mc -> serverTicksSince(mc, "water", TICKS));
        step("drain: free", 0, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            check("the player is under water", player.isUnderWater());
            check("water breathing on, night vision on", data.isOn(Ability.SUBMARI_BREATHING) && data.isOn(Ability.NOXEN_SIGHT));
            check("Submari breathes", player.getAirSupply() == player.getMaxAirSupply());
            check("water breathing and night vision cost nothing (" + fmt(data.stamina()) + ")", data.stamina() >= StaminaRules.MAX);
        }));
    }
}
