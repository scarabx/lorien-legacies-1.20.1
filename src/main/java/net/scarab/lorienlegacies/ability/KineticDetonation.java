package net.scarab.lorienlegacies.ability;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.scarab.lorienlegacies.content.ModContent;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.stamina.Stamina;
import net.scarab.lorienlegacies.stamina.StaminaRules;

/**
 * Kinetic Detonation: while on, a block of cobblestone, dirt, sand or gravel in your main hand is
 * charged into a Kinetic Projectile (one at a time), which you throw and which explodes.
 */
public final class KineticDetonation {
    private KineticDetonation() {
    }

    public static void tick(ServerPlayer player) {
        if (!Legacies.active(player, Ability.KINETIC_CHARGE)) {
            return;
        }
        ItemStack hand = player.getMainHandItem();
        boolean chargeable = hand.is(Items.COBBLESTONE) || hand.is(Items.DIRT) || hand.is(Items.SAND) || hand.is(Items.GRAVEL);
        boolean alreadyCharged = player.getInventory().items.stream().anyMatch(stack -> stack.is(ModContent.KINETIC_PROJECTILE));
        if (chargeable && !alreadyCharged && Stamina.spend(player, StaminaRules.KINETIC_CHARGE)) {
            hand.shrink(1);
            player.getInventory().add(new ItemStack(ModContent.KINETIC_PROJECTILE));
        }
    }
}
