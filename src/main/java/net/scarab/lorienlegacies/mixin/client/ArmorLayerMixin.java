package net.scarab.lorienlegacies.mixin.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.scarab.lorienlegacies.client.body.OwnBody;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Your own body in first person (OwnBody): no helmet round the camera, no armour on the arms (the first-person hands). */
@Mixin(HumanoidArmorLayer.class)
public abstract class ArmorLayerMixin {
    @Inject(method = "setPartVisibility", at = @At("TAIL"))
    private void lorienlegacies$ownBody(HumanoidModel<?> model, EquipmentSlot slot, CallbackInfo ci) {
        if (OwnBody.drawing()) {
            OwnBody.hideParts(model);
        }
    }
}
