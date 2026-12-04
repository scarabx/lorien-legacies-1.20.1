package net.scarab.lorienlegacies.autotest;

import com.mojang.blaze3d.audio.OggAudioStream;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.scarab.lorienlegacies.LorienLegacies;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;

import javax.sound.sampled.AudioFormat;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static net.scarab.lorienlegacies.autotest.LorienAutotest.*;

/**
 * The menu's art as the game loads it: every legacy and ability has a 128 by 128 picture with a clear
 * border (nothing cut off at its edge) and a real picture on it; the passives, Novis's Invisibility and
 * Kinetic Detonation's Charge show their legacy's picture, and Teletras's Teleport its own (piece 4);
 * and the choose hum is Ogg Vorbis the game can decode, a short sound.
 */
final class ArtScenario {
    private ArtScenario() {
    }

    private static byte[] bytes(Minecraft mc, ResourceLocation id) {
        try (InputStream in = mc.getResourceManager().getResource(id).orElseThrow().open()) {
            return in.readAllBytes();
        } catch (IOException e) {
            fail("cannot read " + id + ": " + e);
            return new byte[0];
        }
    }

    static void build() {
        step("art: every icon", 0, mc -> {
            List<ResourceLocation> icons = new ArrayList<>();
            for (Legacy legacy : Legacy.values()) {
                icons.add(legacy.icon());
            }
            for (Ability ability : Ability.values()) {
                icons.add(ability.icon());
            }
            for (ResourceLocation id : icons) {
                Optional<Resource> resource = mc.getResourceManager().getResource(id);
                if (resource.isEmpty()) {
                    check("icon " + id + " exists", false);
                    continue;
                }
                try (InputStream in = resource.get().open(); NativeImage image = NativeImage.read(in)) {
                    int w = image.getWidth();
                    int h = image.getHeight();
                    int onEdge = 0;
                    int solid = 0;
                    for (int y = 0; y < h; y++) {
                        for (int x = 0; x < w; x++) {
                            int alpha = (image.getPixelRGBA(x, y) >>> 24) & 255;
                            if ((x == 0 || y == 0 || x == w - 1 || y == h - 1) && alpha > 8) {
                                onEdge++;
                            }
                            if (alpha > 200) {
                                solid++;
                            }
                        }
                    }
                    check(id + " is 128 by 128 (" + w + "x" + h + ")", w == 128 && h == 128);
                    check(id + " has a clear border (" + onEdge + " pixels on its edge)", onEdge == 0);
                    check(id + " has a picture on it (" + solid + " solid pixels)", solid > 600);
                } catch (IOException e) {
                    check(id + " reads: " + e, false);
                }
            }
        });
        step("art: which abilities show their legacy's picture", 0, mc -> {
            for (Ability ability : Ability.values()) {
                if (ability.legacy.abilities().size() != 1) {
                    continue;
                }
                boolean shared = ability != Ability.TELETRAS_TELEPORT;
                boolean same = Arrays.equals(bytes(mc, ability.icon()), bytes(mc, ability.legacy.icon()));
                check(ability.id + (shared ? " shows its legacy's picture" : " shows its own picture, not its legacy's"),
                        same == shared);
            }
        });
        step("art: the choose hum decodes", 0, mc -> {
            ResourceLocation id = new ResourceLocation(LorienLegacies.MOD_ID, "sounds/menu/choose.ogg");
            Optional<Resource> resource = mc.getResourceManager().getResource(id);
            if (resource.isEmpty()) {
                check("the hum " + id + " exists", false);
                return;
            }
            try (InputStream in = resource.get().open(); OggAudioStream stream = new OggAudioStream(in)) {
                AudioFormat format = stream.getFormat();
                ByteBuffer pcm = stream.readAll();
                float seconds = pcm.remaining() / (format.getFrameSize() * format.getFrameRate());
                check("the hum decodes as Ogg Vorbis (" + seconds + " s at " + format.getSampleRate() + " Hz)",
                        seconds > 0.1F && seconds < 3.0F);
            } catch (IOException e) {
                check("the hum decodes: " + e, false);
            }
        });
    }
}
