package net.scarab.lorienlegacies.legacy;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.scarab.lorienlegacies.LorienLegacies;
import org.jetbrains.annotations.Nullable;

/**
 * Every ability of every legacy: what the radial menu shows, what the packets name and what a
 * player's data switches on. The id is saved with the player, so it must never change.
 */
public enum Ability {
    // Passives: switched on when the legacy is gained; on the menu's inner circle, with the legacy's picture
    ACCELIX_SPEED("accelix.speed", Legacy.ACCELIX, Kind.PASSIVE),
    AVEX_FLIGHT("avex.flight", Legacy.AVEX, Kind.PASSIVE),
    NOXEN_SIGHT("noxen.sight", Legacy.NOXEN, Kind.PASSIVE),
    REGENERAS_HEALING("regeneras.healing", Legacy.REGENERAS, Kind.PASSIVE),
    SUBMARI_BREATHING("submari.breathing", Legacy.SUBMARI, Kind.PASSIVE),

    /**
     * Iceball, Icicles and Ice Hands as one (piece 22): frost covers the hand; a hit in reach encases the mob in ice, a
     * click further off forms icicles over the hand (up to 3) and throws them; left and right click together on a mob
     * impales it on spikes of ice from the ground.
     */
    GLACEN_CRYOKINESIS("glacen.cryokinesis", Legacy.GLACEN, Kind.LEFT_CLICK),
    GLACEN_FREEZE_WATER("glacen.freeze_water", Legacy.GLACEN, Kind.SWITCH),

    KINETIC_CHARGE("kinetic_detonation.charge", Legacy.KINETIC_DETONATION, Kind.SWITCH),

    /**
     * Fireball and Flaming Hands as one (piece 13): the hand burns; a hit in reach burns, a click further off throws a
     * fireball. Human Fireball is part of it too (piece 20): left and right click together.
     */
    LUMEN_PYROKINESIS("lumen.pyrokinesis", Legacy.LUMEN, Kind.LEFT_CLICK),

    NOVIS_INVISIBILITY("novis.invisibility", Legacy.NOVIS, Kind.SWITCH),

    PONDUS_SKIN("pondus.impenetrable_skin", Legacy.PONDUS, Kind.SWITCH),
    PONDUS_INTANGIBILITY("pondus.intangibility", Legacy.PONDUS, Kind.SWITCH),

    STURMA_LIGHTNING("sturma.lightning", Legacy.STURMA, Kind.LEFT_CLICK),
    STURMA_WEATHER("sturma.weather", Legacy.STURMA, Kind.ONE_SHOT),

    /**
     * Push, Pull, Move and Deflect as one (piece 23): a right click on a thing grabs it where it is; the mouse pushes
     * and pulls it, the scroll wheel lifts it; a right click again lets go. Sneak and right click raises Deflect's
     * guard.
     */
    TELEKINESIS_GRAB("telekinesis.grab", Legacy.TELEKINESIS, Kind.RIGHT_CLICK),

    TELETRAS_TELEPORT("teletras.teleport", Legacy.TELETRAS, Kind.RIGHT_CLICK);

    public enum Kind {
        /** Always working unless switched off; sits on the legacy's own diamond. Starts switched on. */
        PASSIVE,
        /** On or off; works by itself while on (some on every hit, some all the time). */
        SWITCH,
        /** Chosen for the left mouse button: fires on every left click. One at a time. */
        LEFT_CLICK,
        /** Chosen for the right mouse button: fires on every right click. One at a time. */
        RIGHT_CLICK,
        /** Happens once, the moment it is chosen. */
        ONE_SHOT
    }

    public final String id;
    public final Legacy legacy;
    public final Kind kind;

    Ability(String id, Legacy legacy, Kind kind) {
        this.id = id;
        this.legacy = legacy;
        this.kind = kind;
    }

    /** Its picture on the radial menu (drawn by tools/gen_icons.py; some are their legacy's, see SHARED there). */
    public ResourceLocation icon() {
        return new ResourceLocation(LorienLegacies.MOD_ID, "textures/gui/icons/" + id + ".png");
    }

    public boolean isPassive() {
        return kind == Kind.PASSIVE;
    }

    /**
     * Costs no stamina, so it keeps working while exhausted: Noxen's Night Vision and Submari's Water
     * Breathing (the user, 4 Dec 2026: they "should use no stamina and also be unaffected when other
     * abilities zero your stamina").
     */
    public boolean free() {
        return this == NOXEN_SIGHT || this == SUBMARI_BREATHING;
    }

    /** Click abilities exclude each other within their button: choosing one drops the other. */
    public boolean isClick() {
        return kind == Kind.LEFT_CLICK || kind == Kind.RIGHT_CLICK;
    }

    public Component displayName() {
        return Component.translatable("ability.lorienlegacies." + id);
    }

    /** One short line for the radial menu: what it does and what it costs. */
    public Component description() {
        return Component.translatable("ability.lorienlegacies." + id + ".desc");
    }

    @Nullable
    public static Ability byId(String id) {
        for (Ability ability : values()) {
            if (ability.id.equals(id)) {
                return ability;
            }
        }
        return null;
    }
}
