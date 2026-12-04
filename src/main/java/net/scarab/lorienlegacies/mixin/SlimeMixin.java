package net.scarab.lorienlegacies.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.monster.Slime;
import net.scarab.lorienlegacies.ability.Incineration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A slime (or magma cube) burned to ash by Lumen's fireball does not split into smaller ones. */
@Mixin(Slime.class)
public abstract class SlimeMixin {
    @WrapOperation(method = "remove", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/monster/Slime;isDeadOrDying()Z"))
    private boolean lorienlegacies$burnedDoesNotSplit(Slime self, Operation<Boolean> original) {
        return original.call(self) && Incineration.kind(self) == Incineration.NONE;
    }
}
