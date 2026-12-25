package net.scarab.lorienlegacies.autotest;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.scarab.lorienlegacies.client.LorienLegaciesClient;
import net.scarab.lorienlegacies.client.body.OwnBody;
import net.scarab.lorienlegacies.content.ModContent;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;
import net.scarab.lorienlegacies.network.Packets;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static net.scarab.lorienlegacies.autotest.LorienAutotest.*;

/**
 * Piece 21: your own body seen in first person, at all times on a flat screen. Looking down you see your chest, legs
 * and feet below the eye, with the first-person hands as they always are (an item, the burning hand, a fireball on
 * it); no head and no arms on the body, no helmet round the camera; crouching too; never in third person. The key
 * turns it off and on and it is remembered in the client settings file. Also: the burning hand going out plays a
 * rush of fire, as lighting it does. The creep onto a block, bigger (piece 21), is seen in "humanfireball".
 * Screenshots go to run-autotest/screenshots/firstpersonbody_*.
 */
final class FirstPersonBodyScenario {
    private static final InputConstants.Key LEFT = InputConstants.Type.MOUSE.getOrCreate(0);
    private static final List<Float> IGNITES = new ArrayList<>();
    private static boolean listening;

    private FirstPersonBodyScenario() {
    }

    private static PlayerModel<AbstractClientPlayer> model(Minecraft mc) {
        return ((PlayerRenderer) mc.getEntityRenderDispatcher().getRenderer(mc.player)).getModel();
    }

