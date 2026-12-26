package net.scarab.lorienlegacies.ability;

/**
 * Glacen's icicles in the hand (Cryokinesis, piece 22): a click forms an icicle in the frost over the hand, which
 * lifts off and hovers above it. Held, it does not grow bigger: more icicles form beside it, spreading out into a
 * fan, up to {@link #MAX}, each paid for as it forms. The next click launches them all. The steps are
 * {@link HandCast}'s; its growth is the time the icicles have hovered.
 */
public final class IcicleCast extends HandCast {
    /** Icicles at most. */
    public static final int MAX = 3;
    /** Ticks of hovering by which each further icicle has formed. */
    public static final int STEP_TICKS = 25;
    /** A further icicle takes this long to form, from a sliver to its full length; it is paid for as it begins. */
    public static final int FORM_TICKS = 8;

    public IcicleCast() {
        super(STEP_TICKS * (MAX - 1));
    }

    /** How many icicles there are (formed or forming) after {@code charge} ticks of hovering. */
    public static int countFor(int charge) {
        return Math.min(MAX, 1 + Math.max(0, (charge + FORM_TICKS) / STEP_TICKS));
    }

    /** How many icicles are on the hand now (1 from the conjure on, while hovering and through the throw). */
    public int count() {
        return active() ? countFor(charge()) : 0;
    }

    /** The next tick of growth begins another icicle (and it must be paid for). */
    public boolean formsNext() {
        return growing() && countFor(charge() + 1) > countFor(charge());
    }

    /**
     * How far icicle {@code index} (0 the first) has formed, 0 to 1, smooth between ticks: the first through the
     * conjure, each further one over FORM_TICKS from when it began.
     */
    public float formed(int index, float partialTick) {
        if (!active()) {
            return 0.0F;
        }
        if (index == 0) {
            return phase() == Phase.CONJURE ? Math.min(1.0F, time(partialTick) / CONJURE_TICKS) : 1.0F;
        }
        float charge = growing() ? charge() + partialTick : charge();
        return Math.max(0.0F, Math.min(1.0F, (charge - index * STEP_TICKS + FORM_TICKS) / FORM_TICKS));
    }
}
