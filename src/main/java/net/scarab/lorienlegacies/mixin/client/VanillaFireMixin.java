package net.scarab.lorienlegacies.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.scarab.lorienlegacies.client.body.OwnBody;
import net.scarab.lorienlegacies.client.fire.BodyFire;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Human Fireball's own flames cover the body (BodyFire): the game's "on fire" flames are not drawn on it. Nor on your
 * own body in first person (OwnBody): they would stand round the camera; the screen shows them as it always does.
 */
@Mixin(EntityRenderDispatcher.class)
public abstract class VanillaFireMixin {
    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;displayFireAnimation()Z"))
    private boolean lorienlegacies$noVanillaFire(Entity entity, Operation<Boolean> original) {
        return original.call(entity) && !BodyFire.hidesVanillaFire(entity) && !OwnBody.isOwn(entity);
    }
}
