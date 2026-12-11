package net.scarab.lorienlegacies.autotest;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.ability.FireballCast;
import net.scarab.lorienlegacies.client.LorienLegaciesClient;
import net.scarab.lorienlegacies.client.radial.RadialMenu;
import net.scarab.lorienlegacies.client.vr.Vr;
import net.scarab.lorienlegacies.client.vr.VrPose;
import net.scarab.lorienlegacies.content.LumenFireball;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.lang.reflect.Array;
import java.lang.reflect.Field;

import static net.scarab.lorienlegacies.autotest.LorienAutotest.*;

/**
 * VR (piece 10), played on Vivecraft's own headset-less test driver (NullVR), whose hands this scenario moves:
 * the menu in front of the player and choosing from it with the hand, and the fireball on the real hand.
 * "vrold" is the same through the link for older Vivecraft versions.
 * Needs a Vivecraft jar: ./gradlew runAutotest -PautotestOnly=vr -Pvivecraft=/path/to/vivecraft.jar
 * Screenshots (the left eye) go to run-autotest/screenshots/vr_*.
 */
final class VrScenario {
    private static VrPose thrownFrom;
    private static Field oldLink;

    private VrScenario() {
    }

    // ------------------------------------------------------------------ Vivecraft's test driver

    private static Object get(Object of, String field) throws ReflectiveOperationException {
        for (Class<?> c = of.getClass(); c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(field);
                f.setAccessible(true);
                return f.get(of);
            } catch (NoSuchFieldException e) {
                // in a parent class
            }
        }
        throw new NoSuchFieldException(field);
    }

    private static Object holder() throws ReflectiveOperationException {
        return Class.forName("org.vivecraft.client_vr.ClientDataHolderVR").getMethod("getInstance").invoke(null);
    }

    /** Moves a device of the test driver (0 the main hand, 2 the head): blocks in the room, then yaw and pitch. */
    private static void move(int device, double x, double y, double z, float yaw, float pitch) {
        try {
            Object driver = get(holder(), "vr");
            ((Vector3f) Array.get(get(driver, "deviceOffsets"), device)).set((float) x, (float) y, (float) z);
            ((Quaternionf) Array.get(get(driver, "deviceRotations"), device)).identity()
                    .rotateY((float) Math.toRadians(yaw)).rotateX((float) Math.toRadians(pitch));
        } catch (ReflectiveOperationException e) {
            fail("moving a VR device: " + e);
        }
    }

    private static void restHand() {
        move(0, 0.22, 1.4, -0.5, 0.0F, 20.0F);
    }

    /** Points the hand, held level, at (x, y) of the menu's units. */
    private static void pointAt(Minecraft mc, double x, double y) {
        double extent = RadialMenu.layout(Legacies.data(mc.player)).outerRadius() + RadialMenu.OUTER_SIZE / 2.0 + 6.0;
        double unit = Math.min(RadialMenu.VR_UNIT, RadialMenu.VR_REACH / extent);
        move(0, x * unit, 1.62 - y * unit, -0.3, 0.0F, 0.0F);
    }

    private static void pointAt(Minecraft mc, Ability ability) {
        RadialMenu.Entry entry = RadialMenu.layout(Legacies.data(mc.player)).entries().stream()
                .filter(e -> e.ability() == ability).findFirst().orElseThrow();
        pointAt(mc, entry.x(), entry.y());
    }

    private static void eyeShot(Minecraft mc, String name) {
        try {
            RenderTarget eye = (RenderTarget) Array.get(get(get(holder(), "vrRenderer"), "framebufferEye"), 0);
            Screenshot.grab(mc.gameDirectory, name + ".png", eye, message -> System.out.println("[autotest] screenshot " + name));
        } catch (ReflectiveOperationException e) {
            fail("eye screenshot: " + e);
        }
    }

    private static FireballCast cast(Minecraft mc) {
        return Legacies.data(mc.player).fireball;
    }

    private static String hovered() {
        return RadialMenu.hovered() == null ? "nothing" : RadialMenu.hovered().name().getString();
    }

    // ------------------------------------------------------------------ the scenario

    /** The same, through the link for the Vivecraft versions before it had an API (VrLink.Internals). */
    static void buildOld() {
        step("vr: use the link for old versions", 0, mc -> {
            try {
                Vr.active(); // so that it has looked for Vivecraft
                var make = Class.forName("net.scarab.lorienlegacies.client.vr.VrLink$Internals").getDeclaredConstructor();
                make.setAccessible(true);
                Field link = Vr.class.getDeclaredField("link");
                link.setAccessible(true);
                link.set(null, make.newInstance());
                oldLink = link;
            } catch (ReflectiveOperationException e) {
                fail("the link for old versions: " + e + ", " + e.getCause());
            }
        });
        build();
        step("vr: still the old link", 0, mc -> {
            try {
                Object now = oldLink.get(null);
                check("the link for old versions answered everything (" + now + ")", now != null && now.getClass().getName().endsWith("$Internals"));
            } catch (ReflectiveOperationException e) {
                fail("the link for old versions: " + e);
            }
        });
    }

    static void build() {
        step("vr: set up", 20, mc -> {
            mc.options.hideGui = false;
            server(mc, (level, player) -> {
                buildRange(level, player, 24);
                LegacyData data = Legacies.data(player);
                data.add(Legacy.LUMEN);
                data.add(Legacy.AVEX);
                data.add(Legacy.PONDUS);
                data.add(Legacy.NOXEN);
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_SWORD));
            });
        });
        waitUntil("vr: the legacies reach the client", 200, mc -> Legacies.data(mc.player).has(Legacy.NOXEN));
        step("vr: playing in VR", 40, mc -> {
            check("the mod sees that Vivecraft is in VR", Vr.active());
            VrPose head = Vr.head();
            VrPose hand = Vr.hand(InteractionHand.MAIN_HAND);
            check("it finds the head and the hand", head != null && hand != null);
            check("the head is at the player's head (" + fmt(head.position().distanceTo(mc.player.getEyePosition())) + " off)",
                    head.position().distanceTo(mc.player.position().add(0, 1.62, 0)) < 0.5);
            check("the head faces level", Math.abs(head.forward().y) < 0.05 && head.up().y > 0.99);
            restHand();
            move(2, 0, 1.62, 0, 0.0F, 0.0F);
        });

        // --- the menu: held, pointed at, let go
        step("vr: hold the key", 5, mc -> {
            LorienLegaciesClient.RADIAL_MENU.setDown(true);
            pointAt(mc, 0, 0);
        });
        step("vr: the menu, the hand at its middle", 10, mc -> {
            check("the menu is open", RadialMenu.isOpen());
            check("pointing at the middle is on nothing (" + hovered() + ")", RadialMenu.hovered() == null);
            eyeShot(mc, "vr_1_menu_middle");
        });
        step("vr: point at Fireball", 0, mc -> pointAt(mc, Ability.LUMEN_FIREBALL));
        step("vr: on Fireball", 6, mc -> {
            check("the hand points at Fireball (" + hovered() + ")", RadialMenu.hovered() != null && RadialMenu.hovered().ability() == Ability.LUMEN_FIREBALL);
            eyeShot(mc, "vr_2_menu_fireball");
        });
        step("vr: point far off", 0, mc -> move(0, 0.3, 1.2, -0.3, -80.0F, 0.0F));
        step("vr: far off", 6, mc -> check("pointing far off is on nothing (" + hovered() + ")", RadialMenu.hovered() == null));
        // the head turns: the menu stays where it opened
        step("vr: turn the head", 0, mc -> {
            move(2, 0, 1.62, 0, 25.0F, 0.0F);
            pointAt(mc, Ability.PONDUS_SKIN);
        });
        step("vr: the head turned", 6, mc -> {
            check("the menu stays put as the head turns: the hand is on Skin (" + hovered() + ")",
                    RadialMenu.hovered() != null && RadialMenu.hovered().ability() == Ability.PONDUS_SKIN);
            eyeShot(mc, "vr_3_menu_head_turned");
            move(2, 0, 1.62, 0, 0.0F, 0.0F);
            pointAt(mc, Ability.LUMEN_FIREBALL);
        });
        step("vr: let go of the key", 6, mc -> LorienLegaciesClient.RADIAL_MENU.setDown(false));
        step("vr: the menu is shut", 2, mc -> check("letting go shuts the menu", !RadialMenu.isOpen()));
        waitUntil("vr: letting go on Fireball chose it", 60, mc -> Legacies.data(mc.player).isOn(Ability.LUMEN_FIREBALL));

        // --- tapped: it stays open, the trigger chooses and shuts it
        step("vr: tap the key", 20, mc -> {
            LorienLegaciesClient.RADIAL_MENU.setDown(true);
            pointAt(mc, Ability.PONDUS_SKIN);
        });
        step("vr: tap let go", 1, mc -> LorienLegaciesClient.RADIAL_MENU.setDown(false));
        step("vr: after the tap", 15, mc -> {
            check("a tap leaves the menu open", RadialMenu.isOpen());
            check("...on Skin (" + hovered() + ")", RadialMenu.hovered() != null && RadialMenu.hovered().ability() == Ability.PONDUS_SKIN);
            KeyMapping.click(mc.options.keyAttack.getDefaultKey());
        });
        waitUntil("vr: the trigger chose Skin", 60, mc -> Legacies.data(mc.player).isOn(Ability.PONDUS_SKIN));
        step("vr: ...and shut the menu", 0, mc -> check("the trigger shut the menu", !RadialMenu.isOpen()));
        step("vr: tap again", 20, mc -> LorienLegaciesClient.RADIAL_MENU.setDown(true));
        step("vr: tap again let go", 1, mc -> LorienLegaciesClient.RADIAL_MENU.setDown(false));
        step("vr: the key again", 15, mc -> {
            check("open again", RadialMenu.isOpen());
            LorienLegaciesClient.RADIAL_MENU.setDown(true);
        });
        step("vr: the key again let go", 3, mc -> LorienLegaciesClient.RADIAL_MENU.setDown(false));
        waitUntil("vr: the key pressed again chose too (Skin off)", 60, mc -> !Legacies.data(mc.player).isOn(Ability.PONDUS_SKIN) && !RadialMenu.isOpen());

        // --- the fireball on the hand
        step("vr: the hand with its sword", 20, mc -> {
            restHand();
            cast(mc);
        });
        step("vr: sword shot", 10, mc -> eyeShot(mc, "vr_4_hand_sword"));
        step("vr: conjure", 0, mc -> mc.options.keyAttack.setDown(true));
        step("vr: conjure let go", 1, mc -> mc.options.keyAttack.setDown(false));
        for (int i = 0; i < 8; i++) {
            int shot = i;
            step("vr: conjure shot " + i, 1, mc -> eyeShot(mc, String.format("vr_5_conjure_%02d_%s%02d", shot, cast(mc).phase().name().toLowerCase(), cast(mc).age())));
        }
        waitUntil("vr: hovering", 40, mc -> cast(mc).phase() == FireballCast.Phase.HOVER);
        step("vr: hover shot", 5, mc -> eyeShot(mc, "vr_6_hover"));
        step("vr: hand raised", 0, mc -> move(0, 0.12, 1.6, -0.55, 10.0F, 70.0F));
        step("vr: raised shot", 5, mc -> eyeShot(mc, "vr_6_hover_raised"));
        step("vr: hand forward", 0, mc -> move(0, 0.1, 1.5, -0.6, 0.0F, 0.0F));
        step("vr: forward shot", 5, mc -> eyeShot(mc, "vr_6_hover_forward"));
        step("vr: throw", 5, mc -> mc.options.keyAttack.setDown(true));
        step("vr: throw let go", 1, mc -> {
            mc.options.keyAttack.setDown(false);
            thrownFrom = Vr.hand(InteractionHand.MAIN_HAND);
        });
        waitUntil("vr: it flies", 40, mc -> !balls(mc).isEmpty());
        step("vr: where it left", 0, mc -> {
            LumenFireball ball = (LumenFireball) balls(mc).get(0);
            Vec3 shown = ball.position().add(ball.handOffset);
            // it left the hand and has flown on, the way the hand points: how far off that line is it
            Vec3 from = thrownFrom.position();
            Vec3 along = new Vec3(thrownFrom.forward());
            Vec3 off = shown.subtract(from);
            check("the thrown ball leaves the real hand (" + fmt(off.subtract(along.scale(off.dot(along))).length()) + " off its line, handOffset " + fmt(ball.handOffset.length()) + ")",
                    ball.handOffset.lengthSqr() > 0.0 && off.subtract(along.scale(off.dot(along))).length() < 0.6);
            eyeShot(mc, "vr_7_thrown");
        });
        step("vr: the hand again", 20, mc -> {
            restHand();
            check("the cast is over", !cast(mc).active());
        });
        step("vr: sword back", 10, mc -> eyeShot(mc, "vr_8_sword_back"));
    }

    private static java.util.List<? extends net.minecraft.world.entity.Entity> balls(Minecraft mc) {
        return mc.level.getEntitiesOfClass(LumenFireball.class, new AABB(mc.player.blockPosition()).inflate(60));
    }
}
