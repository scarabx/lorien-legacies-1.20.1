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
import net.scarab.lorienlegacies.client.hand.HandEffects;
import net.scarab.lorienlegacies.client.radial.RadialMenu;
import net.scarab.lorienlegacies.client.vr.Vr;
import net.scarab.lorienlegacies.client.vr.VrPanel;
import net.scarab.lorienlegacies.client.vr.VrPose;
import net.scarab.lorienlegacies.content.LumenFireball;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;
import net.scarab.lorienlegacies.network.Packets;
import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector3f;

import java.lang.reflect.Array;
import java.lang.reflect.Field;

import static net.scarab.lorienlegacies.autotest.LorienAutotest.*;

/**
 * VR (piece 10), played on Vivecraft's own headset-less test driver (NullVR), whose hands this scenario moves:
 * the menu in front of the player and choosing from it with the hand, and the fireball on the real hand.
 * "vrold" is the same through the link for older Vivecraft versions; "vrhands" is Flaming Hands on the real hand (piece 13).
 * Needs a Vivecraft jar: ./gradlew runAutotest -PautotestOnly=vr -Pvivecraft=/path/to/vivecraft.jar
 * Screenshots (the left eye) go to run-autotest/screenshots/vr_*.
 */
final class VrScenario {
    private static VrPose thrownFrom;
    private static Field oldLink;
    /** Where the test driver's head looks, in the room (degrees). */
    private static float headYaw;
    private static float headPitch;
    private static Vector2f pointerBefore;
    private static Vector3f facingBefore;
    private static VrPanel testPanel;
    private static float slowYaw;
    private static int stopped;
    private static int longestStop;
    private static boolean moving;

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

