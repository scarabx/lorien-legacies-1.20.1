package net.scarab.lorienlegacies.data;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;

/** The questions every ability asks, answered in one place. Works on both sides. */
public final class Legacies {
    private Legacies() {
    }

    public static LegacyData data(Player player) {
        return ((LegacyHolder) player).lorienlegacies$data();
    }

    public static boolean has(Player player, Legacy legacy) {
        return data(player).has(legacy);
    }

    /**
     * The one gate: legacies work only for a living player who is not a spectator and not exhausted.
     * (Inhibitors join this gate when they are rebuilt.)
     */
    public static boolean canUse(Player player) {
        return present(player) && !data(player).exhausted();
    }

    /** Alive and not a spectator: all a free ability (Ability.free) needs, exhausted or not. */
    private static boolean present(Player player) {
        return player.isAlive() && !player.isSpectator();
    }

    /** The ability is switched on (or chosen) and can work right now. */
    public static boolean active(Player player, Ability ability) {
        return data(player).isOn(ability) && (ability.free() ? present(player) : canUse(player));
    }

    /** {@link #active} for any entity: false for everything that is not a player. */
    public static boolean active(Entity entity, Ability ability) {
        return entity instanceof Player player && active(player, ability);
    }
}
