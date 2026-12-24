package net.scarab.lorienlegacies.client.radial;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.scarab.lorienlegacies.LorienLegacies;
import net.scarab.lorienlegacies.legacy.Legacy;

import java.io.IOException;
import java.io.InputStream;
import java.util.EnumMap;
import java.util.Map;

/**
 * A legacy you do not have yet is shown on the radial menu in grey (REBORN_PLAN.md, piece 15): its own picture
 * with the colour taken out, made once from the picture itself.
 */
final class LockedIcons {
    private static final Map<Legacy, ResourceLocation> MADE = new EnumMap<>(Legacy.class);

    private LockedIcons() {
    }

    static ResourceLocation of(Legacy legacy) {
        return MADE.computeIfAbsent(legacy, LockedIcons::make);
    }

    private static ResourceLocation make(Legacy legacy) {
        Minecraft mc = Minecraft.getInstance();
        ResourceLocation id = new ResourceLocation(LorienLegacies.MOD_ID, "dynamic/locked_" + legacy.id);
        try (InputStream in = mc.getResourceManager().open(legacy.icon())) {
            NativeImage image = NativeImage.read(in);
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    int abgr = image.getPixelRGBA(x, y);
                    int r = abgr & 255, g = (abgr >> 8) & 255, b = (abgr >> 16) & 255;
                    int grey = (int) (0.3F * r + 0.59F * g + 0.11F * b);
                    image.setPixelRGBA(x, y, (abgr & 0xFF000000) | (grey << 16) | (grey << 8) | grey);
                }
            }
            mc.getTextureManager().register(id, new DynamicTexture(image));
            return id;
        } catch (IOException e) {
            com.mojang.logging.LogUtils.getLogger().warn("No picture for {} to grey", legacy.id, e);
            return legacy.icon();
        }
    }
}
