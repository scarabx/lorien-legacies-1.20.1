package net.scarab.lorienlegacies.client.tutorial;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/**
 * Which tutorial scenes there are (REBORN_PLAN.md, piece 15): for each legacy how it is gained, for each ability
 * how it is used. Every legacy but Telekinesis (everyone has it) has its gain scene (piece 17); the use scenes come
 * with each ability's overhaul, Lumen's first.
 */
public final class Tutorials {
    private Tutorials() {
    }

    @Nullable
    private static Function<ClientLevel, Script> gainScene(Legacy legacy) {
        return switch (legacy) {
            case LUMEN -> LumenScenes::gain;
            case ACCELIX -> GainScenes::accelix;
            case AVEX -> GainScenes::avex;
            case GLACEN -> GainScenes::glacen;
            case KINETIC_DETONATION -> GainScenes::kineticDetonation;
            case NOVIS -> GainScenes::novis;
            case NOXEN -> GainScenes::noxen;
            case PONDUS -> GainScenes::pondus;
            case REGENERAS -> GainScenes::regeneras;
            case STURMA -> GainScenes::sturma;
            case SUBMARI -> GainScenes::submari;
            case TELETRAS -> GainScenes::teletras;
            case XIMIC -> GainScenes::ximic;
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
