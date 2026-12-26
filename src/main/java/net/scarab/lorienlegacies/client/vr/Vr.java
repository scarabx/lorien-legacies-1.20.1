package net.scarab.lorienlegacies.client.vr;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.InteractionHand;
import net.scarab.lorienlegacies.LorienLegacies;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Virtual reality (Vivecraft), for the rest of the mod (REBORN_PLAN.md, piece 10). Safe to call always: with
 * no Vivecraft, with its headset off, or if anything about it fails, {@link #active} is false and the mod is
 * the flat-screen mod.
 *
 * <p>For a legacy made from now on: something on your hand is a {@link net.scarab.lorienlegacies.client.hand.HandEffect};
 * something to choose from in front of you is a {@link VrPanel}; anything else asks here where the head and
 * hands are. In VR the world is drawn once for each eye (and for mirrors and cameras), so what is drawn in
 * it must not move on by itself on each draw, and nothing may assume the camera is where the player's eyes are.
 */
public final class Vr {
    private static final Logger LOGGER = LoggerFactory.getLogger(LorienLegacies.MOD_ID);

    @Nullable
    private static VrLink link;
    private static boolean sought;

    private Vr() {
    }

    private interface Question<T> {
        T ask(VrLink link) throws ReflectiveOperationException;
    }

    /** The game is being played in a headset right now. */
    public static boolean active() {
        return ask(VrLink::running, false);
    }

    /** What is being drawn right now is seen by the player's own eyes in VR (not a mirror, a camera or the flat HUD). */
    public static boolean ownEyes() {
        return active() && switch (ask(VrLink::pass, "")) {
            case "LEFT", "RIGHT", "CENTER" -> true;
            default -> false;
        };
    }

    /** The player's head, as drawn this frame; null when not in VR. */
    @Nullable
    public static VrPose head() {
        return active() ? ask(VrLink::head, null) : null;
    }

    /** One of the player's hands, as drawn this frame: its fingertips, and the way it points. Null when not in VR. */
    @Nullable
    public static VrPose hand(InteractionHand hand) {
        return active() ? ask(link -> link.hand(hand), null) : null;
    }

    /** How big the player is (Vivecraft's world scale), 1 normally: sizes near the body go by this. */
    public static float scale() {
        return active() ? ask(VrLink::scale, 1.0F) : 1.0F;
    }

    /**
     * Has Vivecraft draw your own body in the headset ({@code on}) or not, giving back what it was before (false
     * when not in VR, or on a Vivecraft that cannot).
     */
    public static boolean showBody(boolean on) {
        return active() && ask(link -> link.showBody(on), false);
    }

    /** The turning stick's up and down, -1 to 1 (0 when not in VR, or when Vivecraft will not say). */
    public static float turnStickY() {
        return active() ? ask(VrLink::turnStickY, 0.0F) : 0.0F;
    }

    /** Shakes a hand's controller a little ({@code strength} 0 to 1). */
    public static void buzz(InteractionHand hand, float seconds, float strength) {
        if (active()) {
            ask(link -> {
                link.buzz(hand, seconds, strength);
                return null;
            }, null);
        }
    }

    /** Any failure means no VR from then on, said once in the log. */
    private static <T> T ask(Question<T> question, T without) {
        try {
            if (!sought) {
                sought = true;
                link = FabricLoader.getInstance().isModLoaded("vivecraft") ? VrLink.find() : null;
            }
            return link == null ? without : question.ask(link);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            link = null;
            LOGGER.error("Vivecraft is not answering as expected: playing without VR support", e);
            return without;
        }
    }
}
