package net.scarab.lorienlegacies.ability;

/**
 * Lumen's fireball in the hand (piece 5): a click conjures it (fire grows from the wrist over the hand,
 * then the flames draw together into a ball that pops off and hovers above the hand), the next click
 * throws it (the hand rises and comes back, then drives forward until it is flat, and the ball leaves).
 * <p>
 * The same steps run on the server, which spends the stamina and throws the real fireball, and on every
 * client, which draws the hand, the flames and the ball. Each side ticks its own copy, so they stay in
 * step with a packet only when something starts. All times are in ticks (20 a second), chosen for
 * playtesting: very fast, but slow enough to see.
 */
public final class FireballCast {
    /** Fire grows from the wrist over the hand. */
    public static final int CONJURE_TICKS = 8;
    /** The flames draw together and the ball lifts off the hand. */
    public static final int POP_TICKS = 4;
    /** The hand rises and comes back towards you. */
    public static final int WINDUP_TICKS = 3;
    /** The hand drives forward until it is almost flat; the ball leaves at the end. */
    public static final int THRUST_TICKS = 3;
    /** The arm settles after the throw. */
    public static final int FOLLOW_TICKS = 5;
    /** Tick of the throw at which the ball leaves the hand. */
    public static final int RELEASE_TICK = WINDUP_TICKS + THRUST_TICKS;
    /** A ball held over the hand grows for this long, then stays full grown (piece 6); its growth is paid for as it grows. */
    public static final int GROW_TICKS = 80;
    /** A full-grown ball is this many times the normal one: its flames, its reach and its blast. */
    public static final float MAX_SIZE = 2.5F;
    /**
     * Pyrokinesis's burning hand (piece 13) stops at this tick of the conjure: the fire covers the whole hand, the moment before
     * it draws together into the ball (which starts to form at 70% of the conjure).
     */
    public static final int HANDS_HOLD_TICKS = 6;

    public enum Phase {
        NONE, CONJURE, POP, HOVER, THROW;

        private static final Phase[] VALUES = values();

        public static Phase of(int ordinal) {
            return ordinal >= 0 && ordinal < VALUES.length ? VALUES[ordinal] : NONE;
        }
    }

    /** What a tick or a click did. */
    public enum Event {
        NOTHING,
        /** A conjure started: it costs stamina (the caller decides whether it may). */
        CONJURE,
        /** The ball popped off the hand and hovers. */
        POPPED,
        /** The throw started. */
        THROW,
        /** The ball left the hand. */
        RELEASED,
        /** The throw finished and another click is waiting: conjure the next one (if stamina allows). */
        CONJURE_NEXT
    }

    private Phase phase = Phase.NONE;
    private int age;
    /** Clicked while still conjuring: throw the moment it hovers. */
    private boolean throwQueued;
    /** Clicked while throwing: conjure the next one straight after. */
    private boolean conjureQueued;
    /** How long the ball has grown on the hand (ticks, at most GROW_TICKS), kept through its throw. */
    private int charge;
    /** It stopped growing: the stamina ran out (the server says so; the ball stays as it is). */
    private boolean stalled;

    public Phase phase() {
        return phase;
    }

    /** Ticks since the current phase began. */
    public int age() {
        return age;
    }

    public boolean throwQueued() {
        return throwQueued;
    }

    public boolean conjureQueued() {
        return conjureQueued;
    }

    /** How long the ball has grown (ticks, at most GROW_TICKS): while it hovers, and through its throw. */
    public int charge() {
        return phase == Phase.HOVER || phase == Phase.THROW ? charge : 0;
    }

    public boolean stalled() {
        return stalled;
    }

    /** It grows on next tick (and that growth must be paid for). */
    public boolean growing() {
        return phase == Phase.HOVER && !stalled && charge < GROW_TICKS;
    }

    /** No stamina for more: it stops growing and stays the size it is. */
    public void stall() {
        stalled = true;
    }

