package net.scarab.lorienlegacies.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.scarab.lorienlegacies.client.fire.BodyFire;
import net.scarab.lorienlegacies.client.radial.RadialMenu;
import net.scarab.lorienlegacies.client.telekinesis.ClientTelekinesis;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * While the radial menu is open the mouse steers its pointer, and its buttons choose, instead of turning and attacking.
 * While Telekinesis holds something its up and down pushes and pulls it.
 */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
    @Shadow
    private double accumulatedDX;
    @Shadow
    private double accumulatedDY;

    @Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
    private void lorienlegacies$steerMenu(CallbackInfo ci) {
        if (RadialMenu.isOpen()) {
            RadialMenu.onMouseMove(accumulatedDX, accumulatedDY);
            accumulatedDX = 0.0;
            accumulatedDY = 0.0;
            ci.cancel();
        } else if (BodyFire.tilting()) {
            // Human Fireball lit: the view tilts down to watch the flames climb your body, then back
            accumulatedDX = 0.0;
            accumulatedDY = 0.0;
            ci.cancel();
        } else if (ClientTelekinesis.takesMouse()) {
            // holding something by Telekinesis: the mouse's up and down pushes it away and pulls it in; left and right still turn
            ClientTelekinesis.mouse(accumulatedDY);
            accumulatedDY = 0.0;
        }
    }

    /** Holding something by Telekinesis: your view turns up and down to keep it in sight. */
    @Inject(method = "turnPlayer", at = @At("TAIL"))
    private void lorienlegacies$followHeld(CallbackInfo ci) {
        ClientTelekinesis.followPitch(Minecraft.getInstance());
    }

    @Inject(method = "onPress", at = @At("HEAD"), cancellable = true)
    private void lorienlegacies$clickMenu(long window, int button, int action, int mods, CallbackInfo ci) {
        if (RadialMenu.isOpen() && Minecraft.getInstance().screen == null && action == GLFW.GLFW_PRESS) {
            RadialMenu.click(button);
            ci.cancel();
        }
    }

    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void lorienlegacies$noScroll(long window, double xOffset, double yOffset, CallbackInfo ci) {
        if (RadialMenu.isOpen()) {
            ci.cancel();
        }
    }
}
