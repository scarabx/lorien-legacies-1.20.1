package net.scarab.lorienlegacies.stamina;

/**
 * Every stamina number in one place. These are STARTING values chosen for playtesting (REBORN_PLAN.md,
 * piece 1): the rule is that stamina only drains while a legacy is actually working, and the more
 * physically demanding the thing is, the more it costs. "Per tick" is 1/20 of a second; the bar holds
 * {@link #MAX}.
 */
public final class StaminaRules {
    private StaminaRules() {
    }

    // ---------------------------------------------------------------- the bar
    public static final float MAX = 100.0F;
    /** Ticks without any drain before stamina starts coming back. */
    public static final int REGEN_DELAY_TICKS = 30;
    /** Stamina regained per tick once regaining (5 a second: empty to full in 20 s). */
    public static final float REGEN_PER_TICK = 0.25F;
    /** Regaining is this much slower while badly hurt or hungry. */
    public static final float REGEN_TIRED_FACTOR = 0.5F;
    /** Badly hurt: at or below this share of max health. */
    public static final float HURT_HEALTH_SHARE = 0.3F;
    /** Hungry: at or below this food level (vanilla stops sprinting at 6). */
    public static final int HUNGRY_FOOD_LEVEL = 6;
    /**
     * At zero you are exhausted: every ability pauses, still chosen, until the bar is full again (the user, 28 Dec 2026:
     * "make it turn on when stamina is full again", so a draining ability cannot come back and empty it at once).
     * Before, legacies came back at 20.
     */
    public static final float RECOVER_AT = MAX;

    // ---------------------------------------------------------------- movement
    /** Avex flight, per tick: a base for holding yourself up, plus more the faster you fly. */
    public static final float AVEX_BASE_PER_TICK = 0.03F;           // hovering: about 2.8 minutes
    public static final float AVEX_PER_SPEED = 0.055F;              // superman (1.5 blocks a tick): about 45 s
    /** Accelix superspeed while sprinting, per tick. */
    public static final float ACCELIX_BASE_PER_TICK = 0.02F;
    public static final float ACCELIX_PER_SPEED = 0.06F;            // full sprint: about 100 s
    /** Teletras: a base per jump plus more per block travelled. */
    public static final float TELEPORT_BASE = 4.0F;
    public static final float TELEPORT_PER_BLOCK = 0.6F;            // 10 blocks: 10

    // ---------------------------------------------------------------- body
    /** Impenetrable Skin while on, per tick, plus a share of every hit it stops. */
    public static final float SKIN_PER_TICK = 0.04F;                // about 2 minutes
    public static final float SKIN_PER_DAMAGE_BLOCKED = 0.5F;
    /** Intangibility while on, per tick; pushing through solid blocks costs this much more. */
    public static final float INTANGIBLE_PER_TICK = 0.05F;          // about 100 s in the open
    public static final float INTANGIBLE_IN_BLOCKS_FACTOR = 2.0F;   // about 50 s inside blocks
    /** Novis invisibility standing still, per tick: slow (the user, 4 Dec 2026; was 0.02): about 10 minutes. */
    public static final float NOVIS_STILL_PER_TICK = 0.008F;
    /** Novis while moving (faster than this many blocks a tick), per tick: unchanged since piece 1, a base plus more the faster you go. */
    public static final double NOVIS_MOVING_SPEED = 0.02;
    public static final float NOVIS_MOVING_PER_TICK = 0.02F;
    public static final float NOVIS_PER_SPEED = 0.05F;
    /** Regeneras: stamina per half heart healed. */
    public static final float REGENERAS_PER_HEALTH = 1.5F;
    // Submari's water breathing and Noxen's night vision cost nothing (the user, 4 Dec 2026).

    // ---------------------------------------------------------------- fire, ice, storm
    /** A fireball's conjure (the user, 4 Dec 2026: twice what it was, 6). */
    public static final float FIREBALL = 12.0F;
    /** Growing it on the hand to full size costs this much more, paid as it grows: 36 in all full grown. */
    public static final float FIREBALL_FULL_GROWTH = 24.0F;
    /** Cryokinesis (piece 22): each icicle formed over the hand, Iceball's price. */
    public static final float ICICLE = 6.0F;
    /**
     * Pyrokinesis: a hit with the burning hand (piece 13; Flaming Hands was 2 a hit, then 2.4/s while lit). A
     * fireball's price, as it does what a fireball does; nothing while the hand simply burns.
     */
    public static final float BURNING_HIT = 12.0F;
    /** Pyrokinesis: the burning hand smelts an ore (piece 25; the user: "make it heavy on stamina"), a quarter of the bar. */
    public static final float SMELT_ORE = 25.0F;
    /** Cryokinesis: a hit with the frost hand encases the mob in ice (piece 22), a burning hit's price. */
    public static final float FROST_HIT = 12.0F;
    /** Cryokinesis: left and right click together impales the mob looked at on spikes of ice (piece 22). */
    public static final float IMPALE = 18.0F;
    /** Human Fireball, per tick (about 40 s of burning). */
    public static final float HUMAN_FIREBALL_PER_TICK = 0.12F;
    /** Freeze Water: a little while on, plus per block frozen. */
    public static final float FREEZE_WATER_PER_TICK = 0.01F;
    public static final float FREEZE_WATER_PER_BLOCK = 0.5F;
    public static final float LIGHTNING = 12.0F;
    public static final float WEATHER = 30.0F;
    /** Kinetic Detonation: charging one block in your hand. */
    public static final float KINETIC_CHARGE = 8.0F;

    // ---------------------------------------------------------------- telekinesis
    /**
     * Telekinesis's Grab (piece 23), held: about 2 minutes on a full bar (the user, 26 Dec 2026; it was 4). The Wither,
     * the Warden and the Ender Dragon cost more by their size (Telekinesis.cost).
     */
    public static final float GRAB_PER_TICK = 0.04F;
    /** Raising Deflect's guard (piece 23); what it stops costs nothing. */
    public static final float DEFLECT = 4.0F;
}
