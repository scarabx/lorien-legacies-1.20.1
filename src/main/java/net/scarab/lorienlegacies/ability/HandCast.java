package net.scarab.lorienlegacies.ability;

/**
 * Something cast on the hand and thrown from it: Lumen's fireball (piece 5) and Glacen's icicles (piece 22). A click
 * conjures it (it forms on the hand, then lifts off and hovers just above it), held it grows for {@link #growTicks},
 * its growth paid for as it grows, and the next click throws it (the hand rises and comes back, then drives forward
 * until it is flat, and what it holds leaves).
 * <p>
 * The same steps run on the server, which spends the stamina and throws, and on every client, which draws the hand
 * and what is on it. Each side ticks its own copy, so they stay in step with a packet only when something starts.
 * All times are in ticks (20 a second), chosen for playtesting: very fast, but slow enough to see.
 */
public class HandCast {
    /** It forms on the hand. */
    public static final int CONJURE_TICKS = 8;
    /** It lifts off the hand. */
    public static final int POP_TICKS = 4;
    /** The hand rises and comes back towards you. */
    public static final int WINDUP_TICKS = 3;
    /** The hand drives forward until it is almost flat; what it holds leaves at the end. */
    public static final int THRUST_TICKS = 3;
    /** The arm settles after the throw. */
    public static final int FOLLOW_TICKS = 5;
    /** Tick of the throw at which it leaves the hand. */
    public static final int RELEASE_TICK = WINDUP_TICKS + THRUST_TICKS;
    /**
     * The hand's covering (Pyrokinesis's burning hand, piece 13; Cryokinesis's frost, piece 22) stops at this tick of
     * the conjure: it covers the whole hand, the moment before it draws together into what forms.
     */
    public static final int HANDS_HOLD_TICKS = 6;

    /** Held over the hand, it grows for this long, then stays as it is. */
    private final int growTicks;

    protected HandCast(int growTicks) {
        this.growTicks = growTicks;
    }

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
    /** How long it has grown on the hand (ticks, at most growTicks), kept through its throw. */
    private int charge;
    /** It stopped growing: the stamina ran out (the server says so; it stays as it is). */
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

    /** How long it has grown (ticks, at most growTicks): while it hovers, and through its throw. */
    public int charge() {
        return phase == Phase.HOVER || phase == Phase.THROW ? charge : 0;
    }

    public boolean stalled() {
        return stalled;
    }

    /** It grows on next tick (and that growth must be paid for). */
    public boolean growing() {
        return phase == Phase.HOVER && !stalled && charge < growTicks;
    }

    /** No stamina for more: it stops growing and stays as it is. */
    public void stall() {
        stalled = true;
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

    /** True while it is on the hand (forming, hovering, or in the hand during the throw). */
    public boolean holdsBall() {
        return phase == Phase.POP || phase == Phase.HOVER || (phase == Phase.THROW && age < RELEASE_TICK);
    }

    public void start(Phase next) {
        charge = next == Phase.THROW ? charge() : 0;          // a throw keeps what it grew to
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
     * Starts the conjure {@code age} ticks in: the hand's covering is already that far over it (the burning hand, the
     * frost hand), so the conjure carries on from there.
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
                age = Math.min(age, growTicks);               // held however long, the count stays small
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
