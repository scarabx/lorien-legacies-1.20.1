package net.scarab.lorienlegacies.mixin.client;

import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * The game's own switch for a health drop that is no hit: while it is off, the next health the server sends is set
 * without the hurt shake and the blinking hearts (vanilla turns it off itself on respawn). Overexertion turns it off
 * before each payment it takes in health but one each half second, which shakes as normal damage does (the user,
 * 28 Dec 2026).
 */
@Mixin(LocalPlayer.class)
public interface LocalPlayerAccessor {
    @Accessor("flashOnSetHealth")
    void lorienlegacies$setFlashOnSetHealth(boolean flash);
}
