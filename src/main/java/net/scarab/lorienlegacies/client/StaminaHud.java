package net.scarab.lorienlegacies.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.scarab.lorienlegacies.LorienLegacies;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.stamina.StaminaRules;

/**
 * The stamina bar: the experience bar's shape, in blue, just above the armor and hunger rows. It
 * appears the moment a legacy uses stamina and fades out a little after the bar is full again. While
 * exhausted the blue dims and pulses.
 */
public final class StaminaHud {
    private static final ResourceLocation TEXTURE = new ResourceLocation(LorienLegacies.MOD_ID, "textures/gui/stamina_bar.png");
    private static final int WIDTH = 182;
    private static final int HEIGHT = 5;
    /** Ticks the full bar stays on screen, then ticks it takes to fade out. */
    private static final int HOLD_TICKS = 40;
    private static final int FADE_TICKS = 10;

    private static int fullTicks = HOLD_TICKS + FADE_TICKS;

    private StaminaHud() {
    }

    public static void tick(Minecraft mc) {
        if (mc.player == null) {
            return;
        }
        LegacyData data = Legacies.data(mc.player);
        boolean full = data.stamina() >= StaminaRules.MAX && !data.exhausted();
        fullTicks = full ? Math.min(fullTicks + 1, HOLD_TICKS + FADE_TICKS) : 0;
    }

    /** 1 while stamina is in use, fading to 0 after it is full again. */
    public static float visibility() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gameMode == null || !mc.gameMode.canHurtPlayer() || !Legacies.data(mc.player).hasAny()) {
            return 0.0F;
        }
        return Mth.clamp(1.0F - (fullTicks - HOLD_TICKS) / (float) FADE_TICKS, 0.0F, 1.0F);
    }

    public static void render(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        float visibility = visibility();
        if (mc.options.hideGui || visibility <= 0.0F) {
            return;
        }
        LegacyData data = Legacies.data(mc.player);
        int x = g.guiWidth() / 2 - WIDTH / 2;
        int y = barY(mc.player, g.guiHeight());
        int filled = (int) (data.stamina() / StaminaRules.MAX * (WIDTH + 1));

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, visibility);
        g.blit(TEXTURE, x, y, 0, 0, WIDTH, HEIGHT, WIDTH, HEIGHT * 2);
        if (data.exhausted()) {
            float pulse = 0.55F + 0.25F * Mth.sin(Util.getMillis() / 180.0F);
            RenderSystem.setShaderColor(0.55F, 0.6F, 0.75F, visibility * pulse);
        }
        g.blit(TEXTURE, x, y, 0, HEIGHT, filled, HEIGHT, WIDTH, HEIGHT * 2);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.disableBlend();
    }

    /** How far the held item's name moves up while the bar shows, so the two never overlap. */
    public static int itemNameLift() {
        Minecraft mc = Minecraft.getInstance();
        if (visibility() <= 0.0F) {
            return 0;
        }
        int height = mc.getWindow().getGuiScaledHeight();
        // vanilla draws the name at height - 59, 11 pixels tall with its backdrop
        return Math.max(0, height - 59 + 11 - (barY(mc.player, height) - 1));
    }

    /**
     * Just above the higher of the left column (hearts, then armor) and the right column (hunger, then
     * air): computed as vanilla lays out the heart rows, so it moves up with extra hearts. The air row
     * is always counted, so the bar does not jump when you dive.
     */
    private static int barY(Player player, int screenHeight) {
        float health = Math.max((float) player.getAttributeValue(Attributes.MAX_HEALTH), player.getHealth());
        int absorption = Mth.ceil(player.getAbsorptionAmount());
        int healthRows = Mth.ceil((health + absorption) / 2.0F / 10.0F);
        int rowHeight = Math.max(10 - (healthRows - 2), 3);
        int base = screenHeight - 39;
        int armorRow = base - (healthRows - 1) * rowHeight - 10;
        int airRow = base - 10;
        return Math.min(armorRow, airRow) - HEIGHT - 2;
    }
}
