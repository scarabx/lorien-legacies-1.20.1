package net.scarab.lorienlegacies.data;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.ability.FireballCast;
import net.scarab.lorienlegacies.ability.IcicleCast;
import net.scarab.lorienlegacies.ability.Telekinesis;
import net.scarab.lorienlegacies.flight.LegacyFlight;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;
import net.scarab.lorienlegacies.stamina.StaminaRules;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * One player's legacies: which they have, which abilities are switched on or chosen, and their
 * stamina. This replaces every status effect the old mod used (REBORN_PLAN.md, "Player data").
 *
 * <p>Saved inside the player's own save data under {@link #KEY}, by name: each legacy and ability is
 * saved as its string id. Ids the running build does not know are KEPT as they are and simply do
 * nothing, so a development build that lacks a legacy for a while does not erase it from a world.
 *
 * <p>The server owns it. The client gets a copy (SyncPacket, StaminaPacket) on the client's own player,
 * so shared code (flight, movement) reads the same thing on both sides.
 */
public final class LegacyData {
    public static final String KEY = "lorienlegacies";
    /** Shape of the saved record; raise it and convert in {@link #load} if the shape ever changes. */
    public static final int FORMAT = 1;
    /** A time long before any game time: "never" for the bestowal clocks. */
    public static final long NEVER = Long.MIN_VALUE / 2;

    // ------------------------------------------------------------------ saved
    private final Set<String> legacies = new LinkedHashSet<>();
    private final Set<String> on = new LinkedHashSet<>();
    private float stamina = StaminaRules.MAX;
    private boolean exhausted;
    /** Bestowal (piece 12): close calls since the last new legacy that gave nothing. */
    private int closeCallMisses;
    /** Bestowal (piece 16): game time of the last try for each legacy, rolled or not (a legacy's own 30 second wait). */
    private final Map<String, Long> lastTries = new HashMap<>();
    /** Bestowal: the one roll for Ximic at the cap has been made (26 Dec 2026: one 1% chance, never another). */
    private int ximicRolls;
    /** Ximic: sightings of each legacy not learned yet, and when the last one counted. */
    private final Map<String, Integer> sightings = new HashMap<>();
    private final Map<String, Long> lastSightings = new HashMap<>();

    // ------------------------------------------------------------------ runtime only (never saved)
    /** Something the client must hear about changed (legacies, switches, exhaustion). */
    public boolean dirty;
    /** Stamina last sent to the client, to send only real changes. */
    public float sentStamina = -1.0F;
    /** Player tick of the last drain (regaining waits after it). */
    public int lastDrainTick = -1000;
    /** When overexertion last let the screen shake (not saved): at most once in {@code Stamina.SHAKE_GAP}, half a second. */
    public int lastOverexertShake = -1000;
    /** What Telekinesis holds (piece 23), server side; null when nothing. */
    @Nullable
    public Telekinesis.Hold hold;
    /** Deflect's guard (piece 23), in game ticks: up until, every hit stopped until (after a first one), not again until. */
    public long guardUntil, momentUntil, recoverUntil;
    /** Novis made the player invisible and must undo it. */
    public boolean novisApplied;
    /** Human Fireball set the player alight and must put it out. */
    public boolean humanFireballBurning;
    /**
     * Human Fireball is wanted on (piece 20: Pyrokinesis's left and right click together, again to put it out). Saved:
     * it is still lit when you leave and come back to the world (the user, 25 Dec 2026); it goes out when Pyrokinesis
     * is put away, when stamina runs out, and when you die. On a client, for every player it draws
     * (Packets.BodyFire), it is the whole body burning.
     */
    public boolean humanFireball;
    /** Human Fireball (server): the block you stood in last tick; fire springs up there when you leave it. */
    public BlockPos humanFireballFeet;
    /** Pyrokinesis and Cryokinesis (server): the player tick a fireball's or icicle's conjure started, and the stamina it cost (a both-click takes it back). */
    public int conjuredAt = -1000;
    public float conjureCost;
    /** Position at the end of the previous server tick, for speed-based costs. */
    public Vec3 lastPos;
    /** Blocks moved since the previous server tick. */
    public double speed;
    /** Flight bookkeeping (LegacyFlight). */
    public final LegacyFlight.State flight = new LegacyFlight.State();
    /** Pyrokinesis: the hand burns now (both sides; on a client for every player it draws, from Packets.Hands). */
    public boolean burningHand;
    /** Pyrokinesis (server): ticks the hand's fire has grown, up to FireballCast.HANDS_HOLD_TICKS; 0 while a fireball has the hand. */
    public int burningHandAge;
    /** Lumen's fireball in the hand (both sides; on a client for every player it draws). */
    public final FireballCast fireball = new FireballCast();
    /** Cryokinesis: frost covers the hand now (both sides; on a client for every player it draws, from Packets.Frost). */
    public boolean frostHand;
    /** Glacen's icicles in the hand (both sides; on a client for every player it draws). */
    public final IcicleCast icicles = new IcicleCast();
    /** Bestowal: this fall has had its close call already. */
    public boolean fallRolled;
    /** Bestowal: player tick of the last sprint (running for your life lasts a second after it). */
    public int lastSprintTick = -1000;

