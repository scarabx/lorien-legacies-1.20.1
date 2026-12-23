package net.scarab.lorienlegacies.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.scarab.lorienlegacies.bestowal.Watching;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Ximic: a witch fighting you drinks a healing potion (Regeneras). The only potion a witch picks in aiStep is one to drink. */
@Mixin(Witch.class)
public abstract class WitchMixin {
    @WrapOperation(method = "aiStep", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/alchemy/PotionUtils;setPotion(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/alchemy/Potion;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack lorienlegacies$drinks(ItemStack stack, Potion potion, Operation<ItemStack> original) {
        Witch self = (Witch) (Object) this;
        if (!self.level().isClientSide()) {
            Watching.witchDrinks(self, potion);
        }
        return original.call(stack, potion);
    }
}
