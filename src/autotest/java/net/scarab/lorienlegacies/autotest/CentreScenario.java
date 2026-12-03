package net.scarab.lorienlegacies.autotest;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.scarab.lorienlegacies.client.LorienLegaciesClient;
import net.scarab.lorienlegacies.client.StaminaBarTexture;
import net.scarab.lorienlegacies.client.radial.RadialMenu;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.legacy.Legacy;

import static net.scarab.lorienlegacies.autotest.LorienAutotest.*;

/**
 * The radial menu's centre: with the pointer on nothing it shows your stamina as a number drawn like the
 * experience level (dark outline, no shadow) in the stamina bar's blue, red while exhausted, with no
 * circle around it. Screenshots: radial_centre, radial_centre_exhausted.
 */
final class CentreScenario {
    private CentreScenario() {
    }

    /** How many pixels near the screen's centre are (almost) the given colour. */
    private static int pixelsNearCentre(Minecraft mc, int rgb) {
        int count = 0;
        try (NativeImage shot = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            int reach = (int) (30 * mc.getWindow().getGuiScale());
            int cx = shot.getWidth() / 2;
            int cy = shot.getHeight() / 2;
            for (int y = cy - reach; y < cy + reach; y++) {
                for (int x = cx - reach; x < cx + reach; x++) {
                    int abgr = shot.getPixelRGBA(x, y);
                    if (Math.abs((abgr & 255) - ((rgb >> 16) & 255)) <= 8
                            && Math.abs(((abgr >> 8) & 255) - ((rgb >> 8) & 255)) <= 8
                            && Math.abs(((abgr >> 16) & 255) - (rgb & 255)) <= 8) {
                        count++;
                    }
                }
            }
        }
        return count;
    }

    static void build() {
        step("centre: set up", 5, mc -> server(mc, (level, player) -> {
            buildRange(level, player, 8);
            Legacies.data(player).add(Legacy.LUMEN);
            Legacies.data(player).add(Legacy.STURMA);
        }));
        waitUntil("centre: legacies on the client", 200, mc -> Legacies.data(mc.player).has(Legacy.STURMA));
        step("centre: part of the stamina used", 5, mc -> server(mc, (level, player) -> Legacies.data(player).setStamina(73.0F)));
        step("centre: the number's colour", 0, mc -> {
            int blue = RadialMenu.NUMBER_BLUE;
            int r = (blue >> 16) & 255;
            int g = (blue >> 8) & 255;
            int b = blue & 255;
            check("the number is blue (r " + r + " g " + g + " b " + b + ")", b > r && b > g);
            check("...the experience level's green turned blue like the bar", blue == StaminaBarTexture.blue(0x80FF20));
        });
        step("centre: open the menu", 0, mc -> LorienLegaciesClient.RADIAL_MENU.setDown(true));
        step("centre: settled, pointing at nothing", 12, mc -> {
            check("menu open", RadialMenu.isOpen());
            check("the pointer is on nothing, so the centre shows stamina", RadialMenu.hovered() == null);
            int blue = pixelsNearCentre(mc, RadialMenu.NUMBER_BLUE);
            int outline = pixelsNearCentre(mc, 0x000000);
            check("the number is drawn in blue (" + blue + " pixels)", blue > 50);
            check("...with a dark outline round it (" + outline + " pixels)", outline > 50);
            screenshot(mc, "radial_centre");
        });
        step("centre: exhausted", 2, mc -> server(mc, (level, player) -> {
            Legacies.data(player).setStamina(0.0F);
            Legacies.data(player).setExhausted(true);
        }));
        step("centre: exhausted look", 10, mc -> {
            int red = pixelsNearCentre(mc, 0xFF6060);
            check("exhausted, the number turns red (" + red + " pixels)", red > 20);
            screenshot(mc, "radial_centre_exhausted");
        });
        step("centre: close", 2, mc -> {
            LorienLegaciesClient.RADIAL_MENU.setDown(false);
            server(mc, (level, player) -> {
                Legacies.data(player).setStamina(100.0F);
                Legacies.data(player).setExhausted(false);
            });
        });
    }
}
