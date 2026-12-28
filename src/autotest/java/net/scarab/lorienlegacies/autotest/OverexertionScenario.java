package net.scarab.lorienlegacies.autotest;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.AABB;
import net.scarab.lorienlegacies.ability.FireballCast;
import net.scarab.lorienlegacies.content.LumenFireball;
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
import java.util.UUID;

import static net.scarab.lorienlegacies.autotest.LorienAutotest.*;

/**
 * Piece 8 (the user, 4 Dec 2026): the stamina settings and overexertion. The settings file is written with
 * its defaults when missing, read back with a pack maker's values, and a value it cannot read falls back to
 * its default. The use setting halves a fireball's cost, the loss setting doubles Novis's drain, the return
 * settings change how soon and how fast the bar comes back. Past an empty bar a fireball is paid in health
 * (1 heart per 10 stamina), and so is its growth; at the floor (3 hearts) the payment stops there and you
 * are exhausted; under the floor you are exhausted at once; Regeneras never pays in health and, with
 * overexertion on, never exhausts you; with overexertion off an empty bar exhausts you as before.
 * Also (the user, 5 Dec 2026: "you test the list of 20"): a changed file is read when the world is reopened;
 * the user's pack values (a fireball 6, full grown 18; Avex a quarter slower; back after 1.5 s, empty to
 * full at 7.5 a second); overexertion is a cost, not a hit; at the floor the ball is still thrown and you
 * stay exhausted until 20; and a GVCR3 squad against Impenetrable Skin at the pack's values (how long the
 * bar and overexertion last). Screenshot: overexertion_hearts.
 */
