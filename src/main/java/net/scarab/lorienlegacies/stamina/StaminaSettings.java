package net.scarab.lorienlegacies.stamina;

import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * The stamina settings a pack maker can tune (the user, 4 Dec 2026: "add config option to tune stamina
 * loss/stamina return/stamina use and add overexertion"), in {@code config/lorienlegacies.properties}.
 * The file is written with its defaults, which are the mod's own numbers, the first time it is missing,
 * and read again whenever a world starts. Server side: in multiplayer the server's file counts.
 */
public record StaminaSettings(float lossMultiplier, float useMultiplier, float returnPerSecond,
                              float returnDelaySeconds, boolean overexertion, float staminaPerHeart,
                              float floorHearts) {
    private static final Logger LOG = LoggerFactory.getLogger("lorienlegacies");
    public static final String FILE_NAME = "lorienlegacies.properties";
    public static final StaminaSettings DEFAULTS = new StaminaSettings(1.0F, 1.0F,
            StaminaRules.REGEN_PER_TICK * 20.0F, StaminaRules.REGEN_DELAY_TICKS / 20.0F, true, 10.0F, 3.0F);

    private static volatile StaminaSettings current = DEFAULTS;

    public static StaminaSettings get() {
        return current;
    }

    /** For a test: these settings until the next load or set. */
    public static void set(StaminaSettings settings) {
        current = settings;
    }

    /** Stamina coming back each tick once resting. */
    public float returnPerTick() {
        return returnPerSecond / 20.0F;
    }

    /** Ticks without any cost before stamina starts coming back. */
    public int returnDelayTicks() {
        return Math.round(returnDelaySeconds * 20.0F);
    }

    /** Health points (a heart is 2) that overexertion keeps: it never takes you below this. */
    public float floorHealth() {
        return floorHearts * 2.0F;
    }

    /** Reads the game's settings file, writing it with the defaults first if it is not there. */
    public static void load() {
        current = load(FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME));
    }

    /** Reads the settings at {@code file}, writing the defaults there first if it is missing. */
    public static StaminaSettings load(Path file) {
        if (!Files.exists(file)) {
            try {
                Files.createDirectories(file.getParent());
                Files.writeString(file, DEFAULT_FILE, StandardCharsets.UTF_8);
            } catch (IOException e) {
                LOG.warn("Lorien Legacies: could not write {}, using the default stamina settings", file, e);
            }
            return DEFAULTS;
        }
        Properties values = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            values.load(reader);
        } catch (IOException e) {
            LOG.warn("Lorien Legacies: could not read {}, using the default stamina settings", file, e);
            return DEFAULTS;
        }
        return new StaminaSettings(
                number(values, "stamina.loss_multiplier", DEFAULTS.lossMultiplier, 0.0F, 100.0F),
                number(values, "stamina.use_multiplier", DEFAULTS.useMultiplier, 0.0F, 100.0F),
                number(values, "stamina.return_per_second", DEFAULTS.returnPerSecond, 0.0F, 1000.0F),
                number(values, "stamina.return_delay_seconds", DEFAULTS.returnDelaySeconds, 0.0F, 600.0F),
                flag(values, "overexertion.enabled", DEFAULTS.overexertion),
                number(values, "overexertion.stamina_per_heart", DEFAULTS.staminaPerHeart, 0.1F, 10000.0F),
                // at least half a heart: overexertion never kills
                number(values, "overexertion.floor_hearts", DEFAULTS.floorHearts, 0.5F, 1000.0F));
    }

    private static float number(Properties values, String key, float fallback, float min, float max) {
        String text = values.getProperty(key);
        if (text == null) {
            return fallback;
        }
        try {
            float value = Float.parseFloat(text.trim());
            if (Float.isFinite(value) && value >= min && value <= max) {
                return value;
            }
        } catch (NumberFormatException ignored) {
            // warned below
        }
        LOG.warn("Lorien Legacies: {} = {} is not a number from {} to {}; using {}", key, text.trim(), min, max, fallback);
        return fallback;
    }

    private static boolean flag(Properties values, String key, boolean fallback) {
        String text = values.getProperty(key);
        if (text == null) {
            return fallback;
        }
        String value = text.trim().toLowerCase(java.util.Locale.ROOT);
        if (value.equals("true") || value.equals("false")) {
            return value.equals("true");
        }
        LOG.warn("Lorien Legacies: {} = {} is not true or false; using {}", key, text.trim(), fallback);
        return fallback;
    }

    /** The file as it is first written: every setting at its default, each explained. */
    public static final String DEFAULT_FILE = """
            # Lorien Legacies: stamina settings.
            # Read whenever a world starts; in multiplayer the server's file counts.
            # Delete this file to get the defaults back. A value that cannot be read uses its default.

            # Stamina loss: what abilities drain while they work (Avex flight, Accelix, Novis,
            # Impenetrable Skin's upkeep, Intangibility, Human Fireball, Move, Freeze Water's upkeep).
            # 1 = as made, 0.5 = half as much, 2 = twice as much.
            stamina.loss_multiplier = 1.0

            # Stamina use: what an ability costs each time it is used (a fireball and its growth, an
            # icicle, an impale, a teleport, Push and Pull, Deflect, lightning, weather, a kinetic charge, the
            # hits of the hand abilities, Skin's share of each hit it stops, Freeze Water per block, Regeneras).
            # The costs written in the abilities' descriptions are the ones at 1.
            stamina.use_multiplier = 1.0

            # Stamina return: how much comes back each second once you rest, and how many seconds
            # without any stamina cost before it starts. A full bar is 100.
            stamina.return_per_second = 5.0
            stamina.return_delay_seconds = 1.5

            # Overexertion: past an empty bar your abilities keep working and cost health instead,
            # one heart for every this much stamina, never taking you below the floor. At the floor
            # every legacy pauses (exhausted) until the bar is full again. false = they pause at an
            # empty bar. Overexertion never kills: the floor is at least half a heart.
            overexertion.enabled = true
            overexertion.stamina_per_heart = 10.0
            overexertion.floor_hearts = 3.0
            """;
}
