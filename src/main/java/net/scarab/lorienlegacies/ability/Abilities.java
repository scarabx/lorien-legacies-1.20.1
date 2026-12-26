package net.scarab.lorienlegacies.ability;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.flight.LegacyFlight;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.stamina.Stamina;

/**
 * Where the legacies are driven from: every player tick, every choice on the radial menu, every click
 * and every melee hit. Each legacy's own class does the work.
 */
public final class Abilities {
    private Abilities() {
    }

    /** Start of every player tick (PlayerMixin), on both sides; on a client only for its own player. */
    public static void tick(Player player) {
        if (player.level().isClientSide() && !player.isLocalPlayer()) {
            return;
        }
        LegacyData data = Legacies.data(player);
        if (!player.level().isClientSide()) {
            // blocks moved since the last tick: the server applied the client's moves in between
            data.speed = data.lastPos == null ? 0.0 : player.position().distanceTo(data.lastPos);
            data.lastPos = player.position();
        }
        LegacyFlight.tick(player);
        Accelix.tick(player, data.speed);
        if (player instanceof ServerPlayer serverPlayer) {
            Pondus.tick(serverPlayer, data);
            BodyLegacies.tick(serverPlayer, data);
            Lumen.tick(serverPlayer, data);
            Glacen.tick(serverPlayer, data);
            KineticDetonation.tick(serverPlayer);
            Telekinesis.tick(serverPlayer, data);
            Stamina.tick(serverPlayer);
        }
    }

    /**
     * The player chose an ability on the radial menu. Passives and switches flip on and off; a click
     * ability becomes the one for its mouse button (choosing it again puts it away); a one-shot
     * happens now.
     */
    public static void choose(ServerPlayer player, Ability ability) {
        LegacyData data = Legacies.data(player);
        if (!data.has(ability.legacy)) {
            return;
        }
        switch (ability.kind) {
            case PASSIVE, SWITCH -> data.setOn(ability, !data.isOn(ability));
            case LEFT_CLICK, RIGHT_CLICK -> {
                boolean wasChosen = data.isOn(ability);
                for (Ability other : Ability.values()) {
                    if (other.kind == ability.kind) {
                        data.setOn(other, false);
                    }
                }
                data.setOn(ability, !wasChosen);
            }
            case ONE_SHOT -> {
                if (Legacies.canUse(player) && ability == Ability.STURMA_WEATHER) {
                    Sturma.weather(player);
                }
            }
        }
    }

    /**
     * A fireball or icicles already on the hand are thrown even while exhausted: they were paid for (a grown ball can
     * run the bar dry). A new one still needs stamina (Lumen.conjure, Glacen.conjure).
     */
    private static boolean throwsHeldBall(ServerPlayer player, Ability ability) {
        LegacyData data = Legacies.data(player);
        boolean held = ability == Ability.LUMEN_PYROKINESIS ? data.fireball.active()
                : ability == Ability.GLACEN_CRYOKINESIS && data.icicles.active();
        return held && data.isOn(ability) && player.isAlive() && !player.isSpectator();
    }

    /** A left or right click: fires the ability chosen for that button. */
    public static void click(ServerPlayer player, boolean right) {
        Ability.Kind button = right ? Ability.Kind.RIGHT_CLICK : Ability.Kind.LEFT_CLICK;
        for (Ability ability : Ability.values()) {
            if (ability.kind == button && (Legacies.active(player, ability) || throwsHeldBall(player, ability))) {
                switch (ability) {
                    case LUMEN_PYROKINESIS -> Lumen.click(player, Legacies.data(player));
                    case GLACEN_CRYOKINESIS -> Glacen.click(player, Legacies.data(player));
                    case STURMA_LIGHTNING -> Sturma.lightning(player);
                    case TELEKINESIS_PUSH -> Telekinesis.push(player);
                    case TELEKINESIS_PULL -> Telekinesis.pull(player);
                    case TELEKINESIS_DEFLECT -> Telekinesis.deflect(player);
                    case TELETRAS_TELEPORT -> Teletras.teleport(player);
                    default -> {
                    }
                }
                return;
            }
        }
    }

    /**
     * Left and right click together (ClientInput): Pyrokinesis's Human Fireball on or off, or Cryokinesis's impale,
     * whichever is chosen for the left click.
     */
    public static void bothClick(ServerPlayer player) {
        LegacyData data = Legacies.data(player);
        if (data.isOn(Ability.LUMEN_PYROKINESIS)) {
            Lumen.ignite(player);
        } else if (data.isOn(Ability.GLACEN_CRYOKINESIS)) {
            Glacen.impale(player);
        }
    }

    /**
     * The player is about to hit {@code target} in melee (AttackEntityCallback). True when an ability's hit replaced
     * it (Cryokinesis's frost hit), so the game's own does nothing.
     */
    public static boolean onAttack(ServerPlayer player, LivingEntity target) {
        if (Glacen.onAttack(player, target)) {
            return true;
        }
        Lumen.onAttack(player, target);
        return false;
    }
}