final class OverexertionScenario {
    /** The most hurt shake the client showed (0: none). */
    private static final int[] SHAKE = new int[1];
    /** The client's hurt shake, tick by tick, while overexertion paid health. */
    private static final java.util.List<Integer> SHAKES = new java.util.ArrayList<>();
    private static final String T0 = "overexertion t0";
    private static final String S0 = "overexertion s0";
    /** The user's GVCR3 pack (piece 8): loss 0.75, use 0.5, return 7.5 a second after 1.5 s. */
    private static final StaminaSettings PACK = new StaminaSettings(0.75F, 0.5F, 7.5F, 1.5F, true, 10.0F, 3.0F);
    /** The game's settings file as it was before the reopening test changed it. */
    private static volatile String original = "";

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
                Legacies.data(player).setOn(Ability.LUMEN_PYROKINESIS, false)));
        step("overexertion: " + name + ": set up", 3, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            data.setOn(Ability.LUMEN_PYROKINESIS, true);
            data.setExhausted(false);
            data.setStamina(stamina);
            data.lastDrainTick = player.tickCount; // no stamina coming back before the click
            player.setHealth(health);
        }));
        waitUntil("overexertion: " + name + ": ready on the client", 60, mc -> Legacies.data(mc.player).isOn(Ability.LUMEN_PYROKINESIS)
                && !clientCast(mc).active() && !Legacies.data(mc.player).exhausted());
    }

    /** The test sets the health lower itself: quiet, so only overexertion's own shakes are counted. */
    private static void quiet(ServerPlayer player) {
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(player, new net.scarab.lorienlegacies.network.Packets.Overexerted());
    }

    /** The server's player, read from the client thread (for a waitUntil). */
    private static ServerPlayer serverPlayer(Minecraft mc) {
        return mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
    }

    private static Path gameFile() {
        return FabricLoader.getInstance().getConfigDir().resolve(StaminaSettings.FILE_NAME);
    }

    /** Puts the game's settings file back as it was, and reads it. */
    private static void restoreGameFile() {
        if (!original.isEmpty()) {
            try {
                Files.writeString(gameFile(), original, StandardCharsets.UTF_8);
            } catch (IOException e) {
                check("the game's settings file could be put back (" + e + ")", false);
            }
        }
        StaminaSettings.load();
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

        // --- a changed value is read when the world is opened again
        step("overexertion: change the game's file", 0, mc -> {
            original = read(gameFile());
            check("the game's file has the use setting (" + original.length() + " characters)", original.contains("stamina.use_multiplier"));
            try {
                Files.writeString(gameFile(), original + "\n# the reopening test\nstamina.use_multiplier = 0.25\n", StandardCharsets.UTF_8);
            } catch (IOException e) {
                check("the game's file could be changed (" + e + ")", false);
            }
            check("before reopening, the use in force is still the old one (" + StaminaSettings.get().useMultiplier() + ")",
                    StaminaSettings.get().useMultiplier() != 0.25F);
        });
        saveAndReload("overexertion: reopen the world");
        step("overexertion: reopened", 10, mc -> {
            check("reopening the world read the changed value (use " + StaminaSettings.get().useMultiplier() + ")",
                    StaminaSettings.get().useMultiplier() == 0.25F);
            restoreGameFile();
            check("the file put back (use " + StaminaSettings.get().useMultiplier() + ")", StaminaSettings.get().useMultiplier() != 0.25F
                    && read(gameFile()).equals(original));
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
                data.setOn(Ability.LUMEN_PYROKINESIS, true);
                data.setOn(Ability.NOVIS_INVISIBILITY, false);
                data.setOn(Ability.REGENERAS_HEALING, false);
                data.setStamina(StaminaRules.MAX);
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, 0.0F);
            });
        });
        waitUntil("overexertion: Pyrokinesis chosen on the client", 200, mc -> Legacies.data(mc.player).isOn(Ability.LUMEN_PYROKINESIS));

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

        // --- the user's pack: a fireball costs 6, full grown 18 in all, nothing more held on
        reset("pack", StaminaRules.MAX, 20.0F);
        step("overexertion: the pack's values", 0, mc -> StaminaSettings.set(PACK));
        click("overexertion: conjure at the pack's values");
        waitUntil("overexertion: conjuring at the pack's values", 20, mc -> clientCast(mc).phase() == FireballCast.Phase.CONJURE);
        step("overexertion: the pack's conjure", 0, mc -> server(mc, (level, player) -> {
            float used = StaminaRules.MAX - Legacies.data(player).stamina();
            check("at the pack's use 0.5 a fireball costs 6 (" + fmt(used) + ")", Math.abs(used - 6.0F) < 0.01F);
        }));
        waitUntil("overexertion: full grown at the pack's values", 140, mc -> serverCast(serverPlayer(mc)).charge() >= FireballCast.GROW_TICKS);
        step("overexertion: the pack's full-grown ball", 0, mc -> server(mc, (level, player) -> {
            float used = StaminaRules.MAX - Legacies.data(player).stamina();
            check("full grown it cost 18 in all (" + fmt(used) + ")", Math.abs(used - 18.0F) < 0.05F);
            NUM.put(S0, (double) Legacies.data(player).stamina());
        }));
        step("overexertion: held on full grown", 25, mc -> server(mc, (level, player) -> {
            float stamina = Legacies.data(player).stamina();
            check("held on full grown, it costs nothing more (" + fmt(stamina) + ", was " + fmt(NUM.get(S0)) + ")",
                    Math.abs(stamina - NUM.get(S0).floatValue()) < 0.001F);
        }));

        // --- the pack: Avex hovering drains a quarter less
        step("overexertion: Avex at the pack's loss", 0, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            data.setOn(Ability.LUMEN_PYROKINESIS, false);
            data.add(Legacy.AVEX);
            data.setOn(Ability.AVEX_FLIGHT, true);
        }));
        waitUntil("overexertion: Avex on the client", 60, mc -> Legacies.active(mc.player, Ability.AVEX_FLIGHT) && !clientCast(mc).active());
        step("overexertion: up and flying", 0, mc -> server(mc, (level, player) -> {
            player.connection.teleport(origin.getX() + 0.5, origin.getY() + 4.0, origin.getZ() + 0.5, 0.0F, 0.0F);
            player.getAbilities().mayfly = true;
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
        }));
        step("overexertion: hovering", 20, mc -> server(mc, (level, player) -> {
            check("Avex: flying on the server", player.getAbilities().flying);
            LegacyData data = Legacies.data(player);
            data.setStamina(StaminaRules.MAX);
            NUM.put(T0, (double) player.tickCount);
            NUM.put(S0, (double) data.stamina());
        }));
        step("overexertion: Avex drained", 40, mc -> server(mc, (level, player) -> {
            int ticks = player.tickCount - NUM.get(T0).intValue();
            float used = NUM.get(S0).floatValue() - Legacies.data(player).stamina();
            float full = ticks * StaminaRules.AVEX_BASE_PER_TICK;
            check("still flying (" + fmt(player.getY() - origin.getY()) + " up)", player.getAbilities().flying);
            check("at the pack's loss 0.75, hovering drains a quarter less: " + fmt(used) + " in " + ticks + " ticks, "
                    + fmt(full * 0.75F) + " expected, " + fmt(full) + " as made", Math.abs(used - full * 0.75F) < 0.05F);
        }));
        // --- flying on an empty bar pays health every tick: no hurt shake, no blinking hearts (the user, 28 Dec 2026:
        // "You jitter and shake and get like stuck in it")
        // the normal damage shake while overexertion takes health, as from burning: once every half second, each one
        // played out (the user, 28 Dec 2026), never restarted every tick ("You jitter and shake and get like stuck in it")
        step("overexertion: flying on health", 0, mc -> server(mc, (level, player) -> {
            quiet(player);                                   // the test's own drop: no shake
            Legacies.data(player).setStamina(0.0F);
            player.setHealth(19.5F);
            SHAKES.clear();
        }));
        for (int i = 0; i < 40; i++) {
            step("overexertion: flying on health " + i, 1, mc -> SHAKES.add(mc.player.hurtTime));
        }
        step("overexertion: flown on health", 0, mc -> server(mc, (level, player) -> {
            int starts = 0;
            int highest = 0;
            boolean playedOut = true;
            for (int k = 0; k < SHAKES.size(); k++) {
                int now = SHAKES.get(k);
                if (now > highest) {
                    highest = now;
                }
                if (k > 0 && now > SHAKES.get(k - 1)) {
                    starts++;
                    playedOut &= SHAKES.get(k - 1) == 0;     // the one before had ended: never restarted mid-shake
                }
            }
            check("four seconds of flight on an empty bar paid in health (" + fmt(player.getHealth()) + ")", player.getHealth() < 19.5F);
            check("the normal damage shake while it takes health (" + highest + ")", highest > 0);
            // a sample every other tick (each step skips one): 40 samples are 4 seconds
            check("once each half second, each played out, not every tick: " + starts + " shakes in 4 seconds " + SHAKES,
                    starts >= 6 && starts <= 9 && playedOut);
        }));
        // a real hit still shakes the screen as always (the user, 28 Dec 2026: "keep normal damage shake")
        step("overexertion: a real hit", 0, mc -> server(mc, (level, player) -> {
            Legacies.data(player).setStamina(StaminaRules.MAX);
            player.invulnerableTime = 0;
            player.hurt(level.damageSources().generic(), 1.0F);
            SHAKE[0] = 0;
        }));
        for (int i = 0; i < 6; i++) {
            step("overexertion: a real hit " + i, 1, mc -> SHAKE[0] = Math.max(SHAKE[0], mc.player.hurtTime));
        }
        step("overexertion: the hit shook", 0, mc -> check("a real hit still shakes the screen (most hurt time " + SHAKE[0] + ")", SHAKE[0] > 0));
        step("overexertion: Avex down", 0, mc -> server(mc, (level, player) -> {
            player.getAbilities().flying = false;
            player.onUpdateAbilities();
            player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, 0.0F);
            Legacies.data(player).remove(Legacy.AVEX);
        }));

        // --- the pack: back after 1.5 s, empty to full at 7.5 a second
        step("overexertion: empty at the pack's values", 10, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            check("Avex gone (" + player.getAbilities().flying + ")", !player.getAbilities().flying && !Legacies.has(player, Legacy.AVEX));
            player.setHealth(20.0F);
            player.getFoodData().setFoodLevel(20);
            data.setExhausted(false);
            data.setStamina(0.0F);
            data.lastDrainTick = player.tickCount;
            NUM.put(T0, (double) player.tickCount);
        }));
        step("overexertion: resting at the pack's values", 26, mc -> server(mc, (level, player) ->
                check("1.3 s later nothing has come back (" + fmt(Legacies.data(player).stamina()) + " after "
                        + (player.tickCount - NUM.get(T0).intValue()) + " ticks)", Legacies.data(player).stamina() == 0.0F)));
        waitUntil("overexertion: full again at the pack's values", 400, mc -> Legacies.data(serverPlayer(mc)).stamina() >= StaminaRules.MAX);
        step("overexertion: the pack's return", 0, mc -> server(mc, (level, player) -> {
            int ticks = player.tickCount - NUM.get(T0).intValue();
            check("empty to full in " + fmt(ticks / 20.0) + " s: 1.5 s before it starts, then 13.3 s at 7.5 a second ("
                    + ticks + " ticks, 297 expected)", ticks >= 293 && ticks <= 302);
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
            check("a cost, not a hit: no hurt time, no invulnerability, no knockback (" + player.hurtTime + ", "
                    + player.invulnerableTime + ", " + fmt(player.getDeltaMovement().horizontalDistance()) + ")",
                    player.hurtTime == 0 && player.invulnerableTime == 0 && player.getDeltaMovement().horizontalDistance() < 0.01);
            check("no damage taken (" + player.getLastDamageSource() + ")", player.getLastDamageSource() == null);
        }));
        step("overexertion: no red flash", 2, mc -> check("no red flash on the client (hurt time " + mc.player.hurtTime + ")",
                mc.player.hurtTime == 0));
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
        click("overexertion: throw at the floor");
        waitUntil("overexertion: the throw at the floor done", 30, mc -> !serverCast(serverPlayer(mc)).active());
        step("overexertion: thrown at the floor", 0, mc -> server(mc, (level, player) -> {
            check("exhausted at the floor, the ball on the hand is still thrown (" + serverCast(player).phase() + ")",
                    !level.getEntitiesOfClass(LumenFireball.class, player.getBoundingBox().inflate(40.0)).isEmpty());
            check("still exhausted, still 3 hearts (" + fmt(player.getHealth()) + ")", Legacies.data(player).exhausted() && player.getHealth() == 6.0F);
        }));
        waitUntil("overexertion: back to 99", 1200, mc -> Legacies.data(serverPlayer(mc)).stamina() >= 99.0F);
        step("overexertion: at 99", 0, mc -> server(mc, (level, player) ->
                check("exhausted until the bar is full again (" + fmt(Legacies.data(player).stamina()) + ")",
                        Legacies.data(player).exhausted() && Legacies.data(player).stamina() < StaminaRules.MAX)));
        waitUntil("overexertion: recovered", 60, mc -> !Legacies.data(serverPlayer(mc)).exhausted());
        step("overexertion: recovered when full", 0, mc -> server(mc, (level, player) ->
                check("legacies back when the bar is full (" + fmt(Legacies.data(player).stamina()) + ")",
                        Legacies.data(player).stamina() >= StaminaRules.MAX && !Legacies.data(player).exhausted())));

        // --- under the floor: exhausted at once, no health paid
        reset("under the floor", 0.0F, 4.0F);
        click("overexertion: conjure under the floor");
        step("overexertion: under the floor", 4, mc -> server(mc, (level, player) -> {
            check("under the floor nothing is paid in health (" + fmt(player.getHealth()) + ")", player.getHealth() == 4.0F);
            check("you are exhausted at once", Legacies.data(player).exhausted());
        }));

        // --- Regeneras at an empty bar just stops: never paid in health, and with overexertion on it never
        // exhausts you (it did, which ended overexertion the moment it took health: the user's playtest, 5 Dec 2026)
        reset("regeneras", 0.0F, 12.0F);
        step("overexertion: Regeneras on", 0, mc -> server(mc, (level, player) -> {
            Legacies.data(player).setOn(Ability.LUMEN_PYROKINESIS, false);
            Legacies.data(player).setOn(Ability.REGENERAS_HEALING, true);
        }));
        step("overexertion: Regeneras at an empty bar", 15, mc -> server(mc, (level, player) -> {
            check("Regeneras at an empty bar does not exhaust you", !Legacies.data(player).exhausted());
            check("it neither heals nor is paid in health (" + fmt(player.getHealth()) + ")", player.getHealth() == 12.0F);
        }));
        reset("regeneras overexerting", 0.0F, 12.0F);
        step("overexertion: Regeneras on while overexerting", 0, mc -> server(mc, (level, player) ->
                Legacies.data(player).setOn(Ability.REGENERAS_HEALING, true)));
        click("overexertion: conjure with Regeneras on");
        waitUntil("overexertion: conjuring with Regeneras on", 20, mc -> clientCast(mc).phase() == FireballCast.Phase.CONJURE);
        step("overexertion: overexerting with Regeneras on", 0, mc -> server(mc, (level, player) -> {
            check("with Regeneras on, the fireball is paid in health (" + fmt(player.getHealth()) + ", 9.6 expected)",
                    Math.abs(player.getHealth() - 9.6F) < 0.01F);
            check("and you are not exhausted", !Legacies.data(player).exhausted());
        }));
        step("overexertion: growing with Regeneras on", 40, mc -> server(mc, (level, player) -> {
            check("its growth is paid in health too, Regeneras healing none of it back (" + fmt(player.getHealth()) + ")",
                    player.getHealth() < 9.5F && player.getHealth() > 6.0F);
            check("still not exhausted, the ball still growing", !Legacies.data(player).exhausted() && !serverCast(player).stalled());
            Legacies.data(player).setOn(Ability.REGENERAS_HEALING, false);
        }));

        // --- a GVCR3 squad against Impenetrable Skin at the pack's values: AK bullets of 6, one every 6 ticks
        // (three guerrillas' bursts), Skin paying its share of each; then overexertion, then exhausted
        step("overexertion: squad set up", 0, mc -> server(mc, (level, player) -> {
            StaminaSettings.set(PACK);
            LegacyData data = Legacies.data(player);
            data.setOn(Ability.LUMEN_PYROKINESIS, false);
            data.add(Legacy.PONDUS);
            data.setOn(Ability.PONDUS_SKIN, true);
            data.setOn(Ability.PONDUS_INTANGIBILITY, false);
            data.setExhausted(false);
            data.setStamina(StaminaRules.MAX);
            player.setHealth(20.0F);
            player.getFoodData().setFoodLevel(20);
            UUID id = player.getUUID();
            NUM.put("squad t0", (double) player.tickCount);
            NUM.put("squad hits", 0.0);
            NUM.put("squad landed", 0.0);
            NUM.remove("squad empty");
            NUM.remove("squad exhausted");
            serverTick = server -> {
                ServerPlayer p = server.getPlayerList().getPlayer(id);
                if (p == null || NUM.containsKey("squad exhausted")) {
                    return;
                }
                LegacyData d = Legacies.data(p);
                int t = p.tickCount - NUM.get("squad t0").intValue();
                if (t > 0 && t % 6 == 0) {
                    NUM.merge("squad hits", 1.0, Double::sum);
                    if (p.hurt(p.level().damageSources().thrown(null, null), 6.0F)) {
                        NUM.merge("squad landed", 1.0, Double::sum);
                    }
                }
                if (!NUM.containsKey("squad empty") && d.stamina() <= 0.0F) {
                    NUM.put("squad empty", (double) t);
                }
                if (d.exhausted()) {
                    NUM.put("squad health", (double) p.getHealth());
                    NUM.put("squad exhausted", (double) t);
                }
            };
        }));
        waitUntil("overexertion: the squad fight", 900, mc -> NUM.containsKey("squad exhausted"));
        step("overexertion: the squad fight's numbers", 0, mc -> {
            serverTick = null;
            int empty = NUM.getOrDefault("squad empty", -1.0).intValue();
            int exhausted = NUM.get("squad exhausted").intValue();
            int hits = NUM.get("squad hits").intValue();
            NUM.put("squad bar seconds", empty / 20.0);
            NUM.put("squad overexertion seconds", (exhausted - empty) / 20.0);
            check("against the squad the bar lasted " + fmt(empty / 20.0) + " s (" + empty + " ticks, 357 expected)", empty >= 345 && empty <= 370);
            check("overexertion then lasted " + fmt((exhausted - empty) / 20.0) + " s more (" + (exhausted - empty) + " ticks, 250 expected; "
                    + hits + " bullets in all)", exhausted - empty >= 240 && exhausted - empty <= 262);
            check("Skin stopped every bullet until then (" + NUM.get("squad landed").intValue() + " landed)", NUM.get("squad landed") == 0.0);
            check("exhausted at the floor of 3 hearts (" + fmt(NUM.get("squad health")) + ")", NUM.get("squad health") == 6.0);
            server(mc, (level, player) -> {
                check("exhausted, Skin is off", !Legacies.active(player, Ability.PONDUS_SKIN));
                boolean landed = player.hurt(level.damageSources().thrown(null, null), 1.0F);
                check("so the next bullet lands (" + fmt(player.getHealth()) + ")", landed && player.getHealth() == 5.0F);
                LegacyData data = Legacies.data(player);
                data.setOn(Ability.PONDUS_SKIN, false);
                data.remove(Legacy.PONDUS);
                player.setHealth(20.0F);
                StaminaSettings.set(StaminaSettings.DEFAULTS);
            });
        });

        // --- overexertion off: an empty bar exhausts you, as before
        step("overexertion: off", 0, mc -> overexertion(false));
        reset("off", 0.0F, 20.0F);
        click("overexertion: conjure with overexertion off");
        step("overexertion: off checks", 4, mc -> server(mc, (level, player) -> {
            check("with overexertion off, an empty bar exhausts you", Legacies.data(player).exhausted());
            check("and nothing is paid in health (" + fmt(player.getHealth()) + ")", player.getHealth() == 20.0F);
        }));

        step("overexertion: done", 0, mc -> {
            serverTick = null;
            restoreGameFile();
            server(mc, (level, player) -> {
                level.getGameRules().getRule(GameRules.RULE_NATURAL_REGENERATION).set(true, level.getServer());
                LegacyData data = Legacies.data(player);
                data.setOn(Ability.LUMEN_PYROKINESIS, false);
                data.setExhausted(false);
                data.setStamina(StaminaRules.MAX);
                player.setHealth(player.getMaxHealth());
            });
        });
    }
}
