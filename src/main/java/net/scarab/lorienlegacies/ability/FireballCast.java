package net.scarab.lorienlegacies.ability;

/**
 * Lumen's fireball in the hand (piece 5): a click conjures it (fire grows from the wrist over the hand, then the
 * flames draw together into a ball that pops off and hovers above the hand), held it grows (piece 6), the next
 * click throws it. The steps are {@link HandCast}'s.
 */
public final class FireballCast extends HandCast {
    /** A ball held over the hand grows for this long, then stays full grown (piece 6); its growth is paid for as it grows. */
    public static final int GROW_TICKS = 80;
    /** A full-grown ball is this many times the normal one: its flames, its reach and its blast. */
    public static final float MAX_SIZE = 2.5F;

    public FireballCast() {
        super(GROW_TICKS);
    }

    /** The ball's size, 1 (normal) to MAX_SIZE, smooth between ticks while it grows. */
    public float size(float partialTick) {
        return sizeFor(growing() ? charge() + partialTick : charge());
    }

    /**
     * 0 (normal) to 1 (full grown) after {@code charge} ticks on the hand: slowly at first (a ball thrown as
     * soon as it hovers is the normal one), fastest midway, easing into its full size.
     */
    public static float growthFor(float charge) {
        float x = Math.min(1.0F, Math.max(0.0F, charge / GROW_TICKS));
        return x * x * (3.0F - 2.0F * x);
    }

    public static float sizeFor(float charge) {
        return 1.0F + (MAX_SIZE - 1.0F) * growthFor(charge);
    }

    /** 0 (normal) to 1 (full grown) for a ball of this size. */
    public static float growthOf(float size) {
        return Math.min(1.0F, Math.max(0.0F, (size - 1.0F) / (MAX_SIZE - 1.0F)));
    }
}
