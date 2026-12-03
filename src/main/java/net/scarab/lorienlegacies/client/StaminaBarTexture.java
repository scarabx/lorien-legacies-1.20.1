package net.scarab.lorienlegacies.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.scarab.lorienlegacies.LorienLegacies;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;

/**
 * The stamina bar's picture: the game's own experience bar, turned blue. Made from the experience bar in
 * the player's own game files every time resources load (so nothing of Mojang's art is copied into the
 * mod, and a resource pack that changes the experience bar changes this bar too). Rows 0-4 are the empty
 * bar, rows 5-9 the full one, like the experience bar's own two rows.
 */
public final class StaminaBarTexture implements SimpleSynchronousResourceReloadListener {
    public static final ResourceLocation ID = new ResourceLocation(LorienLegacies.MOD_ID, "dynamic/stamina_bar");
    public static final int WIDTH = 182;
    public static final int HEIGHT = 5;
    /** Turns the experience bar's green to blue (degrees round the colour wheel). */
    private static final float HUE_SHIFT = 125.0F / 360.0F;
    private static final ResourceLocation ICONS = new ResourceLocation("minecraft", "textures/gui/icons.png");
    /** Where the experience bar sits in icons.png, in its 256-pixel layout: empty at y 64, full at y 69. */
    private static final int EMPTY_Y = 64;
    private static final int FULL_Y = 69;
    private static final Logger LOGGER = LoggerFactory.getLogger(LorienLegacies.MOD_ID);

    @Override
    public ResourceLocation getFabricId() {
        return ID;
    }

    @Override
    public void onResourceManagerReload(ResourceManager manager) {
        Optional<Resource> icons = manager.getResource(ICONS);
        if (icons.isEmpty()) {
            LOGGER.error("No {} to make the stamina bar from", ICONS);
            return;
        }
        try (InputStream in = icons.get().open(); NativeImage source = NativeImage.read(in)) {
            int scale = Math.max(1, source.getWidth() / 256); // high-resolution resource packs
            NativeImage bar = new NativeImage(WIDTH * scale, HEIGHT * 2 * scale, true);
            copyBlue(source, EMPTY_Y * scale, bar, 0, scale);
            copyBlue(source, FULL_Y * scale, bar, HEIGHT * scale, scale);
            Minecraft.getInstance().getTextureManager().register(ID, new DynamicTexture(bar));
        } catch (IOException e) {
            LOGGER.error("Could not make the stamina bar", e);
        }
    }

    private static void copyBlue(NativeImage source, int sourceY, NativeImage target, int targetY, int scale) {
        for (int y = 0; y < HEIGHT * scale; y++) {
            for (int x = 0; x < WIDTH * scale; x++) {
                target.setPixelRGBA(x, targetY + y, shiftHue(source.getPixelRGBA(x, sourceY + y)));
            }
        }
    }

    /** One pixel, its hue turned by HUE_SHIFT. NativeImage pixels are ABGR: red in the lowest byte. */
    static int shiftHue(int abgr) {
        int a = (abgr >>> 24) & 255;
        if (a == 0) {
            return abgr;
        }
        int rgb = blue(((abgr & 255) << 16) | (abgr & 0xFF00) | ((abgr >> 16) & 255));
        return (a << 24) | ((rgb & 255) << 16) | (rgb & 0xFF00) | ((rgb >> 16) & 255);
    }

    /** A colour (0xRRGGBB) of the experience bar's, turned to the stamina bar's blue. */
    public static int blue(int rgb) {
        float r = ((rgb >> 16) & 255) / 255.0F;
        float g = ((rgb >> 8) & 255) / 255.0F;
        float b = (rgb & 255) / 255.0F;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float delta = max - min;
        float hue;
        if (delta == 0.0F) {
            hue = 0.0F;
        } else if (max == r) {
            hue = ((g - b) / delta) / 6.0F;
        } else if (max == g) {
            hue = ((b - r) / delta + 2.0F) / 6.0F;
        } else {
            hue = ((r - g) / delta + 4.0F) / 6.0F;
        }
        float saturation = max == 0.0F ? 0.0F : delta / max;
        return Mth.hsvToRgb(Mth.positiveModulo(hue + HUE_SHIFT, 1.0F), saturation, max) & 0xFFFFFF;
    }
}
