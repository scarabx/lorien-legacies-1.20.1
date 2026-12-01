package net.scarab.lorienlegacies.legacy;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Every legacy the mod knows. The id is what a player's data saves, so it must never change once
 * players have it; the order here is the order around the radial menu.
 */
public enum Legacy {
    ACCELIX("accelix", 0xFFD447, Items.SUGAR),
    AVEX("avex", 0x9FDCFF, Items.FEATHER),
    GLACEN("glacen", 0x7FD4FF, Items.BLUE_ICE),
    KINETIC_DETONATION("kinetic_detonation", 0xFF6A3D, Items.TNT),
    LUMEN("lumen", 0xFF9A2E, Items.BLAZE_POWDER),
    NOVIS("novis", 0xDCE8F2, Items.FERMENTED_SPIDER_EYE),
    NOXEN("noxen", 0x7BE37A, Items.GOLDEN_CARROT),
    PONDUS("pondus", 0xA98BFF, Items.OBSIDIAN),
    REGENERAS("regeneras", 0xFF7FA8, Items.GHAST_TEAR),
    STURMA("sturma", 0xF4EE7C, Items.LIGHTNING_ROD),
    SUBMARI("submari", 0x3FB2E0, Items.NAUTILUS_SHELL),
    TELEKINESIS("telekinesis", 0xC77BE8, Items.ENDER_EYE),
    TELETRAS("teletras", 0x9B5CF0, Items.CHORUS_FRUIT),
    XIMIC("ximic", 0xFFFFFF, Items.NETHER_STAR);

    public final String id;
    /** The legacy's colour on the radial menu (RGB). */
    public final int color;
    public final Item icon;
    private List<Ability> abilities;

    Legacy(String id, int color, Item icon) {
        this.id = id;
        this.color = color;
        this.icon = icon;
    }

    public Component displayName() {
        return Component.translatable("legacy.lorienlegacies." + id);
    }

    /** This legacy's abilities, in menu order. */
    public List<Ability> abilities() {
        if (abilities == null) {
            List<Ability> list = new ArrayList<>();
            for (Ability ability : Ability.values()) {
                if (ability.legacy == this) {
                    list.add(ability);
                }
            }
            abilities = Collections.unmodifiableList(list);
        }
        return abilities;
    }

    @Nullable
    public static Legacy byId(String id) {
        for (Legacy legacy : values()) {
            if (legacy.id.equals(id)) {
                return legacy;
            }
        }
        return null;
    }
}
