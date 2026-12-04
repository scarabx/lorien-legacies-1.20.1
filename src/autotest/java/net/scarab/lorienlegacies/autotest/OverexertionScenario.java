package net.scarab.lorienlegacies.autotest;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.scarab.lorienlegacies.ability.FireballCast;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;
import net.scarab.lorienlegacies.stamina.StaminaRules;
import net.scarab.lorienlegacies.stamina.StaminaSettings;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static net.scarab.lorienlegacies.autotest.LorienAutotest.*;

/**
 * Piece 8 (the user, 4 Dec 2026): the stamina settings and overexertion. The settings file is written with
 * its defaults when missing, read back with a pack maker's values, and a value it cannot read falls back to
 * its default. The use setting halves a fireball's cost, the loss setting doubles Novis's drain, the return
 * settings change how soon and how fast the bar comes back. Past an empty bar a fireball is paid in health
 * (1 heart per 10 stamina), and so is its growth; at the floor (3 hearts) the payment stops there and you
 * are exhausted; under the floor you are exhausted at once; Regeneras never pays in health; with
 * overexertion off an empty bar exhausts you as before. Screenshot: overexertion_hearts.
 */
final class OverexertionScenario {
    private static final String T0 = "overexertion t0";
    private static final String S0 = "overexertion s0";

    private OverexertionScenario() {
    }

    private static FireballCast clientCast(Minecraft mc) {
        return Legacies.data(mc.player).fireball;
    }

    private static FireballCast serverCast(ServerPlayer player) {
        return Legacies.data(player).fireball;
    }

    private static void click(String name) {
        step(name + ": press", 0, mc -> mc.options.keyAttack.setDown(true));
        step(name + ": release", 1, mc -> mc.options.keyAttack.setDown(false));
    }

    private static StaminaSettings settings(float loss, float use, float returnPerSecond, float returnDelay, boolean overexertion) {
        return new StaminaSettings(loss, use, returnPerSecond, returnDelay, overexertion, 10.0F, 3.0F);
    }

