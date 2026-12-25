package net.scarab.lorienlegacies.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.scarab.lorienlegacies.client.body.OwnBody;
import net.scarab.lorienlegacies.client.fire.BodyFire;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Human Fireball in VR: no ring of the game's fire round your head (what Vivecraft draws for "on fire" in the
 * headset, in place of the flat screen's fire across the view, ScreenFireMixin); the flames on your body show
 * instead. Vivecraft asks whether you are on fire while it draws the world for an eye, and has no other way to
 * leave it out, so only then, and only for you, the answer is no.
 */
@Mixin(Entity.class)
public abstract class VrHeadFireMixin {
    @ModifyReturnValue(method = "isOnFire", at = @At("RETURN"))
    private boolean lorienlegacies$noHeadFire(boolean onFire) {
        return onFire && !(OwnBody.inVrEye() && (Object) this == Minecraft.getInstance().player && BodyFire.hidesVanillaFire((Entity) (Object) this));
    }
}