    // ------------------------------------------------------------------ legacies

    public boolean has(Legacy legacy) {
        return legacies.contains(legacy.id);
    }

    public boolean hasAny() {
        return !legacies.isEmpty();
    }

    /** Ids as saved, including ones this build does not know. */
    public Set<String> legacyIds() {
        return Collections.unmodifiableSet(legacies);
    }

    public Set<String> onIds() {
        return Collections.unmodifiableSet(on);
    }

    /** Gives the legacy; its passives start switched on. Returns false if the player had it already. */
    public boolean add(Legacy legacy) {
        if (!legacies.add(legacy.id)) {
            return false;
        }
        for (Ability ability : legacy.abilities()) {
            if (ability.isPassive()) {
                on.add(ability.id);
            }
        }
        dirty = true;
        return true;
    }

    /** Takes the legacy and switches its abilities off. Returns false if the player did not have it. */
    public boolean remove(Legacy legacy) {
        if (!legacies.remove(legacy.id)) {
            return false;
        }
        for (Ability ability : legacy.abilities()) {
            on.remove(ability.id);
        }
        dirty = true;
        return true;
    }

    /** Keeps an id this build may not know (tests and development worlds). */
    public void addRawLegacyId(String id) {
        legacies.add(id);
        dirty = true;
    }

    // ------------------------------------------------------------------ switches

    /** Switched on (switches and passives) or chosen (click abilities). Says nothing about whether it can work now. */
    public boolean isOn(Ability ability) {
        return on.contains(ability.id) && has(ability.legacy);
    }

    public void setOn(Ability ability, boolean value) {
        boolean changed = value ? on.add(ability.id) : on.remove(ability.id);
        if (changed) {
            dirty = true;
        }
    }

    // ------------------------------------------------------------------ stamina

    public float stamina() {
        return stamina;
    }

    public boolean exhausted() {
        return exhausted;
    }

    public void setStamina(float value) {
        stamina = Math.max(0.0F, Math.min(StaminaRules.MAX, value));
    }

    public void setExhausted(boolean value) {
        if (exhausted != value) {
            exhausted = value;
            dirty = true;
        }
    }

    // ------------------------------------------------------------------ bestowal (piece 12)

    public int closeCallMisses() {
        return closeCallMisses;
    }

    public void setCloseCallMisses(int value) {
        closeCallMisses = Math.max(0, value);
    }

    /** When this legacy was last tried for by a close call ({@link #NEVER} if never). */
    public long lastTry(Legacy legacy) {
        return lastTries.getOrDefault(legacy.id, NEVER);
    }

    public void setLastTry(Legacy legacy, long time) {
        lastTries.put(legacy.id, time);
    }

    /** How many of Ximic's rolls are used (each close call that fits a danger at the cap, at most one a minute). */
    public int ximicRolls() {
        return ximicRolls;
    }

    public void setXimicRolls(int rolls) {
        ximicRolls = Math.max(0, rolls);
    }

    /** Forgets every legacy's wait (tests, and the op command). */
    public void clearTries() {
        lastTries.clear();
    }

    public int sightings(Legacy legacy) {
        return sightings.getOrDefault(legacy.id, 0);
    }

    public long lastSighting(Legacy legacy) {
        return lastSightings.getOrDefault(legacy.id, NEVER);
    }

    /** Counts a sighting at {@code time}; returns the legacy's sightings so far. */
    public int sight(Legacy legacy, long time) {
        lastSightings.put(legacy.id, time);
        return sightings.merge(legacy.id, 1, Integer::sum);
    }

    public void setLastSighting(Legacy legacy, long time) {
        lastSightings.put(legacy.id, time);
    }

    public void forgetSightings(Legacy legacy) {
        sightings.remove(legacy.id);
        lastSightings.remove(legacy.id);
    }

