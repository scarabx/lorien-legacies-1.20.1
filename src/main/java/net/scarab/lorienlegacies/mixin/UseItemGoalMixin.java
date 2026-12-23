package net.scarab.lorienlegacies.mixin;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.UseItemGoal;
import net.minecraft.world.item.ItemStack;
import net.scarab.lorienlegacies.bestowal.Watching;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ximic: a wandering trader drinks its invisibility potion (Novis). Goals run on the server only. */
@Mixin(UseItemGoal.class)
public abstract class UseItemGoalMixin {
    @Shadow
    @Final
    private Mob mob;
    @Shadow
    @Final
    private ItemStack item;

    @Inject(method = "start", at = @At("HEAD"))
    private void lorienlegacies$uses(CallbackInfo ci) {
        Watching.usesItem(mob, item);
    }
}
