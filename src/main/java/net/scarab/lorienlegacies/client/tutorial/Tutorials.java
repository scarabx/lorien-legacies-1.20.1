package net.scarab.lorienlegacies.client.tutorial;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/**
 * Which tutorial scenes there are (REBORN_PLAN.md, piece 15): for each legacy how it is gained, for each ability
 * how it is used. Lumen's are built first, for the playtest; the others come after it, the same way.
 */
public final class Tutorials {
    private Tutorials() {
    }

    @Nullable
    private static Function<ClientLevel, Script> gainScene(Legacy legacy) {
        return switch (legacy) {
            case LUMEN -> LumenScenes::gain;
            default -> null;
        };
    }

    @Nullable
    private static Function<ClientLevel, Script> useScene(Ability ability) {
        return switch (ability) {
            case LUMEN_PYROKINESIS -> LumenScenes::pyrokinesis;
            case LUMEN_HUMAN_FIREBALL -> LumenScenes::humanFireball;
            default -> null;
        };
    }

    public static boolean hasGain(Legacy legacy) {
        return gainScene(legacy) != null;
    }

    public static boolean hasUse(Ability ability) {
        return useScene(ability) != null;
    }

    /** Plays how this legacy is gained. False when there is no such scene yet. */
    public static boolean showGain(Legacy legacy) {
        return show(gainScene(legacy));
    }

    /** Plays how this ability is used. False when there is no such scene yet. */
    public static boolean showUse(Ability ability) {
        return show(useScene(ability));
    }

    private static boolean show(@Nullable Function<ClientLevel, Script> scene) {
        ClientLevel level = Minecraft.getInstance().level;
        if (scene == null || level == null) {
            return false;
        }
        Hologram.show(scene.apply(level));
        return true;
    }
}
