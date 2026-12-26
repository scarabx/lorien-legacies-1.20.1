package net.scarab.lorienlegacies.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.ability.Lumen;
import net.scarab.lorienlegacies.ability.Pondus;
import net.scarab.lorienlegacies.client.radial.RadialMenu;
import net.scarab.lorienlegacies.client.telekinesis.ClientTelekinesis;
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
    /** Client ticks since the last left and right press that is not yet part of a both-click (large: none). */
    private static int sinceLeft = 1000;
    private static int sinceRight = 1000;
    /** A right click for the chosen right-click ability, held back while a left click could still join it. */
    private static boolean rightHeld;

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
        boolean pressedLeft = free && attacking && !wasAttacking;
        boolean pressedRight = free && using && !wasUsing;
        wasAttacking = attacking;
        wasUsing = using;
        sinceLeft++;
        sinceRight++;

        // Pyrokinesis and Cryokinesis: left and right click together (within BOTH_CLICK_TICKS, either first) is Human
        // Fireball (piece 20) or the impale (piece 22). A left click goes at once (a fireball or icicle it began is taken
        // back by the server); a right click for the chosen right-click ability waits those few ticks, so a both-click
        // never fires it.
        LegacyData data = Legacies.data(player);
        boolean bothClicks = data.isOn(Ability.LUMEN_PYROKINESIS) || data.isOn(Ability.GLACEN_CRYOKINESIS);
        // Telekinesis's Deflect (sneak and right click, piece 23) goes at once: a guard has to be on time, and it is
        // never part of a both-click
        if (pressedRight && ClientTelekinesis.deflectPress(mc)) {
            ClientTelekinesis.rightPress(mc);
            pressedRight = false;
        }
        if (bothClicks && ((pressedLeft && sinceRight <= Lumen.BOTH_CLICK_TICKS) || (pressedRight && sinceLeft <= Lumen.BOTH_CLICK_TICKS))) {
            ClientPlayNetworking.send(new Packets.BothClick());
            sinceLeft = 1000;
            sinceRight = 1000;
            rightHeld = false;
            pressedLeft = false;
            pressedRight = false;
        }
        if (pressedLeft) {
            sinceLeft = 0;
            if (chosen(player, Ability.Kind.LEFT_CLICK)) {
                leftClick(mc, player);
            }
        }
        if (pressedRight) {
            sinceRight = 0;
            if (chosen(player, Ability.Kind.RIGHT_CLICK)) {
                rightHeld = bothClicks;
                if (!bothClicks) {
                    rightClick(mc);
                }
            }
        }
        if (rightHeld && sinceRight > Lumen.BOTH_CLICK_TICKS) {
            rightHeld = false;
            rightClick(mc);
        }

        if (Pondus.intangible(player) && !LegacyFlight.canAvex(player) && mc.options.keyUp.isDown()) {
            Vec3 velocity = player.getDeltaMovement().add(player.getViewVector(1.0F).scale(INTANGIBLE_PUSH));
            if (velocity.length() > INTANGIBLE_MAX_SPEED) {
                velocity = velocity.normalize().scale(INTANGIBLE_MAX_SPEED);
            }
            player.setDeltaMovement(velocity);
        }
    }

    /**
     * The left click for the chosen left-click ability. Pyrokinesis with the hand burning and covered in flames (no
     * ball on it): with the crosshair on a mob in reach the click is the game's own hit, which burns (piece 13); on
     * a block in reach it sets that block burning (piece 20). Further off it is the fireball's, which carries on from
     * the hand's fire. Cryokinesis with the hand covered in frost (no icicle on it): on a mob in reach it is the game's
     * own hit, which encases it in ice (piece 22); anywhere else it is the icicles'. "In reach" is the game's own: what
     * the crosshair picks is what the hand would hit.
     */
    private static void leftClick(Minecraft mc, LocalPlayer player) {
        LegacyData data = Legacies.data(player);
        boolean bareFrostHand = data.isOn(Ability.GLACEN_CRYOKINESIS) && data.frostHand && !data.icicles.active();
        if (bareFrostHand && mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.ENTITY) {
            return;
        }
        boolean bareBurningHand = data.isOn(Ability.LUMEN_PYROKINESIS) && data.burningHand && !data.fireball.active();
        if (bareBurningHand && mc.hitResult != null) {
            if (mc.hitResult.getType() == HitResult.Type.ENTITY) {
                return;
            }
            if (mc.hitResult instanceof BlockHitResult block && block.getType() == HitResult.Type.BLOCK) {
                Vec3 at = block.getLocation();
                ClientPlayNetworking.send(new Packets.BurnBlock(block.getBlockPos(), (byte) block.getDirection().get3DDataValue(),
                        (float) at.x, (float) at.y, (float) at.z));
                return;
            }
        }
        ClientPlayNetworking.send(new Packets.Click(false));
    }

    /** The right click for the chosen right-click ability: Telekinesis's Grab has its own packet (what you aim at). */
    private static void rightClick(Minecraft mc) {
        if (mc.player != null && Legacies.data(mc.player).isOn(Ability.TELEKINESIS_GRAB)) {
            ClientTelekinesis.rightPress(mc);
        } else {
            ClientPlayNetworking.send(new Packets.Click(true));
        }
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