    // ------------------------------------------------------------------ saving and syncing

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("format", FORMAT);
        tag.put("legacies", list(legacies));
        tag.put("on", list(on));
        tag.putFloat("stamina", stamina);
        tag.putBoolean("exhausted", exhausted);
        tag.putBoolean("humanFireball", humanFireball);
        tag.putInt("closeCallMisses", closeCallMisses);
        tag.putInt("ximicRolls", ximicRolls);
        CompoundTag tries = new CompoundTag();
        lastTries.forEach(tries::putLong);
        tag.put("lastTries", tries);
        CompoundTag seen = new CompoundTag();
        sightings.forEach(seen::putInt);
        tag.put("sightings", seen);
        CompoundTag seenAt = new CompoundTag();
        lastSightings.forEach(seenAt::putLong);
        tag.put("lastSightings", seenAt);
        return tag;
    }

    public void load(CompoundTag tag) {
        // format 1 is the only shape so far; a later format converts older tags here
        legacies.clear();
        on.clear();
        ListTag legacyList = tag.getList("legacies", Tag.TAG_STRING);
        for (int i = 0; i < legacyList.size(); i++) {
            legacies.add(legacyList.getString(i));
        }
        ListTag onList = tag.getList("on", Tag.TAG_STRING);
        for (int i = 0; i < onList.size(); i++) {
            on.add(onList.getString(i));
        }
        // Fireball and Flaming Hands became one, Pyrokinesis (23 Dec 2026): Fireball chosen is Pyrokinesis chosen
        if (on.remove("lumen.fireball")) {
            on.add(Ability.LUMEN_PYROKINESIS.id);
        }
        on.remove("lumen.flaming_hands");
        // Human Fireball became part of Pyrokinesis (piece 20, 25 Dec 2026): left and right click together
        on.remove("lumen.human_fireball");
        // Iceball, Icicles and Ice Hands became one, Cryokinesis (piece 22, 26 Dec 2026): Iceball chosen is Cryokinesis chosen
        if (on.remove("glacen.iceball")) {
            on.add(Ability.GLACEN_CRYOKINESIS.id);
        }
        on.remove("glacen.icicles");
        on.remove("glacen.ice_hands");
        // Push, Pull, Move and Deflect became one, Grab (piece 23, 26 Dec 2026): any of the click ones chosen is Grab chosen
        boolean telekinesis = on.remove("telekinesis.push") | on.remove("telekinesis.pull") | on.remove("telekinesis.deflect");
        on.remove("telekinesis.move");
        if (telekinesis) {
            on.add(Ability.TELEKINESIS_GRAB.id);
        }
        stamina = tag.contains("stamina", Tag.TAG_FLOAT) ? tag.getFloat("stamina") : StaminaRules.MAX;
        exhausted = tag.getBoolean("exhausted");
        humanFireball = tag.getBoolean("humanFireball");   // added 25 Dec 2026 to format 1: none before is off
        // bestowal (added 23 Dec 2026 to format 1: a tag without them simply has none yet)
        closeCallMisses = tag.getInt("closeCallMisses");
        // Ximic's rolls (27 Dec 2026, 5 of them); a save from 26 Dec had one roll, "ximicRolled": used is 1 of the 5
        ximicRolls = tag.contains("ximicRolls") ? tag.getInt("ximicRolls") : tag.getBoolean("ximicRolled") ? 1 : 0;
        // piece 16 (24 Dec 2026): one wait for each legacy; the one shared "lastCloseCall" before it is simply dropped
        lastTries.clear();
        CompoundTag tries = tag.getCompound("lastTries");
        for (String id : tries.getAllKeys()) {
            lastTries.put(id, tries.getLong(id));
        }
        sightings.clear();
        lastSightings.clear();
        CompoundTag seen = tag.getCompound("sightings");
        for (String id : seen.getAllKeys()) {
            sightings.put(id, seen.getInt(id));
        }
        CompoundTag seenAt = tag.getCompound("lastSightings");
        for (String id : seenAt.getAllKeys()) {
            lastSightings.put(id, seenAt.getLong(id));
        }
        dirty = true;
    }

    /**
     * Takes over an old player object's data: on respawn ({@code alive} false) and when coming back
     * from the End ({@code alive} true), vanilla makes a new player. A fresh body after death starts
     * with a full bar.
     */
    public void copyFrom(LegacyData other, boolean alive) {
        load(other.save());
        if (!alive) {
            stamina = StaminaRules.MAX;
            exhausted = false;
            humanFireball = false;                            // a fresh body after death is not alight
        }
        sentStamina = -1.0F;
    }

    private static ListTag list(Set<String> ids) {
        ListTag list = new ListTag();
        for (String id : ids) {
            list.add(StringTag.valueOf(id));
        }
        return list;
    }
}
