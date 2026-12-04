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

    /** Takes the server's word for where the cast stands (Packets.Cast). */
    public void set(Phase phase, int age, boolean throwQueued, boolean conjureQueued) {
        this.phase = phase;
        this.age = age;
        this.throwQueued = throwQueued;
        this.conjureQueued = conjureQueued;
    }

    public boolean active() {
        return phase != Phase.NONE;
    }

    /** True while there is a ball (forming, hovering, or in the hand during the throw). */
    public boolean holdsBall() {
        return phase == Phase.POP || phase == Phase.HOVER || (phase == Phase.THROW && age < RELEASE_TICK);
    }

    public void start(Phase next) {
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