    /** Puts out the ball on the hand, then sets the player up as given, Fireball on again. */
    private static void reset(String name, float stamina, float health) {
        step("overexertion: " + name + ": put the ball out", 0, mc -> server(mc, (level, player) ->
                Legacies.data(player).setOn(Ability.LUMEN_FIREBALL, false)));
        step("overexertion: " + name + ": set up", 3, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            data.setOn(Ability.LUMEN_FIREBALL, true);
            data.setExhausted(false);
            data.setStamina(stamina);
            data.lastDrainTick = player.tickCount; // no stamina coming back before the click
            player.setHealth(health);
        }));
        waitUntil("overexertion: " + name + ": ready on the client", 60, mc -> Legacies.data(mc.player).isOn(Ability.LUMEN_FIREBALL)
                && !clientCast(mc).active() && !Legacies.data(mc.player).exhausted());
    }

    private static String read(Path file) {
        try {
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }

    static void build() {
        // --- the settings file
        step("overexertion: the settings file", 0, mc -> {
            Path dir = FabricLoader.getInstance().getGameDir().resolve("autotest-settings");
            Path file = dir.resolve(StaminaSettings.FILE_NAME);
            try {
                Files.createDirectories(dir);
                Files.deleteIfExists(file);
                StaminaSettings fresh = StaminaSettings.load(file);
                check("a missing file gives the defaults (" + fresh + ")", fresh.equals(StaminaSettings.DEFAULTS));
                String written = read(file);
                check("and is written with every setting", written.contains("stamina.loss_multiplier = 1.0")
                        && written.contains("stamina.use_multiplier = 1.0") && written.contains("stamina.return_per_second = 5.0")
                        && written.contains("stamina.return_delay_seconds = 1.5") && written.contains("overexertion.enabled = true")
                        && written.contains("overexertion.stamina_per_heart = 10.0") && written.contains("overexertion.floor_hearts = 3.0"));
                check("the defaults are the mod's own numbers (return " + fresh.returnPerTick() + " a tick after "
                                + fresh.returnDelayTicks() + " ticks)",
                        fresh.returnPerTick() == StaminaRules.REGEN_PER_TICK && fresh.returnDelayTicks() == StaminaRules.REGEN_DELAY_TICKS);
                Files.writeString(file, """
                        # a pack maker's values
                        stamina.loss_multiplier = 0.75
                        stamina.use_multiplier=0.5
                        stamina.return_per_second = 7.5
                        stamina.return_delay_seconds = 2
                        overexertion.enabled = false
                        overexertion.stamina_per_heart = 12
                        overexertion.floor_hearts = banana
                        """, StandardCharsets.UTF_8);
                StaminaSettings tuned = StaminaSettings.load(file);
                check("a pack maker's values are read (" + tuned + ")", tuned.lossMultiplier() == 0.75F && tuned.useMultiplier() == 0.5F
                        && tuned.returnPerSecond() == 7.5F && tuned.returnDelaySeconds() == 2.0F && !tuned.overexertion()
                        && tuned.staminaPerHeart() == 12.0F);
                check("a value it cannot read falls back to its default (floor " + tuned.floorHearts() + ")", tuned.floorHearts() == 3.0F);
                Files.writeString(file, "stamina.use_multiplier = -1\noverexertion.floor_hearts = 0\n", StandardCharsets.UTF_8);
                StaminaSettings bad = StaminaSettings.load(file);
                check("so does one out of range (use " + bad.useMultiplier() + ", floor " + bad.floorHearts() + ")",
                        bad.useMultiplier() == 1.0F && bad.floorHearts() == 3.0F);
            } catch (IOException e) {
                check("the test's settings file could be written (" + e + ")", false);
            }
            Path game = FabricLoader.getInstance().getConfigDir().resolve(StaminaSettings.FILE_NAME);
            check("the game wrote its own file (" + game + ")", Files.exists(game));
        });

        step("overexertion: set up", 5, mc -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui = false;
            server(mc, (level, player) -> {
                buildRange(level, player, 24);
                level.getGameRules().getRule(GameRules.RULE_NATURAL_REGENERATION).set(false, level.getServer());
                LegacyData data = Legacies.data(player);
                data.add(Legacy.LUMEN);
                data.add(Legacy.NOVIS);
                data.add(Legacy.REGENERAS);
                data.setOn(Ability.LUMEN_FIREBALL, true);
                data.setOn(Ability.NOVIS_INVISIBILITY, false);
                data.setOn(Ability.REGENERAS_HEALING, false);
                data.setStamina(StaminaRules.MAX);
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, 0.0F);
            });
        });
        waitUntil("overexertion: Fireball chosen on the client", 200, mc -> Legacies.data(mc.player).isOn(Ability.LUMEN_FIREBALL));

        // --- stamina use: half
        step("overexertion: use at half", 0, mc -> StaminaSettings.set(settings(1.0F, 0.5F, 5.0F, 1.5F, true)));
        click("overexertion: conjure at half");
        waitUntil("overexertion: conjuring at half", 20, mc -> clientCast(mc).phase() == FireballCast.Phase.CONJURE);
        step("overexertion: the conjure cost half", 0, mc -> server(mc, (level, player) -> {
            float stamina = Legacies.data(player).stamina();
            check("at use 0.5 a fireball costs 6 (" + fmt(stamina) + " left)", Math.abs(StaminaRules.MAX - 6.0F - stamina) < 0.01F);
        }));

        // --- stamina loss: double (Novis standing still)
        reset("loss", StaminaRules.MAX, 20.0F);
        step("overexertion: loss at double", 0, mc -> server(mc, (level, player) -> {
            StaminaSettings.set(settings(2.0F, 1.0F, 5.0F, 1.5F, true));
            Legacies.data(player).setOn(Ability.NOVIS_INVISIBILITY, true);
            NUM.put(T0, (double) player.tickCount);
            NUM.put(S0, (double) Legacies.data(player).stamina());
        }));
        step("overexertion: Novis drained double", 40, mc -> server(mc, (level, player) -> {
            int ticks = player.tickCount - NUM.get(T0).intValue();
            float used = NUM.get(S0).floatValue() - Legacies.data(player).stamina();
            float expected = ticks * StaminaRules.NOVIS_STILL_PER_TICK * 2.0F;
            check("at loss 2, Novis standing still drains twice its " + StaminaRules.NOVIS_STILL_PER_TICK + " a tick ("
                    + fmt(used) + " in " + ticks + " ticks, " + fmt(expected) + " expected)", Math.abs(used - expected) < 0.02F);
            Legacies.data(player).setOn(Ability.NOVIS_INVISIBILITY, false);
        }));

        // --- stamina return: 10 a second, after 2 seconds
        step("overexertion: return", 2, mc -> server(mc, (level, player) -> {
            StaminaSettings.set(settings(1.0F, 1.0F, 10.0F, 2.0F, true));
            LegacyData data = Legacies.data(player);
            data.setStamina(50.0F);
            data.lastDrainTick = player.tickCount;
            NUM.put(T0, (double) player.tickCount);
        }));
        step("overexertion: still resting", 20, mc -> server(mc, (level, player) ->
                check("a second later it has not started coming back (" + fmt(Legacies.data(player).stamina()) + ")",
                        Legacies.data(player).stamina() == 50.0F)));
        step("overexertion: coming back", 40, mc -> server(mc, (level, player) -> {
            int ticks = player.tickCount - NUM.get(T0).intValue();
            float back = Legacies.data(player).stamina() - 50.0F;
            float expected = (ticks - 40) * 0.5F;
            check("after the 2 seconds it comes back at 10 a second (" + fmt(back) + " in " + (ticks - 40)
                    + " ticks, " + fmt(expected) + " expected)", Math.abs(back - expected) <= 0.75F);
            StaminaSettings.set(StaminaSettings.DEFAULTS);
        }));

        // --- overexertion: past an empty bar a fireball is paid in health, its growth too
        reset("past empty", 0.0F, 20.0F);
        click("overexertion: conjure at an empty bar");
        waitUntil("overexertion: conjuring at an empty bar", 20, mc -> clientCast(mc).phase() == FireballCast.Phase.CONJURE);
        step("overexertion: paid in health", 0, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            check("at an empty bar the fireball is still conjured (" + serverCast(player).phase() + ")", serverCast(player).active());
            check("its 12 paid in health: 1.2 hearts (" + fmt(player.getHealth()) + " health)", Math.abs(player.getHealth() - 17.6F) < 0.01F);
            check("not exhausted (" + fmt(data.stamina()) + " stamina)", !data.exhausted() && data.stamina() == 0.0F);
        }));
        waitUntil("overexertion: full grown", 140, mc -> {
            ServerPlayer player = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
            return serverCast(player).charge() >= FireballCast.GROW_TICKS;
        });
        step("overexertion: grown on health", 0, mc -> server(mc, (level, player) -> {
            check("it grew on, full grown (" + fmt(serverCast(player).size(0.0F)) + ")", Math.abs(serverCast(player).size(0.0F) - FireballCast.MAX_SIZE) < 0.01F);
            check("its growth paid in health too: 24 is 2.4 hearts (" + fmt(player.getHealth()) + " health)",
                    Math.abs(player.getHealth() - 12.8F) < 0.02F);
            check("still not exhausted", !Legacies.data(player).exhausted());
        }));
        step("overexertion: hearts shot", 2, mc -> screenshot(mc, "overexertion_hearts"));

        // --- the floor: the payment stops at 3 hearts, then you are exhausted
        reset("floor", 0.0F, 7.0F);
        click("overexertion: conjure near the floor");
        waitUntil("overexertion: conjuring near the floor", 20, mc -> clientCast(mc).phase() == FireballCast.Phase.CONJURE);
        step("overexertion: at the floor", 0, mc -> server(mc, (level, player) -> {
            check("3.5 hearts pay 0.5 and stop at the floor of 3 (" + fmt(player.getHealth()) + " health)", player.getHealth() == 6.0F);
            check("and you are exhausted", Legacies.data(player).exhausted());
            check("the conjure that reached the floor still went through", serverCast(player).active());
        }));
        step("overexertion: no further", 30, mc -> server(mc, (level, player) -> {
            check("a second and a half later, nothing more paid (" + fmt(player.getHealth()) + " health)", player.getHealth() == 6.0F);
            check("the ball stopped growing (" + fmt(serverCast(player).size(0.0F)) + ")", serverCast(player).stalled());
        }));

        // --- under the floor: exhausted at once, no health paid
        reset("under the floor", 0.0F, 4.0F);
        click("overexertion: conjure under the floor");
        step("overexertion: under the floor", 4, mc -> server(mc, (level, player) -> {
            check("under the floor nothing is paid in health (" + fmt(player.getHealth()) + ")", player.getHealth() == 4.0F);
            check("you are exhausted at once", Legacies.data(player).exhausted());
        }));

        // --- Regeneras never pays in health
        reset("regeneras", 0.0F, 12.0F);
        step("overexertion: Regeneras on", 0, mc -> server(mc, (level, player) -> {
            Legacies.data(player).setOn(Ability.LUMEN_FIREBALL, false);
            Legacies.data(player).setOn(Ability.REGENERAS_HEALING, true);
        }));
        step("overexertion: Regeneras at an empty bar", 15, mc -> server(mc, (level, player) -> {
            check("Regeneras at an empty bar exhausts you", Legacies.data(player).exhausted());
            check("having healed at most once, never paid in health (" + fmt(player.getHealth()) + ")",
                    player.getHealth() >= 12.0F && player.getHealth() <= 13.0F);
            Legacies.data(player).setOn(Ability.REGENERAS_HEALING, false);
        }));

        // --- overexertion off: an empty bar exhausts you, as before
        step("overexertion: off", 0, mc -> overexertion(false));
        reset("off", 0.0F, 20.0F);
        click("overexertion: conjure with overexertion off");
        step("overexertion: off checks", 4, mc -> server(mc, (level, player) -> {
            check("with overexertion off, an empty bar exhausts you", Legacies.data(player).exhausted());
            check("and nothing is paid in health (" + fmt(player.getHealth()) + ")", player.getHealth() == 20.0F);
        }));

        step("overexertion: done", 0, mc -> {
            StaminaSettings.load();
            server(mc, (level, player) -> {
                level.getGameRules().getRule(GameRules.RULE_NATURAL_REGENERATION).set(true, level.getServer());
                LegacyData data = Legacies.data(player);
                data.setOn(Ability.LUMEN_FIREBALL, false);
                data.setExhausted(false);
                data.setStamina(StaminaRules.MAX);
                player.setHealth(player.getMaxHealth());
            });
        });
    }
}
