package net.scarab.lorienlegacies.client.tutorial;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/**
 * Which tutorial scenes there are (REBORN_PLAN.md, piece 15): for each legacy how it is gained, for each ability
 * how it is used. Every legacy but Telekinesis (everyone has it) has its gain scene (piece 17); every ability its use
 * scene (Lumen's in LumenScenes, the rest in UseScenes; piece 18), each rewritten when its ability is overhauled.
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
            case ACCELIX_SPEED -> UseScenes::accelixSpeed;
            case AVEX_FLIGHT -> UseScenes::avexFlight;
            case NOXEN_SIGHT -> UseScenes::noxenSight;
            case REGENERAS_HEALING -> UseScenes::regenerasHealing;
            case SUBMARI_BREATHING -> UseScenes::submariBreathing;
            case GLACEN_ICEBALL -> UseScenes::glacenIceball;
            case GLACEN_ICICLES -> UseScenes::glacenIcicles;
            case GLACEN_ICE_HANDS -> UseScenes::glacenIceHands;
            case GLACEN_FREEZE_WATER -> UseScenes::glacenFreezeWater;
            case KINETIC_CHARGE -> UseScenes::kineticCharge;
            case NOVIS_INVISIBILITY -> UseScenes::novisInvisibility;
            case PONDUS_SKIN -> UseScenes::pondusSkin;
            case PONDUS_INTANGIBILITY -> UseScenes::pondusIntangibility;
            case STURMA_LIGHTNING -> UseScenes::sturmaLightning;
            case STURMA_WEATHER -> UseScenes::sturmaWeather;
            case TELEKINESIS_PUSH -> UseScenes::telekinesisPush;
            case TELEKINESIS_PULL -> UseScenes::telekinesisPull;
            case TELEKINESIS_MOVE -> UseScenes::telekinesisMove;
            case TELEKINESIS_DEFLECT -> UseScenes::telekinesisDeflect;
            case TELETRAS_TELEPORT -> UseScenes::teletrasTeleport;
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
        Hologram.show(scene, level);
        Minecraft.getInstance().setScreen(new HologramControls());
        return true;
    }
}
