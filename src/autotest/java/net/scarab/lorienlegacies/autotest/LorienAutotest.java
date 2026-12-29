package net.scarab.lorienlegacies.autotest;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.GenericDirtMessageScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.legacy.Legacy;
import net.scarab.lorienlegacies.stamina.StaminaRules;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * Scripted in-game test run. Only active with -Dlorienlegacies.autotest=true
 * (./gradlew runAutotest -PautotestOnly=&lt;scenario&gt;). Each scenario builds its own test range and
 * runs on its own; nothing runs unless a scenario is named, so the whole suite never runs by accident.
 * Prints "[autotest] DONE failures=N" and quits. Screenshots go to run-autotest/screenshots/.
 */
public class LorienAutotest implements ClientModInitializer {
    static final String WORLD = "lorien_autotest";
    private static final Map<String, Runnable> SCENARIOS = Map.ofEntries(
            Map.entry("data", DataScenario::build),
            Map.entry("stamina", StaminaScenario::build),
            Map.entry("radial", RadialScenario::build),
            Map.entry("centre", CentreScenario::build),
            Map.entry("art", ArtScenario::build),
            Map.entry("flight", FlightScenario::build),
            Map.entry("avexmining", AvexMiningScenario::build),
            Map.entry("abilities", AbilitiesScenario::build),
            Map.entry("hum", HumScenario::build),
            Map.entry("drain", DrainScenario::build),
            Map.entry("fireball", FireballScenario::build),
            Map.entry("bigfireball", BigFireballScenario::build),
            Map.entry("handfire", HandFireScenario::build),
            Map.entry("freepassives", FreePassivesScenario::build),
            Map.entry("overexertion", OverexertionScenario::build),
            Map.entry("charring", CharringScenario::build),
            Map.entry("playerash", PlayerAshScenario::build),
            Map.entry("blockash", BlockAshScenario::build),
            Map.entry("tutorial", TutorialScenario::build),
            Map.entry("tutorialvr", TutorialScenario::buildVr),
            Map.entry("gainscenes", GainScenesScenario::build),
            Map.entry("gainscenesvr", GainScenesScenario::buildVr),
            Map.entry("hologramcontrols", HologramControlsScenario::build),
            Map.entry("usescenes", UseScenesScenario::build),
            Map.entry("usescenesvr", UseScenesScenario::buildVr),
            Map.entry("hologramcontrolsvr", HologramControlsScenario::buildVr),
            Map.entry("bestowal", BestowalScenario::build),
            Map.entry("pyrokinesis", PyrokinesisScenario::build),
            Map.entry("humanfireball", HumanFireballScenario::build),
            Map.entry("firstpersonbody", FirstPersonBodyScenario::build),
            Map.entry("humanfireballvr", HumanFireballScenario::buildVr),
            Map.entry("cryokinesis", CryokinesisScenario::build),
            Map.entry("cryokinesisvr", CryokinesisScenario::buildVr),
            Map.entry("freezewater", FreezeWaterScenario::build),
            Map.entry("telekinesis", TelekinesisScenario::build),
            Map.entry("telekinesisvr", TelekinesisScenario::buildVr),
            Map.entry("telekinesistree", TelekinesisScenario::buildTree),
            Map.entry("firelight", FireLightScenario::build),
            Map.entry("firelightsodium", FireLightScenario::buildSodium),
            Map.entry("lumensmelt", OreSmeltingScenario::build),
            Map.entry("legacylist", LegacyListScenario::build),
            Map.entry("ximicstir", XimicStirScenario::build),
            Map.entry("vrhands", VrScenario::buildHands),
            Map.entry("vr", VrScenario::build),
            Map.entry("vrold", VrScenario::buildOld));

    private static final List<Step> STEPS = new ArrayList<>();
    private static final List<String> FAILURES = Collections.synchronizedList(new ArrayList<>());
    /** Numbers shared between steps and the server thread. */
    static final Map<String, Double> NUM = new ConcurrentHashMap<>();
    static BlockPos origin;
    /** A scenario's watcher, run at the end of every server tick while set (exact per tick, unlike a step). */
    static volatile Consumer<MinecraftServer> serverTick;
    private static int index;
    private static int wait;
    private static int untilTicks;
    private static boolean loading;
    private static boolean fresh = true;
    private static boolean optionsSet;
    private static boolean busy;