    /** The ball's size, 1 (normal) to MAX_SIZE, smooth between ticks while it grows. */
    public float size(float partialTick) {
        return sizeFor(growing() ? charge + partialTick : charge());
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

    /** Takes the server's word for where the cast stands (Packets.Cast). */
    public void set(Phase phase, int age, boolean throwQueued, boolean conjureQueued, int charge, boolean stalled) {
        this.phase = phase;
        this.age = age;
        this.throwQueued = throwQueued;
        this.conjureQueued = conjureQueued;
        this.charge = charge;
        this.stalled = stalled;
    }

    public boolean active() {
        return phase != Phase.NONE;
    }

    /** True while there is a ball (forming, hovering, or in the hand during the throw). */
    public boolean holdsBall() {
        return phase == Phase.POP || phase == Phase.HOVER || (phase == Phase.THROW && age < RELEASE_TICK);
    }

    public void start(Phase next) {
        charge = next == Phase.THROW ? charge() : 0;          // a throw keeps what the ball grew to
        stalled = false;
        phase = next;
        age = 0;
        if (next == Phase.NONE || next == Phase.CONJURE) {
            throwQueued = false;
            conjureQueued = false;
        }
    }

    public void cancel() {
        start(Phase.NONE);
    }

    /**
     * Starts the conjure {@code age} ticks in: the fire is already that far over the hand (Pyrokinesis, piece 13),
     * so the conjure carries on from there.
     */
    public void conjureFrom(int age) {
        start(Phase.CONJURE);
        this.age = Math.max(0, Math.min(age, CONJURE_TICKS - 1));
    }

    /**
     * A click. From nothing it asks for a conjure (the caller starts it with {@link #start} once stamina
     * is paid); while conjuring it queues the throw; while hovering it throws; while throwing it queues
     * the next conjure.
     */
    public Event click() {
        switch (phase) {
            case NONE -> {
                return Event.CONJURE;
            }
            case CONJURE, POP -> throwQueued = true;
            case HOVER -> {
                start(Phase.THROW);
                return Event.THROW;
            }
            case THROW -> conjureQueued = true;
        }
        return Event.NOTHING;
    }

    /** One tick on. */
    public Event tick() {
        if (phase == Phase.NONE) {
            return Event.NOTHING;
        }
        age++;
        switch (phase) {
            case CONJURE -> {
                if (age >= CONJURE_TICKS) {
                    boolean queued = throwQueued;
                    start(Phase.POP);
                    throwQueued = queued;
                }
            }
            case POP -> {
                if (age >= POP_TICKS) {
                    boolean queued = throwQueued;
                    start(Phase.HOVER);
                    if (queued) {
                        start(Phase.THROW);
                        return Event.THROW;
                    }
                    return Event.POPPED;
                }
            }
            case HOVER -> {
                if (growing()) {
                    charge++;
                }
                age = Math.min(age, GROW_TICKS);               // held however long, the count stays small
            }
            case THROW -> {
                if (age == RELEASE_TICK) {
                    return Event.RELEASED;
                }
                if (age >= RELEASE_TICK + FOLLOW_TICKS) {
                    boolean next = conjureQueued;
                    start(Phase.NONE);
                    return next ? Event.CONJURE_NEXT : Event.NOTHING;
                }
            }
            default -> {
            }
        }
        return Event.NOTHING;
    }

    /** Ticks into the current phase, smooth between ticks. */
    public float time(float partialTick) {
        return age + partialTick;
    }

    /** 0..1 through the current phase (hovering stays at 0). */
    public float progress(float partialTick) {
        float length = switch (phase) {
            case CONJURE -> CONJURE_TICKS;
            case POP -> POP_TICKS;
            case THROW -> RELEASE_TICK + FOLLOW_TICKS;
            default -> 0;
        };
        return length <= 0 ? 0.0F : Math.min(1.0F, (age + partialTick) / length);
    }
}