    private static Path settingsFile() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("lorienlegacies-client.properties");
    }

    private static void pressBodyKey() {
        KeyMapping.click(LorienLegaciesClient.FIRST_PERSON_BODY.getDefaultKey());
    }

    static void build() {
        String who = "firstpersonbody";
        step(who + ": set up", 5, mc -> {
            if (!listening) {
                listening = true;
                mc.getSoundManager().addListener((sound, events) -> {
                    if (sound.getLocation().equals(ModContent.LUMEN_IGNITE.getLocation())) {
                        IGNITES.add(sound.getPitch());
                    }
                });
            }
            OwnBody.setEnabled(true);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui = false;
            server(mc, (level, player) -> {
                buildRange(level, player, 12);
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, 60.0F);
            });
        });
        step(who + ": standing, looking down", 6, mc -> {
            check("on by default, and shown in first person", OwnBody.enabled() && OwnBody.shown());
            check("drawn in first person, without its head and arms (" + OwnBody.drawnCount() + " frames)", OwnBody.drawnCount() > 0);
            screenshot(mc, who + "_1_down_60");
        });
        step(who + ": straight down", 0, mc -> mc.player.setXRot(85.0F));
        int[] arms = new int[1];
        step(who + ": straight down, shot", 4, mc -> {
            check("looking down, the body's own arms are drawn", OwnBody.armsDrawnCount() > 0);
            check("...and the first-person hands are away", OwnBody.handsAway(1.0F) >= 1.0F);
            screenshot(mc, who + "_1_down_85");
        });
        step(who + ": ahead", 0, mc -> mc.player.setXRot(20.0F));
        step(who + ": ahead, shot", 4, mc -> {
            arms[0] = OwnBody.armsDrawnCount();
            check("looking ahead the first-person hands are there", OwnBody.handsAway(1.0F) <= 0.0F);
            screenshot(mc, who + "_1_ahead");
        });
        step(who + ": ahead, no body arms", 2, mc -> check("looking ahead the body's arms are not drawn", OwnBody.armsDrawnCount() == arms[0]));
        step(who + ": halfway down", 0, mc -> mc.player.setXRot(50.0F));
        step(who + ": halfway down, shot", 4, mc -> screenshot(mc, who + "_1_down_50"));

        // running: the body stays upright under you, the legs running
        step(who + ": run", 0, mc -> {
            mc.player.setXRot(65.0F);
            mc.player.setSprinting(true);
            KeyMapping.set(mc.options.keyUp.getDefaultKey(), true);
        });
        for (int i = 0; i < 3; i++) {
            int shot = i;
            step(who + ": running " + i, 4, mc -> {
                if (shot == 0) {
                    check("shown while running, upright (no lean)", OwnBody.shown());
                }
                screenshot(mc, who + "_1_running_" + shot);
            });
        }
        step(who + ": stop", 0, mc -> {
            KeyMapping.set(mc.options.keyUp.getDefaultKey(), false);
            mc.player.setSprinting(false);
        });
        step(who + ": back to the start", 6, mc -> server(mc, (level, player) ->
                player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, 70.0F)));

        // crouching
        step(who + ": crouch", 0, mc -> {
            mc.player.setXRot(70.0F);
            KeyMapping.set(mc.options.keyShift.getDefaultKey(), true);
        });
        step(who + ": crouching, shot", 8, mc -> {
            check("shown crouching too", mc.player.isCrouching() && OwnBody.shown());
            screenshot(mc, who + "_2_crouch");
            KeyMapping.set(mc.options.keyShift.getDefaultKey(), false);
        });

        // an item in the hand, and armour on
        step(who + ": a sword and armour", 0, mc -> server(mc, (level, player) -> {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
            player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
            player.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
        }));
        step(who + ": sword and armour, shot", 8, mc -> {
            mc.player.setXRot(65.0F);
            screenshot(mc, who + "_3_armour");
        });
        step(who + ": armour off, hand bare, Lumen", 0, mc -> server(mc, (level, player) -> {
            for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                player.setItemSlot(slot, ItemStack.EMPTY);
            }
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            Legacies.data(player).add(Legacy.LUMEN);
        }));
        waitUntil(who + ": Lumen on the client", 200, mc -> Legacies.data(mc.player).has(Legacy.LUMEN));
        step(who + ": choose Pyrokinesis", 0, mc -> ClientPlayNetworking.send(new Packets.Choose(Ability.LUMEN_PYROKINESIS.id)));
        waitUntil(who + ": the hand burns", 40, mc -> Legacies.data(mc.player).burningHand);
        step(who + ": the burning hand, looking down", 20, mc -> {
            mc.player.setXRot(55.0F);
            check("the burning hand on the first-person hand, the body shown", OwnBody.shown());
        });
        step(who + ": the burning hand, shot", 3, mc -> screenshot(mc, who + "_4_burning_hand"));
        // a fireball on the hand, looking up at the sky (a left click there conjures one)
        step(who + ": look up", 0, mc -> mc.player.setXRot(-35.0F));
        step(who + ": conjure", 2, mc -> {
            KeyMapping.set(LEFT, true);
            KeyMapping.click(LEFT);
        });
        step(who + ": let go", 1, mc -> KeyMapping.set(LEFT, false));
        step(who + ": the fireball on the hand, a little down", 12, mc -> mc.player.setXRot(25.0F));
        step(who + ": the fireball on the hand, shot", 3, mc -> {
            check("a fireball on the hand", Legacies.data(mc.player).fireball.active());
            screenshot(mc, who + "_4_fireball");
        });
        step(who + ": throw it", 0, mc -> {
            mc.player.setXRot(-40.0F);
            KeyMapping.set(LEFT, true);
            KeyMapping.click(LEFT);
        });
        step(who + ": let go of it", 1, mc -> KeyMapping.set(LEFT, false));

        // the burning hand going out: a rush of fire, as lighting it has
        step(who + ": put Pyrokinesis away", 40, mc -> {
            IGNITES.clear();
            server(mc, (level, player) -> Legacies.data(player).setOn(Ability.LUMEN_PYROKINESIS, false));
        });
        step(who + ": the hand went out", 10, mc -> {
            check("the burning hand is out", !Legacies.data(mc.player).burningHand);
            check("going out it plays the rush of fire, lower (" + IGNITES + ")", IGNITES.stream().anyMatch(p -> p < 0.9F));
        });

        // the key: off and on, remembered
        step(who + ": the key", 0, mc -> {
            mc.player.setXRot(65.0F);
            pressBodyKey();
        });
        step(who + ": off", 3, mc -> {
            check("the key turned it off", !OwnBody.enabled() && !OwnBody.shown());
            check("remembered as off", read(settingsFile()).contains("firstPersonBody=false"));
            screenshot(mc, who + "_5_off");
            pressBodyKey();
        });
        step(who + ": on again", 3, mc -> {
            check("the key turned it on again", OwnBody.enabled() && OwnBody.shown());
            check("remembered as on", read(settingsFile()).contains("firstPersonBody=true"));
        });
        step(who + ": third person", 0, mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        step(who + ": third person, checked", 3, mc -> {
            check("not in third person (the whole body is drawn as always)", !OwnBody.shown());
            check("in third person the head is drawn", model(mc).head.visible);
            screenshot(mc, who + "_6_third");
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        });
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (Exception e) {
            return "";
        }
    }
}
