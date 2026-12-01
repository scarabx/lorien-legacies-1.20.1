package net.scarab.lorienlegacies.mixin.client;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.scarab.lorienlegacies.client.StaminaHud;
import net.scarab.lorienlegacies.client.radial.RadialMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Makes room for the stamina bar and hides the crosshair behind the radial menu. */
@Mixin(Gui.class)
public abstract class GuiMixin {
    @Inject(method = "renderSelectedItemName", at = @At("HEAD"))
    private void lorienlegacies$liftItemName(GuiGraphics g, CallbackInfo ci) {
        g.pose().pushPose();
        g.pose().translate(0.0F, -StaminaHud.itemNameLift(), 0.0F);
    }

    @Inject(method = "renderSelectedItemName", at = @At("RETURN"))
    private void lorienlegacies$liftItemNameEnd(GuiGraphics g, CallbackInfo ci) {
        g.pose().popPose();
    }

    @Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true)
    private void lorienlegacies$hideCrosshair(GuiGraphics g, CallbackInfo ci) {
        if (RadialMenu.isOpen()) {
            ci.cancel();
        }
    }
}
