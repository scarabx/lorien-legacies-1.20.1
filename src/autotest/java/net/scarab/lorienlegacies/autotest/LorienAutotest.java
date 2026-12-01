package net.scarab.lorienlegacies.autotest;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.scarab.lorienlegacies.effect.ModEffects;
import net.scarab.lorienlegacies.flight.LegacyFlight;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * Scripted in-game test run with real key presses. Only active with -Dlorienlegacies.autotest=true
 * (./gradlew runAutotest -PautotestOnly=&lt;scenario&gt;). Each scenario builds its own test range and
 * runs on its own; nothing runs unless a scenario is named, so the whole suite never runs by accident.
 * Prints "[autotest] DONE failures=N" and quits.
 */
public class LorienAutotest implements ClientModInitializer {
    private static final String WORLD = "lorien_autotest";
    private static final Set<String> SCENARIOS = Set.of("flight");

    private static final List<Step> STEPS = new ArrayList<>();
    private static final List<String> FAILURES = Collections.synchronizedList(new ArrayList<>());
    /** Numbers shared between steps and the server thread. */
    private static final Map<String, Double> NUM = new ConcurrentHashMap<>();
    private static int index;
    private static int wait;
    private static boolean loading;
    private static boolean optionsSet;
    private static BlockPos origin;

    private record Step(String name, int delay, Consumer<MinecraftClient> action, Predicate<MinecraftClient> until, int timeout) {
    }

    private static int untilTicks;

    private interface ServerAction {
        void run(ServerWorld world, ServerPlayerEntity player);
    }

    @Override
    public void onInitializeClient() {
        if (!Boolean.getBoolean("lorienlegacies.autotest")) {
            return;
        }
        String only = System.getProperty("lorienlegacies.autotest.only", "").trim();
        List<String> chosen = only.isEmpty() ? List.of() : List.of(only.split(","));
        if (chosen.isEmpty()) {
            step("no scenario", 0, mc -> fail("no scenario chosen: ./gradlew runAutotest -PautotestOnly=" + String.join(",", SCENARIOS)));
        }
        for (String name : chosen) {
            if (!SCENARIOS.contains(name.trim())) {
                step("unknown scenario", 0, mc -> fail("unknown scenario " + name + ", known: " + SCENARIOS));
            }
        }
        step("settle", 60, mc -> {
        });
        if (chosen.contains("flight")) {
            flightScenario();
        }
        finish();
        wait = STEPS.get(0).delay;
        ClientTickEvents.END_CLIENT_TICK.register(LorienAutotest::tick);
    }

    private static void tick(MinecraftClient mc) {
        if (!optionsSet) {
            optionsSet = true;
            mc.options.getSoundVolumeOption(SoundCategory.MASTER).setValue(0.0); // test games are muted
            mc.options.pauseOnLostFocus = false;
            mc.options.write();
        }
        if (mc.world == null || mc.player == null) {
            if (!loading && mc.currentScreen instanceof TitleScreen) {
                loading = true;
                mc.getWindow().setWindowedSize(1280, 720);
                prepareWorld(mc);
                mc.createIntegratedServerLoader().start(mc.currentScreen, WORLD);
            }
            return;
        }
        if (index >= STEPS.size()) {
            return;
        }
        if (wait > 0) {
            wait--;
            return;
        }
        Step step = STEPS.get(index);
        if (step.until != null) {
            boolean met;
            try {
                met = step.until.test(mc);
            } catch (Throwable t) {
                met = false;
            }
            if (!met && ++untilTicks < step.timeout) {
                return; // try again next tick
            }
            System.out.println("[autotest] step " + (index + 1) + "/" + STEPS.size() + ": " + step.name + " (" + untilTicks + " ticks)");
            if (!met) {
                fail(step.name + ": timed out");
            }
            untilTicks = 0;
            index++;
            if (index < STEPS.size()) {
                wait = STEPS.get(index).delay;
            }
            return;
        }
        index++;
        System.out.println("[autotest] step " + index + "/" + STEPS.size() + ": " + step.name);
        try {
            step.action.accept(mc);
        } catch (Throwable t) {
            fail(step.name + ": " + t);
            t.printStackTrace(System.out);
        }
        if (index < STEPS.size()) {
            wait = STEPS.get(index).delay;
        }
    }