    private record Step(String name, int delay, Consumer<Minecraft> action, Predicate<Minecraft> until, int timeout) {
    }

    interface ServerAction {
        void run(ServerLevel level, ServerPlayer player);
    }

    @Override
    public void onInitializeClient() {
        if (!Boolean.getBoolean("lorienlegacies.autotest")) {
            return;
        }
        String only = System.getProperty("lorienlegacies.autotest.only", "").trim();
        List<String> chosen = only.isEmpty() ? List.of() : List.of(only.split(","));
        if (chosen.isEmpty()) {
            step("no scenario", 0, mc -> fail("no scenario chosen: ./gradlew runAutotest -PautotestOnly=" + String.join(",", SCENARIOS.keySet())));
        }
        step("settle", 60, mc -> {
        });
        for (String name : chosen) {
            Runnable scenario = SCENARIOS.get(name.trim());
            if (scenario == null) {
                step("unknown scenario", 0, mc -> fail("unknown scenario " + name + ", known: " + SCENARIOS.keySet()));
            } else {
                scenario.run();
            }
        }
        step("no status effects anywhere", 0, mc -> check("the mod registers no status effects",
                net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.keySet().stream().noneMatch(id -> id.getNamespace().equals("lorienlegacies"))));
        finish();
        wait = STEPS.get(0).delay;
        ClientTickEvents.END_CLIENT_TICK.register(LorienAutotest::tick);
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            Consumer<MinecraftServer> watcher = serverTick;
            if (watcher != null) {
                watcher.accept(server);
            }
        });
    }

    private static void tick(Minecraft mc) {
        if (busy) {
            return; // quitting the world runs client ticks of its own
        }
        if (!optionsSet) {
            optionsSet = true;
            mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0.0); // test games are muted
            mc.options.pauseOnLostFocus = false;
            mc.options.save();
        }
        if (mc.level == null || mc.player == null) {
            // the world waits for the game's first resource load: block updates that arrive before the
            // block models exist fail on the client (ModelManager.modelGroups is still null)
            if (!loading && mc.screen instanceof TitleScreen && mc.getOverlay() == null) {
                loading = true;
                mc.getWindow().setWindowed(1280, 720);
                if (fresh) {
                    prepareWorld(mc);
                }
                mc.createWorldOpenFlows().loadLevel(mc.screen, WORLD);
            }
            return;
        }
        loading = false;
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
                return;
            }
            System.out.println("[autotest] step " + (index + 1) + "/" + STEPS.size() + ": " + step.name + " (" + untilTicks + " ticks)");
            if (!met) {
                fail(step.name + ": timed out");
            }
            untilTicks = 0;
            advance();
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

    private static void advance() {
        index++;
        if (index < STEPS.size()) {
            wait = STEPS.get(index).delay;
        }
    }

    /** A fresh copy of the dev world each run, so tests never touch the real save. */
    private static void prepareWorld(Minecraft mc) {
        Path saves = mc.gameDirectory.toPath().resolve("saves");
        Path target = saves.resolve(WORLD);
        Path source = mc.gameDirectory.toPath().getParent().resolve("run/saves/New World");
        try {
            if (Files.exists(target)) {
                try (Stream<Path> files = Files.walk(target)) {
                    files.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
                }
            }
            Files.createDirectories(saves);
            try (Stream<Path> files = Files.walk(source)) {
                for (Path p : (Iterable<Path>) files::iterator) {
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

    // ================================================================== building blocks for scenarios

    static void step(String name, int delay, Consumer<Minecraft> action) {
        STEPS.add(new Step(name, delay, action, null, 0));
    }

    /** Waits (checking every tick, up to {@code timeout} ticks) until the condition holds; a timeout is a failure. */
    static void waitUntil(String name, int timeout, Predicate<Minecraft> condition) {
        STEPS.add(new Step(name, 0, null, condition, timeout));
    }

    /** The same action on {@code ticks} consecutive ticks. */
    static void repeat(String name, int ticks, Consumer<Minecraft> action) {
        for (int i = 0; i < ticks; i++) {
            step(name + " " + (i + 1) + "/" + ticks, 0, action);
        }
    }

    /** Saves and quits to the title screen, then opens the same world again (not a fresh copy). */
    static void saveAndReload(String name) {
        step(name + ": save and quit", 5, mc -> {
            busy = true;
            try {
                mc.level.disconnect();
                mc.clearLevel(new GenericDirtMessageScreen(Component.literal("Saving")));
                fresh = false;
                mc.setScreen(new TitleScreen());
            } finally {
                busy = false;
            }
        });
        waitUntil(name + ": world open again", 1200, mc -> mc.player != null && mc.getSingleplayerServer() != null
                && mc.getSingleplayerServer().getTickCount() > 40);
    }

    /** Runs on the server thread, with the server's copy of this player. */
    static void server(Minecraft mc, ServerAction action) {
        var server = mc.getSingleplayerServer();
        var uuid = mc.player.getUUID();
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(uuid);
            if (p != null) {
                try {
                    action.run(p.serverLevel(), p);
                } catch (Throwable t) {
                    fail("server action: " + t);
                    t.printStackTrace(System.out);
                }
            }
        });
    }

    static boolean serverTicksSince(Minecraft mc, String key, int ticks) {
        Double at = NUM.get(key);
        return at != null && mc.getSingleplayerServer().getTickCount() >= at + ticks;
    }

    static void markServerTick(ServerLevel level, String key) {
        NUM.put(key, (double) level.getServer().getTickCount());
    }

    /**
     * A flat, quiet test range high in the sky: day, clear, no mobs, the player in survival with full
     * health, no legacies and a full bar, standing on a stone pad at {@link #origin}.
     */
    /**
     * Overexertion on or off for a test of what an empty bar does without it (the settings as the game's
     * file has them otherwise); StaminaSettings.load() puts the file's settings back.
     */
    static void overexertion(boolean on) {
        net.scarab.lorienlegacies.stamina.StaminaSettings s = net.scarab.lorienlegacies.stamina.StaminaSettings.get();
        net.scarab.lorienlegacies.stamina.StaminaSettings.set(new net.scarab.lorienlegacies.stamina.StaminaSettings(
                s.lossMultiplier(), s.useMultiplier(), s.returnPerSecond(), s.returnDelaySeconds(), on,
                s.staminaPerHeart(), s.floorHearts()));
    }

    static void buildRange(ServerLevel level, ServerPlayer player, int length) {
        player.setGameMode(GameType.SURVIVAL);
        level.setDayTime(6000);
        level.setWeatherParameters(12000, 0, false, false);
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, level.getServer());
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, level.getServer());
        BlockPos o = BlockPos.containing(player.getX(), 200, player.getZ());
        origin = o;
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -8; dz <= length; dz++) {
                for (int dy = -1; dy <= 14; dy++) {
                    level.setBlock(o.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                level.setBlock(o.offset(dx, -1, dz), Blocks.STONE.defaultBlockState(), 2);
            }
        }
        level.getEntitiesOfClass(Monster.class, new AABB(o).inflate(64), e -> true).forEach(e -> e.discard());
        player.removeAllEffects();
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(20);
        LegacyData data = Legacies.data(player);
        for (Legacy legacy : Legacy.values()) {
            data.remove(legacy);
        }
        data.setStamina(StaminaRules.MAX);
        data.setExhausted(false);
        player.connection.teleport(o.getX() + 0.5, o.getY(), o.getZ() + 0.5, 0, 0);
    }

    /** Saves a screenshot as run-autotest/screenshots/{@code name}.png (for a person to look at). */
    static void screenshot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), message -> System.out.println("[autotest] screenshot " + name));
    }

    static void releaseKeys(Minecraft mc) {
        mc.options.keyUp.setDown(false);
        mc.options.keySprint.setDown(false);
        mc.options.keyJump.setDown(false);
        mc.options.keyShift.setDown(false);
        mc.options.keyAttack.setDown(false);
        mc.options.keyUse.setDown(false);
    }

    static void check(String what, boolean ok) {
        System.out.println("[autotest] " + (ok ? "ok   " : "FAIL ") + what);
        if (!ok) {
            FAILURES.add(what);
        }
    }

    static void fail(String what) {
        check(what, false);
    }

    static String fmt(double d) {
        return String.format("%.2f", d);
    }

    private static void finish() {
        step("report", 40, mc -> {
            releaseKeys(mc);
            System.out.println("[autotest] DONE failures=" + FAILURES.size());
            FAILURES.forEach(f -> System.out.println("[autotest]   " + f));
        });
        step("quit", 20, Minecraft::stop);
    }
}
