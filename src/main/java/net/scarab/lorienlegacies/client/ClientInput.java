package net.scarab.lorienlegacies.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.ability.Pondus;
import net.scarab.lorienlegacies.client.radial.RadialMenu;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.flight.LegacyFlight;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.network.Packets;

/** The player's own clicks and keys that drive legacies, read at the end of every client tick. */
public final class ClientInput {
    /** Intangibility without Avex: W pushes you the way you look, through blocks. */
    private static final double INTANGIBLE_PUSH = 0.05;
    private static final double INTANGIBLE_MAX_SPEED = 1.5;

    private static boolean wasAttacking;
    private static boolean wasUsing;

    private ClientInput() {
    }

    public static void tick(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null) {
            return;
        }
        boolean attacking = mc.options.keyAttack.isDown();
        boolean using = mc.options.keyUse.isDown();
        boolean free = mc.screen == null && !RadialMenu.isOpen();
        if (free && attacking && !wasAttacking && chosen(player, Ability.Kind.LEFT_CLICK) && !burningHandHit(mc, player)) {
            ClientPlayNetworking.send(new Packets.Click(false));
        }
        if (free && using && !wasUsing && chosen(player, Ability.Kind.RIGHT_CLICK)) {
            ClientPlayNetworking.send(new Packets.Click(true));
        }
        wasAttacking = attacking;
        wasUsing = using;

        if (Pondus.intangible(player) && !LegacyFlight.canAvex(player) && mc.options.keyUp.isDown()) {
            Vec3 velocity = player.getDeltaMovement().add(player.getViewVector(1.0F).scale(INTANGIBLE_PUSH));
            if (velocity.length() > INTANGIBLE_MAX_SPEED) {
                velocity = velocity.normalize().scale(INTANGIBLE_MAX_SPEED);
            }
            player.setDeltaMovement(velocity);
        }
    }

    /**
     * Flaming Hands lit and Fireball chosen, the hand covered in flames (no ball on it), and the crosshair on a mob
     * in the hand's reach: the click is the burning hand's hit, not a fireball (piece 13). Further off it is the
     * fireball's, which carries on from the hand's fire.
     */
    private static boolean burningHandHit(Minecraft mc, LocalPlayer player) {
        LegacyData data = Legacies.data(player);
        return data.flamingHandsLit && data.isOn(Ability.LUMEN_FIREBALL) && !data.fireball.active()
                && mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.ENTITY;
    }

    private static boolean chosen(LocalPlayer player, Ability.Kind button) {
        for (Ability ability : Ability.values()) {
            if (ability.kind == button && Legacies.data(player).isOn(ability)) {
                return true;
            }
        }
        return false;
    }
}