    /** A fresh copy of the dev world each run, so tests never touch the real save. */
    private static void prepareWorld(MinecraftClient mc) {
        Path saves = mc.runDirectory.toPath().resolve("saves");
        Path target = saves.resolve(WORLD);
        Path source = mc.runDirectory.toPath().getParent().resolve("run/saves/New World");
        try {
            if (Files.exists(target)) {
                try (Stream<Path> s = Files.walk(target)) {
                    s.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
                }
            }
            Files.createDirectories(saves);
            try (Stream<Path> s = Files.walk(source)) {
                for (Path p : (Iterable<Path>) s::iterator) {
                    Path dst = target.resolve(source.relativize(p).toString());
                    if (Files.isDirectory(p)) {
                        Files.createDirectories(dst);
                    } else if (!p.getFileName().toString().equals("session.lock")) {
                        Files.copy(p, dst);
                    }
                }
            }
        } catch (IOException e) {
            throw new RuntimeException("cannot prepare test world", e);
        }
    }

    // ================================================================== flight: Avex and Intangibility

    /** The 10-block-thick stone wall starts this far down the range (+Z). */
    private static final int WALL_Z = 40;
    private static final int WALL_DEPTH = 10;

    private static void flightScenario() {
        step("flight: build the range", 5, mc -> server(mc, (world, player) -> {
            player.changeGameMode(GameMode.SURVIVAL);
            world.setTimeOfDay(6000);
            world.setWeather(12000, 0, false, false);
            world.getGameRules().get(GameRules.DO_DAYLIGHT_CYCLE).set(false, world.getServer());
            world.getGameRules().get(GameRules.DO_MOB_SPAWNING).set(false, world.getServer());
            BlockPos o = BlockPos.ofFloored(player.getX(), 200, player.getZ());
            origin = o;
            for (int dx = -6; dx <= 6; dx++) {
                for (int dz = -8; dz <= 95; dz++) {
                    for (int dy = -1; dy <= 14; dy++) {
                        world.setBlockState(o.add(dx, dy, dz), Blocks.AIR.getDefaultState(), 2);
                    }
                }
            }
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    world.setBlockState(o.add(dx, -1, dz), Blocks.STONE.getDefaultState(), 2);
                }
            }
            for (int dx = -6; dx <= 6; dx++) {
                for (int dy = -1; dy <= 14; dy++) {
                    for (int dz = WALL_Z; dz < WALL_Z + WALL_DEPTH; dz++) {
                        world.setBlockState(o.add(dx, dy, dz), Blocks.STONE.getDefaultState(), 2);
                    }
                }
            }
            world.getEntitiesByClass(HostileEntity.class, new Box(o).expand(64), e -> true).forEach(Entity::discard);
            player.clearStatusEffects();
            player.setHealth(player.getMaxHealth());
            player.getHungerManager().setFoodLevel(20);
            give(player, ModEffects.AVEX);
            player.networkHandler.requestTeleport(o.getX() + 0.5, o.getY(), o.getZ() + 0.5, 0, 0);
            markServerTick(world, "built");
        }));
        waitUntil("flight: range built, server ticking, Avex on the client", 600,
                mc -> serverTicksSince(mc, "built", 20) && mc.player.hasStatusEffect(ModEffects.AVEX) && mc.player.isOnGround());

        // --- Avex gives flight: allowed, not flying yet
        step("flight: Avex allows flight", 0, mc -> {
            check("Avex: flight allowed on the client", mc.player.getAbilities().allowFlying);
            check("Avex: not flying before the double tap", !mc.player.getAbilities().flying);
            server(mc, (w, p) -> check("Avex: flight allowed on the server", p.getAbilities().allowFlying));
        });

        // --- double-tap jump takes off, creative style
        step("flight: tap jump", 2, mc -> mc.options.jumpKey.setPressed(true));
        step("flight: release jump", 2, mc -> mc.options.jumpKey.setPressed(false));
        step("flight: tap jump again", 2, mc -> mc.options.jumpKey.setPressed(true));
        step("flight: release jump again", 2, mc -> mc.options.jumpKey.setPressed(false));
        step("flight: double tap flies", 15, mc -> {
            check("double tap: flying on the client", mc.player.getAbilities().flying);
            check("double tap: creative style, not the superman pose", !mc.player.isFallFlying());
            server(mc, (w, p) -> check("double tap: flying on the server", p.getAbilities().flying));
            NUM.put("y0", mc.player.getY());
        });
        step("flight: hover", 20, mc -> {
            double drift = Math.abs(mc.player.getY() - NUM.get("y0"));
            check("hover: holds height with no keys (drift " + fmt(drift) + ")", drift < 0.3);
            check("hover: still flying", mc.player.getAbilities().flying);
            NUM.put("z0", mc.player.getZ());
            NUM.put("y0", mc.player.getY());
            mc.options.forwardKey.setPressed(true);
        });
        step("flight: W flies creative style", 20, mc -> {
            double dz = mc.player.getZ() - NUM.get("z0");
            double dy = Math.abs(mc.player.getY() - NUM.get("y0"));
            check("W: moves forward (" + fmt(dz) + " blocks)", dz > 3);
            check("W: level, creative style (drift " + fmt(dy) + ")", dy < 0.5);
            check("W: not sprinting", !mc.player.isSprinting());
            check("W: not the superman pose", !mc.player.isFallFlying() && mc.player.getPose() != EntityPose.FALL_FLYING);
            mc.options.forwardKey.setPressed(false);
        });

        // --- sprint while flying: superman flight in the fall-flying pose, where you look
        step("flight: superman start", 10, mc -> {
            teleport(mc, 0, 4, -4);
        });
        step("flight: press sprint and W", 5, mc -> {
            look(mc);
            mc.options.forwardKey.setPressed(true);
            mc.options.sprintKey.setPressed(true);
            NUM.put("y0", mc.player.getY());
        });
        step("flight: superman pose", 4, mc -> {
            check("superman: sprinting", mc.player.isSprinting());
            check("superman: fall-flying pose on the client", mc.player.isFallFlying() && mc.player.getPose() == EntityPose.FALL_FLYING);
            check("superman: still flying", mc.player.getAbilities().flying);
            server(mc, (w, p) -> check("superman: fall-flying pose on the server", p.isFallFlying() && p.getPose() == EntityPose.FALL_FLYING));
        });
        repeat("flight: superman cruise", 14, mc -> look(mc));
        step("flight: superman speed", 0, mc -> {
            double speed = mc.player.getVelocity().horizontalLength();
            double dy = Math.abs(mc.player.getY() - NUM.get("y0"));
            check("superman: fast along the look direction (" + fmt(speed) + " blocks/tick)", speed > 1.0 && mc.player.getVelocity().z > 1.0);
            check("superman: level while looking level, no gravity (drift " + fmt(dy) + ")", dy < 0.6);
            check("superman: still in the pose", mc.player.isFallFlying());
            server(mc, (w, p) -> check("superman: pose held on the server over time", p.isFallFlying()));
            mc.options.forwardKey.setPressed(false);
            mc.options.sprintKey.setPressed(false);
        });
        step("flight: superman ends when W is released", 6, mc -> {
            check("release W: sprint ends", !mc.player.isSprinting());
            check("release W: pose ends on the client", !mc.player.isFallFlying());
            check("release W: back to creative-style flight", mc.player.getAbilities().flying);
            server(mc, (w, p) -> check("release W: pose ends on the server", !p.isFallFlying()));
        });

        // --- creative-style flight with Intangibility stays creative-style through a solid wall
        step("flight: intangible creative start", 10, mc -> {
            server(mc, (w, p) -> {
                give(p, ModEffects.PONDUS);
                give(p, ModEffects.TOGGLE_INTANGIBILITY);
            });
            teleport(mc, 0, 4, WALL_Z - 3);
        });
        step("flight: intangible creative, W into the wall", 10, mc -> {
            look(mc);
            NUM.put("y0", mc.player.getY());
            NUM.put("inside", 0.0);
            NUM.put("bad", 0.0);
            mc.options.forwardKey.setPressed(true);
        });
        repeat("flight: intangible creative through the wall", 45, mc -> {
            look(mc);
            ClientPlayerEntity p = mc.player;
            if (LegacyFlight.isInsideBlocks(p)) {
                NUM.merge("inside", 1.0, Double::sum);
                if (!p.getAbilities().flying || p.isFallFlying() || !p.noClip) {
                    NUM.merge("bad", 1.0, Double::sum);
                }
            }
        });
        step("flight: intangible creative came out", 0, mc -> {
            mc.options.forwardKey.setPressed(false);
            double exit = origin.getZ() + WALL_Z + WALL_DEPTH;
            check("intangible creative: went inside the wall (" + NUM.get("inside").intValue() + " ticks)", NUM.get("inside") >= 5);
            check("intangible creative: stayed creative-style flying inside (" + NUM.get("bad").intValue() + " bad ticks)", NUM.get("bad") == 0);
            check("intangible creative: came out the far side (z " + fmt(mc.player.getZ() - exit) + " past it)", mc.player.getZ() > exit);
            double dy = Math.abs(mc.player.getY() - NUM.get("y0"));
            check("intangible creative: no sinking (drift " + fmt(dy) + ")", dy < 0.6);
        });
        step("flight: Avex keeps the flight after the intangible grace", 130, mc -> {
            check("after grace: still flying on the client", mc.player.getAbilities().flying);
            check("after grace: flight still allowed", mc.player.getAbilities().allowFlying);
            server(mc, (w, p) -> check("after grace: still flying on the server", p.getAbilities().flying));
        });

        // --- superman flight with Intangibility stays superman through a solid wall
        step("flight: intangible superman start", 5, mc -> teleport(mc, 0, 4, WALL_Z - 8));
        step("flight: intangible superman, sprint and W", 10, mc -> {
            look(mc);
            NUM.put("inside", 0.0);
            NUM.put("bad", 0.0);
            mc.options.forwardKey.setPressed(true);
            mc.options.sprintKey.setPressed(true);
        });
        repeat("flight: intangible superman through the wall", 32, mc -> {
            look(mc);
            ClientPlayerEntity p = mc.player;
            if (LegacyFlight.isInsideBlocks(p)) {
                NUM.merge("inside", 1.0, Double::sum);
                if (!p.isSprinting() || !p.isFallFlying() || !p.getAbilities().flying) {
                    NUM.merge("bad", 1.0, Double::sum);
                }
                if (NUM.get("inside") == 3.0) {
                    server(mc, (w, sp) -> check("intangible superman: pose held on the server inside the wall", sp.isFallFlying()));
                }
            }
        });
        step("flight: intangible superman came out", 0, mc -> {
            double exit = origin.getZ() + WALL_Z + WALL_DEPTH;
            check("intangible superman: went inside the wall (" + NUM.get("inside").intValue() + " ticks)", NUM.get("inside") >= 3);
            check("intangible superman: stayed superman inside (" + NUM.get("bad").intValue() + " bad ticks)", NUM.get("bad") == 0);
            check("intangible superman: came out the far side (z " + fmt(mc.player.getZ() - exit) + " past it)", mc.player.getZ() > exit);
            check("intangible superman: still superman after the wall", mc.player.isFallFlying() && mc.player.isSprinting());
            mc.options.forwardKey.setPressed(false);
            mc.options.sprintKey.setPressed(false);
        });

        // --- landing ends Avex flight (no intangibility)
        step("flight: landing start", 10, mc -> {
            server(mc, (w, p) -> {
                p.removeStatusEffect(ModEffects.TOGGLE_INTANGIBILITY);
                p.removeStatusEffect(ModEffects.PONDUS);
            });
            teleport(mc, 0, 2, 0);
        });
        step("flight: sink with sneak", 5, mc -> mc.options.sneakKey.setPressed(true));
        step("flight: landed", 40, mc -> {
            mc.options.sneakKey.setPressed(false);
            check("landing: on the ground", mc.player.isOnGround());
            check("landing: flight ends", !mc.player.getAbilities().flying);
            check("landing: flight still allowed", mc.player.getAbilities().allowFlying);
            server(mc, (w, p) -> check("landing: flight ends on the server", !p.getAbilities().flying));
        });

        // --- Intangibility on its own still keeps you up inside blocks, then the grace runs out
        step("flight: Avex removed", 5, mc -> server(mc, (w, p) -> p.removeStatusEffect(ModEffects.AVEX)));
        step("flight: no Avex, no flight", 5, mc -> {
            check("no Avex: flight taken away on the client", !mc.player.getAbilities().allowFlying);
            server(mc, (w, p) -> check("no Avex: flight taken away on the server", !p.getAbilities().allowFlying));
            server(mc, (w, p) -> {
                give(p, ModEffects.PONDUS);
                give(p, ModEffects.TOGGLE_INTANGIBILITY);
            });
        });
        step("flight: intangible alone inside the wall", 5, mc -> teleportRaw(mc, 0, 3, WALL_Z + 5));
        step("flight: intangible alone flies inside", 8, mc -> {
            check("intangible alone: inside the wall", LegacyFlight.isInsideBlocks(mc.player));
            check("intangible alone: kept flying inside blocks", mc.player.getAbilities().flying);
            server(mc, (w, p) -> check("intangible alone: flying on the server inside blocks", p.getAbilities().flying));
        });
        step("flight: intangible alone out in the air", 2, mc -> teleportRaw(mc, 0, 6, 20));
        step("flight: intangible alone grace holds", 60, mc -> {
            check("intangible alone: grace keeps flying after leaving blocks", mc.player.getAbilities().flying);
        });
        step("flight: intangible alone grace ends", 60, mc -> {
            check("intangible alone: flight ends after the grace", !mc.player.getAbilities().flying && !mc.player.getAbilities().allowFlying);
            server(mc, (w, p) -> {
                check("intangible alone: flight ends on the server", !p.getAbilities().flying && !p.getAbilities().allowFlying);
                p.removeStatusEffect(ModEffects.TOGGLE_INTANGIBILITY);
                p.removeStatusEffect(ModEffects.PONDUS);
            });
            teleport(mc, 0, 0, 0);
        });

        // --- Tired cuts Avex mid-flight: hidden slow falling until landing, flight back afterwards
        step("flight: Tired start", 10, mc -> server(mc, (w, p) -> {
            give(p, ModEffects.AVEX);
            p.setHealth(p.getMaxHealth());
            p.networkHandler.requestTeleport(origin.getX() + 0.5, origin.getY() + 8, origin.getZ() + 0.5, 0, 0);
        }));
        step("flight: Tired start flying", 5, mc -> server(mc, (w, p) -> {
            p.getAbilities().flying = true;
            p.sendAbilitiesUpdate();
        }));
        step("flight: get Tired", 10, mc -> {
            check("Tired: flying before", mc.player.getAbilities().flying);
            server(mc, (w, p) -> {
                System.out.println("[autotest] before Tired, server: " + flightState(p));
                boolean added = p.addStatusEffect(new StatusEffectInstance(ModEffects.TIRED, 200, 0, false, false, false));
                System.out.println("[autotest] Tired added=" + added + ", server: " + flightState(p));
            });
        });
        step("flight: Tired cuts the flight", 4, mc -> server(mc, (w, p) -> {
            System.out.println("[autotest] Tired, server: " + flightState(p));
            check("Tired: flight cut", !p.getAbilities().flying && !p.getAbilities().allowFlying);
            StatusEffectInstance slow = p.getStatusEffect(StatusEffects.SLOW_FALLING);
            check("Tired: hidden slow falling while falling", slow != null && !slow.shouldShowIcon());
        }));
        step("flight: Tired landed", 120, mc -> server(mc, (w, p) -> {
            System.out.println("[autotest] Tired landed, server: " + flightState(p));
            check("Tired: landed", p.isOnGround());
            check("Tired: slow falling taken away on landing", !p.hasStatusEffect(StatusEffects.SLOW_FALLING));
        }));
        step("flight: Tired over", 90, mc -> {
            check("after Tired: flight allowed again", mc.player.getAbilities().allowFlying);
            server(mc, (w, p) -> check("after Tired: flight allowed again on the server", !p.hasStatusEffect(ModEffects.TIRED) && p.getAbilities().allowFlying));
        });

        // --- the old effects are gone
        step("flight: old effects removed", 0, mc -> {
            check("no Float effect registered", !Registries.STATUS_EFFECT.containsId(new Identifier("lorienlegacies", "float")));
            check("no Intangifly effect registered", !Registries.STATUS_EFFECT.containsId(new Identifier("lorienlegacies", "intangifly")));
        });
    }

    // ================================================================== helpers

    private static void finish() {
        step("report", 40, mc -> {
            mc.options.forwardKey.setPressed(false);
            mc.options.sprintKey.setPressed(false);
            mc.options.jumpKey.setPressed(false);
            mc.options.sneakKey.setPressed(false);
            System.out.println("[autotest] DONE failures=" + FAILURES.size());
            FAILURES.forEach(f -> System.out.println("[autotest]   " + f));
        });
        step("quit", 20, MinecraftClient::scheduleStop);
    }

    private static void step(String name, int delay, Consumer<MinecraftClient> action) {
        STEPS.add(new Step(name, delay, action, null, 0));
    }

    /** Waits (checking every tick, up to {@code timeout} ticks) until the condition holds; a timeout is a failure. */
    private static void waitUntil(String name, int timeout, Predicate<MinecraftClient> condition) {
        STEPS.add(new Step(name, 0, null, condition, timeout));
    }

    /** Server ticks since {@code key} was recorded with {@link #markServerTick}. */
    private static boolean serverTicksSince(MinecraftClient mc, String key, int ticks) {
        Double at = NUM.get(key);
        return at != null && mc.getServer().getTicks() >= at + ticks;
    }

    private static void markServerTick(ServerWorld world, String key) {
        NUM.put(key, (double) world.getServer().getTicks());
    }

    /** The player's flight state on the server, for failure diagnosis. */
    private static String flightState(ServerPlayerEntity p) {
        return "avex=" + p.hasStatusEffect(ModEffects.AVEX) + " tired=" + p.hasStatusEffect(ModEffects.TIRED)
                + " inhibited=" + p.hasStatusEffect(ModEffects.ACTIVE_LEGACY_INHIBITION) + " mode=" + p.interactionManager.getGameMode()
                + " allowFlying=" + p.getAbilities().allowFlying + " flying=" + p.getAbilities().flying
                + " onGround=" + p.isOnGround() + " y=" + fmt(p.getY() - origin.getY())
                + " effects=" + p.getStatusEffects().stream().map(e -> Registries.STATUS_EFFECT.getId(e.getEffectType()) + ":" + e.getDuration()).toList();
    }

    /** The same action on {@code ticks} consecutive ticks. */
    private static void repeat(String name, int ticks, Consumer<MinecraftClient> action) {
        for (int i = 0; i < ticks; i++) {
            step(name + " " + (i + 1) + "/" + ticks, 0, action);
        }
    }

    private static void server(MinecraftClient mc, ServerAction action) {
        var server = mc.getServer();
        var uuid = mc.player.getUuid();
        server.execute(() -> {
            ServerPlayerEntity p = server.getPlayerManager().getPlayer(uuid);
            if (p != null) {
                try {
                    action.run(p.getServerWorld(), p);
                } catch (Throwable t) {
                    fail("server action: " + t);
                    t.printStackTrace(System.out);
                }
            }
        });
    }

    /** Teleports to the range, facing down it (+Z), flying, with no keys held. */
    private static void teleport(MinecraftClient mc, double dx, double dy, double dz) {
        releaseKeys(mc);
        server(mc, (w, p) -> {
            p.setVelocity(0, 0, 0);
            p.networkHandler.requestTeleport(origin.getX() + 0.5 + dx, origin.getY() + dy, origin.getZ() + 0.5 + dz, 0, 0);
            if (p.getAbilities().allowFlying) {
                p.getAbilities().flying = true;
                p.sendAbilitiesUpdate();
            }
        });
    }

    /** Teleports without touching flight. */
    private static void teleportRaw(MinecraftClient mc, double dx, double dy, double dz) {
        releaseKeys(mc);
        server(mc, (w, p) -> p.networkHandler.requestTeleport(origin.getX() + 0.5 + dx, origin.getY() + dy, origin.getZ() + 0.5 + dz, 0, 0));
    }

    /** Looks straight down the range, level. */
    private static void look(MinecraftClient mc) {
        mc.player.setYaw(0);
        mc.player.setPitch(0);
    }

    private static void releaseKeys(MinecraftClient mc) {
        mc.options.forwardKey.setPressed(false);
        mc.options.sprintKey.setPressed(false);
        mc.options.jumpKey.setPressed(false);
        mc.options.sneakKey.setPressed(false);
    }

    private static void give(ServerPlayerEntity player, StatusEffect effect) {
        player.addStatusEffect(new StatusEffectInstance(effect, Integer.MAX_VALUE, 0, false, false, false));
    }

    private static void check(String what, boolean ok) {
        System.out.println("[autotest] " + (ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            FAILURES.add(what);
        }
    }

    private static void fail(String what) {
        check(what, false);
    }

    private static String fmt(double d) {
        return String.format("%.2f", d);
    }
}
