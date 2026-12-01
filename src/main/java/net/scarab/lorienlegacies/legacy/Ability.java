package net.scarab.lorienlegacies.legacy;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * Every ability of every legacy: what the radial menu shows, what the packets name and what a
 * player's data switches on. The id is saved with the player, so it must never change.
 */
public enum Ability {
    // Passives: the legacy's own diamond on the inner ring, switched on when the legacy is gained
    ACCELIX_SPEED("accelix.speed", Legacy.ACCELIX, Kind.PASSIVE, Items.SUGAR),
    AVEX_FLIGHT("avex.flight", Legacy.AVEX, Kind.PASSIVE, Items.FEATHER),
    NOXEN_SIGHT("noxen.sight", Legacy.NOXEN, Kind.PASSIVE, Items.GOLDEN_CARROT),
    REGENERAS_HEALING("regeneras.healing", Legacy.REGENERAS, Kind.PASSIVE, Items.GHAST_TEAR),
    SUBMARI_BREATHING("submari.breathing", Legacy.SUBMARI, Kind.PASSIVE, Items.NAUTILUS_SHELL),

    GLACEN_ICEBALL("glacen.iceball", Legacy.GLACEN, Kind.LEFT_CLICK, Items.SNOWBALL),
    GLACEN_ICICLES("glacen.icicles", Legacy.GLACEN, Kind.SWITCH, Items.POINTED_DRIPSTONE),
    GLACEN_ICE_HANDS("glacen.ice_hands", Legacy.GLACEN, Kind.SWITCH, Items.POWDER_SNOW_BUCKET),
    GLACEN_FREEZE_WATER("glacen.freeze_water", Legacy.GLACEN, Kind.SWITCH, Items.ICE),

    KINETIC_CHARGE("kinetic_detonation.charge", Legacy.KINETIC_DETONATION, Kind.SWITCH, Items.GUNPOWDER),

    LUMEN_FIREBALL("lumen.fireball", Legacy.LUMEN, Kind.LEFT_CLICK, Items.FIRE_CHARGE),
    LUMEN_FLAMING_HANDS("lumen.flaming_hands", Legacy.LUMEN, Kind.SWITCH, Items.BLAZE_ROD),
    LUMEN_HUMAN_FIREBALL("lumen.human_fireball", Legacy.LUMEN, Kind.SWITCH, Items.MAGMA_CREAM),

    NOVIS_INVISIBILITY("novis.invisibility", Legacy.NOVIS, Kind.SWITCH, Items.GLASS),

    PONDUS_SKIN("pondus.impenetrable_skin", Legacy.PONDUS, Kind.SWITCH, Items.NETHERITE_CHESTPLATE),
    PONDUS_INTANGIBILITY("pondus.intangibility", Legacy.PONDUS, Kind.SWITCH, Items.PHANTOM_MEMBRANE),

    STURMA_LIGHTNING("sturma.lightning", Legacy.STURMA, Kind.LEFT_CLICK, Items.TRIDENT),
    STURMA_WEATHER("sturma.weather", Legacy.STURMA, Kind.ONE_SHOT, Items.WATER_BUCKET),

    TELEKINESIS_PUSH("telekinesis.push", Legacy.TELEKINESIS, Kind.RIGHT_CLICK, Items.PISTON),
    TELEKINESIS_PULL("telekinesis.pull", Legacy.TELEKINESIS, Kind.RIGHT_CLICK, Items.STICKY_PISTON),
    TELEKINESIS_MOVE("telekinesis.move", Legacy.TELEKINESIS, Kind.SWITCH, Items.LEAD),
    TELEKINESIS_DEFLECT("telekinesis.deflect", Legacy.TELEKINESIS, Kind.RIGHT_CLICK, Items.SHIELD),

    TELETRAS_TELEPORT("teletras.teleport", Legacy.TELETRAS, Kind.RIGHT_CLICK, Items.ENDER_PEARL);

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
    public final Item icon;

    Ability(String id, Legacy legacy, Kind kind, Item icon) {
        this.id = id;
        this.legacy = legacy;
        this.kind = kind;
        this.icon = icon;
    }

    public boolean isPassive() {
        return kind == Kind.PASSIVE;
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
