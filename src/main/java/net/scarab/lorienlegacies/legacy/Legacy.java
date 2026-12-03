package net.scarab.lorienlegacies.legacy;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.scarab.lorienlegacies.LorienLegacies;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Every legacy the mod knows. The id is what a player's data saves, so it must never change once
 * players have it; the order here is the order around the radial menu.
 */
public enum Legacy {
    ACCELIX("accelix", 0xFFD447),
    AVEX("avex", 0x9FDCFF),
    GLACEN("glacen", 0x7FD4FF),
    KINETIC_DETONATION("kinetic_detonation", 0xFF6A3D),
    LUMEN("lumen", 0xFF9A2E),
    NOVIS("novis", 0xDCE8F2),
    NOXEN("noxen", 0x7BE37A),
    PONDUS("pondus", 0xA98BFF),
    REGENERAS("regeneras", 0xFF7FA8),
    STURMA("sturma", 0xF4EE7C),
    SUBMARI("submari", 0x3FB2E0),
    TELEKINESIS("telekinesis", 0xC77BE8),
    TELETRAS("teletras", 0x9B5CF0),
    XIMIC("ximic", 0xFFFFFF);

    public final String id;
    /** The legacy's colour on the radial menu (RGB). */
    public final int color;
    private List<Ability> abilities;

    Legacy(String id, int color) {
        this.id = id;
        this.color = color;
    }

    /** Its picture on the radial menu (drawn by tools/gen_icons.py). */
    public ResourceLocation icon() {
        return new ResourceLocation(LorienLegacies.MOD_ID, "textures/gui/icons/" + id + ".png");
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