    /** Vivecraft's own "show body" setting, as the player set it (read between frames). */
    static boolean showBodySetting() {
        try {
            return (boolean) get(get(holder(), "vrSettings"), "shouldRenderSelf");
        } catch (ReflectiveOperationException e) {
            fail("Vivecraft's show body setting: " + e);
            return false;
        }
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

    /** The main hand held out in front, pointing straight ahead and {@code pitch} degrees up (down when negative). */
    static void aimHand(float pitch) {
        move(0, 0.22, 1.4, -0.3, 0.0F, pitch);
    }

    static void restHand() {
        move(0, 0.22, 1.4, -0.5, 0.0F, 20.0F);
    }

    static void turnHead(float yaw, float pitch) {
        headYaw = yaw;
        headPitch = pitch;
        move(2, 0, 1.62, 0, yaw, pitch);
    }

    private static double unit(Minecraft mc) {
        double extent = RadialMenu.layout(Legacies.data(mc.player)).outerRadius() + RadialMenu.OUTER_SIZE / 2.0 + 6.0;
        return Math.min(RadialMenu.VR_UNIT, RadialMenu.VR_REACH / extent);
    }

    /**
     * Points the hand, from low at the right of the body, at (x, y) of the menu's units: the menu flat, 1.2 blocks in
     * front of where the head looks (worked out here on its own, to check VrPanel).
     */
    static void pointAt(Minecraft mc, double x, double y) {
        double unit = unit(mc);
        double yaw = Math.toRadians(headYaw);
        double pitch = Math.toRadians(headPitch);
        Vec3 forward = new Vec3(-Math.cos(pitch) * Math.sin(yaw), Math.sin(pitch), -Math.cos(pitch) * Math.cos(yaw));
        Vec3 right = new Vec3(Math.cos(yaw), 0.0, -Math.sin(yaw));
        Vec3 up = right.cross(forward);
        Vec3 target = new Vec3(0.0, 1.62, 0.0).add(forward.scale(1.2)).add(right.scale(x * unit)).add(up.scale(-y * unit));
        Vec3 hand = new Vec3(0.22, 1.35, -0.3);
        Vec3 aim = target.subtract(hand).normalize();
        move(0, hand.x, hand.y, hand.z, (float) Math.toDegrees(Math.atan2(-aim.x, -aim.z)), (float) Math.toDegrees(Math.asin(aim.y)));
    }

    private static RadialMenu.Entry entry(Minecraft mc, Ability ability) {
        return RadialMenu.layout(Legacies.data(mc.player)).entries().stream()
                .filter(e -> e.ability() == ability).findFirst().orElseThrow();
    }

    private static void pointAt(Minecraft mc, Ability ability) {
        RadialMenu.Entry entry = entry(mc, ability);
        pointAt(mc, entry.x(), entry.y());
    }

    /** The hand is on this ability, and the pointer within a few units of its middle. */
    private static void onIcon(Minecraft mc, String what, Ability ability) {
        RadialMenu.Entry entry = entry(mc, ability);
        float off = RadialMenu.pointer().distance(entry.x(), entry.y());
        check(what + ": the hand is on " + ability.displayName().getString() + " (" + hovered() + ", the pointer " + fmt(off) + " units off its middle)",
                RadialMenu.hovered() != null && RadialMenu.hovered().ability() == ability && off < 8.0F);
    }

    private static void turnTheWorld(float degrees) {
        try {
            Object settings = get(holder(), "vrSettings");
            Field rotation = settings.getClass().getField("worldRotation");
            rotation.setFloat(settings, rotation.getFloat(settings) + degrees);
        } catch (ReflectiveOperationException e) {
            fail("turning with the stick: " + e);
        }
    }

    static void eyeShot(Minecraft mc, String name) {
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
            turnHead(0.0F, 0.0F);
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
        step("vr: point at Pyrokinesis", 0, mc -> pointAt(mc, Ability.LUMEN_PYROKINESIS));
        step("vr: on Fireball", 6, mc -> {
            onIcon(mc, "pointing at the menu", Ability.LUMEN_PYROKINESIS);
            eyeShot(mc, "vr_2_menu_fireball");
        });
        step("vr: point far off", 0, mc -> move(0, 0.3, 1.2, -0.3, -80.0F, 0.0F));
        step("vr: far off", 6, mc -> check("pointing far off is on nothing (" + hovered() + ")", RadialMenu.hovered() == null));
        // a small look aside: the menu stays where it is (the still zone)
        step("vr: point at Skin", 0, mc -> pointAt(mc, Ability.PONDUS_SKIN));
        step("vr: on Skin", 4, mc -> {
            onIcon(mc, "before the look aside", Ability.PONDUS_SKIN);
            pointerBefore = RadialMenu.pointer();
            turnHead(6.0F, 0.0F);
        });
        step("vr: looked a little aside", 10, mc -> check("a small look aside leaves the menu where it is (the pointer moved "
                + fmt(RadialMenu.pointer().distance(pointerBefore)) + " units)", RadialMenu.pointer().distance(pointerBefore) < 1.0F));
        // how it follows, frame by frame: a panel of its own, given exact frame times (100 a second)
        step("vr: a test panel", 0, mc -> {
            testPanel = new VrPanel();
            testPanel.placeInFront();
            turnHead(6.0F + 45.0F, 0.0F);
        });
        step("vr: follow frame by frame", 2, mc -> {
            Vector3f look = Vr.head().forward();
            float start = (float) Math.toDegrees(testPanel.facing().angle(look));
            float[] off = new float[101];
            for (int frame = 0; frame <= 100; frame++) {
                testPanel.follow(1000.0 + frame * 0.2); // 0.2 ticks: a hundredth of a second
                off[frame] = (float) Math.toDegrees(testPanel.facing().angle(look));
            }
            float first = start - off[1];
            float third = off[2] - off[3];
            boolean steady = true;
            for (int frame = 1; frame <= 100; frame++) {
                steady &= off[frame] <= off[frame - 1] + 0.05F; // an angle this small reads a few hundredths off
            }
            check("frame by frame, a " + fmt(start) + " degree look: it sets off gently (" + fmt(first) + " degrees in the first hundredth of a second, "
                    + fmt(third) + " in the third), after a twentieth " + fmt(start - off[5]) + " turned (was 20), never back or past the look", first < third && start - off[5] < 12.0F && steady);
            check("...in front again: " + fmt(off[33]) + " degrees off after a third of a second, " + fmt(off[100]) + " after a second", off[33] < 2.5F && off[100] < 0.1F);
        });
        // a big look aside, in the game: the menu comes along and is in front again
        step("vr: look far aside", 0, mc -> turnHead(45.0F, 0.0F));
        step("vr: looked far aside", 9, mc -> {
            float left = (float) Math.toDegrees(RadialMenu.vrFacing().angle(Vr.head().forward()));
            check("half a second after, it faces where the head looks (" + fmt(left) + " degrees off)", left < 1.5F);
            pointAt(mc, Ability.PONDUS_SKIN);
            eyeShot(mc, "vr_3_menu_followed_the_head");
        });
        step("vr: in front again", 3, mc -> onIcon(mc, "the menu came along with the head (pointing where Skin is in front of the head)", Ability.PONDUS_SKIN));
        // a slow, steady head turn: once it follows, it keeps following, never stopping and setting off again
        step("vr: start a slow turn", 0, mc -> {
            slowYaw = 45.0F;
            stopped = 0;
            longestStop = 0;
            moving = false;
            facingBefore = RadialMenu.vrFacing();
        });
        repeat("vr: turning slowly", 120, mc -> {
            slowYaw += 0.25F;
            turnHead(slowYaw, 0.0F);
            Vector3f now = RadialMenu.vrFacing();
            float moved = (float) Math.toDegrees(now.angle(facingBefore));
            facingBefore = now;
            stopped = moving && moved < 0.03F ? stopped + 1 : 0;
            longestStop = Math.max(longestStop, stopped);
            moving |= moved > 0.1F;
        });
        step("vr: turned slowly", 2, mc -> {
            float behind = (float) Math.toDegrees(RadialMenu.vrFacing().angle(Vr.head().forward()));
            check("a slow, steady head turn (5 degrees a second): once it follows, the menu never stops and sets off again (longest stop "
                    + longestStop + " ticks) and keeps up (" + fmt(behind) + " degrees behind)", moving && longestStop < 3 && behind < 2.5F);
        });
        // looking up: it comes along up too
        step("vr: look up", 0, mc -> turnHead(45.0F, 30.0F));
        step("vr: looked up", 10, mc -> pointAt(mc, Ability.LUMEN_PYROKINESIS));
        step("vr: up with it", 3, mc -> {
            onIcon(mc, "the menu came along up", Ability.LUMEN_PYROKINESIS);
            eyeShot(mc, "vr_3_menu_looking_up");
        });
        // turning with the stick (Vivecraft turns the world round you): it comes along too
        step("vr: look level", 0, mc -> turnHead(0.0F, 0.0F));
        step("vr: level", 10, mc -> pointerBefore = new Vector2f(Vr.head().forward().x, Vr.head().forward().z));
        step("vr: turn with the stick", 0, mc -> turnTheWorld(60.0F));
        step("vr: turned", 10, mc -> {
            Vector3f now = Vr.head().forward();
            float turned = (float) Math.toDegrees(Math.abs(Math.atan2(now.x * pointerBefore.y - now.z * pointerBefore.x, now.x * pointerBefore.x + now.z * pointerBefore.y)));
            check("the stick turned the player (" + fmt(turned) + " degrees)", Math.abs(turned - 60.0F) < 5.0F);
            pointAt(mc, Ability.LUMEN_PYROKINESIS);
        });
        step("vr: after the stick", 3, mc -> {
            onIcon(mc, "the menu came along with the stick turn", Ability.LUMEN_PYROKINESIS);
            turnTheWorld(-60.0F);
        });
        step("vr: back", 10, mc -> pointAt(mc, Ability.LUMEN_PYROKINESIS));
        step("vr: let go of the key", 6, mc -> LorienLegaciesClient.RADIAL_MENU.setDown(false));
        step("vr: the menu is shut", 2, mc -> check("letting go shuts the menu", !RadialMenu.isOpen()));
        waitUntil("vr: letting go on Pyrokinesis chose it", 60, mc -> Legacies.data(mc.player).isOn(Ability.LUMEN_PYROKINESIS));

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

    /** Flaming Hands in VR (piece 13): its fire grows over the real hand and stays there, the sword it holds not drawn. */
    static void buildHands() {
        step("vrhands: set up", 20, mc -> {
            mc.options.hideGui = false;
            server(mc, (level, player) -> {
                buildRange(level, player, 24);
                Legacies.data(player).add(Legacy.LUMEN);
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_SWORD));
            });
        });
        waitUntil("vrhands: Lumen reaches the client", 200, mc -> Legacies.data(mc.player).has(Legacy.LUMEN));
        step("vrhands: playing in VR", 40, mc -> {
            check("the mod sees that Vivecraft is in VR", Vr.active());
            restHand();
            turnHead(0.0F, 0.0F);
        });
        step("vrhands: sword shot", 10, mc -> {
            check("the hand holds its sword, drawn", !HandEffects.bareInVr(mc.player, InteractionHand.MAIN_HAND));
            eyeShot(mc, "vrhands_1_sword");
        });
        step("vrhands: switch on", 0, mc -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(
                new Packets.Choose(Ability.LUMEN_PYROKINESIS.id)));
        waitUntil("vrhands: lit", 20, mc -> Legacies.data(mc.player).burningHand);
        for (int i = 0; i < 10; i++) {
            int shot = i;
            step("vrhands: grow shot " + i, 0, mc -> eyeShot(mc, String.format("vrhands_2_grow_%02d", shot)));
        }
        step("vrhands: held", 5, mc -> {
            check("the burning hand is bare: its sword is not drawn", HandEffects.bareInVr(mc.player, InteractionHand.MAIN_HAND));
            eyeShot(mc, "vrhands_3_held");
        });
        step("vrhands: hand raised", 0, mc -> move(0, 0.12, 1.6, -0.55, 10.0F, 70.0F));
        step("vrhands: raised shot", 5, mc -> eyeShot(mc, "vrhands_3_held_raised"));
        step("vrhands: hand forward", 0, mc -> move(0, 0.1, 1.5, -0.6, 0.0F, 0.0F));
        step("vrhands: forward shot", 5, mc -> eyeShot(mc, "vrhands_3_held_forward"));
        step("vrhands: switch off", 0, mc -> {
            restHand();
            net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new Packets.Choose(Ability.LUMEN_PYROKINESIS.id));
        });
        waitUntil("vrhands: out", 20, mc -> !Legacies.data(mc.player).burningHand);
        step("vrhands: sword back", 10, mc -> {
            check("out, the hand holds its sword again", !HandEffects.bareInVr(mc.player, InteractionHand.MAIN_HAND));
            eyeShot(mc, "vrhands_4_sword_back");
        });
    }

    private static java.util.List<? extends net.minecraft.world.entity.Entity> balls(Minecraft mc) {
        return mc.level.getEntitiesOfClass(LumenFireball.class, new AABB(mc.player.blockPosition()).inflate(60));
    }
}
