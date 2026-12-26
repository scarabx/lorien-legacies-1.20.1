package net.scarab.lorienlegacies.autotest;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.client.fire.BlockFlames;
import net.scarab.lorienlegacies.client.fire.BodyFire;
import net.scarab.lorienlegacies.client.light.FireLight;
import net.scarab.lorienlegacies.content.LumenFireball;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;
import net.scarab.lorienlegacies.network.Packets;

import static net.scarab.lorienlegacies.autotest.LorienAutotest.*;

/**
 * "firelight" (piece 24, the user: "everything must make light. And the more dramatic, the more light ... just around
 * you. It shouldn't be better than night vision"). In a closed stone room (no daylight): nothing is lit; the burning
 * hand lights a little round the hand; Human Fireball much more and further, but nothing 7 blocks off; the same view
 * with Night Vision is brighter still; out again, nothing is lit; a fireball in flight lights its way, its blast
 * flashes and dies away, and the planks it set burning glow. The pictures prove the blocks were redrawn with the
 * light. Screenshots: run-autotest/screenshots/firelight_*.
 */
final class FireLightScenario {
    private static final InputConstants.Key LEFT = InputConstants.Type.MOUSE.getOrCreate(0);
    private static final InputConstants.Key RIGHT = InputConstants.Type.MOUSE.getOrCreate(1);
    /** The room's far wall (planks in front of stone), blocks ahead of you. */
    private static final int FAR_WALL = 11;
    private static double dark;
    private static double hand;
    private static double human;
    private static int handAt3;
    private static int flyingMost;
    private static int blastMost;
    private static Vec3 ballLast;
    private static boolean ballSeen;

    private FireLightScenario() {
    }

    private static void press(InputConstants.Key key) {
        KeyMapping.set(key, true);
        KeyMapping.click(key);
    }

    private static void releaseMouse() {
        KeyMapping.set(LEFT, false);
        KeyMapping.set(RIGHT, false);
    }

    /** The same view every time it is measured: ahead and down at the floor and the far wall, no hand or HUD. */
    private static void view(Minecraft mc) {
        mc.options.hideGui = true;
        mc.player.setYRot(0.0F);
        mc.player.setXRot(30.0F);
    }

    /** How bright the picture is on average, 0 to 255. */
    private static double brightness(Minecraft mc) {
        try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            long sum = 0;
            long n = 0;
            for (int y = 0; y < image.getHeight(); y += 3) {
                for (int x = 0; x < image.getWidth(); x += 3) {
                    int p = image.getPixelRGBA(x, y);
                    sum += (p & 0xFF) + (p >> 8 & 0xFF) + (p >> 16 & 0xFF);
                    n += 3;
                }
            }
            return sum / (double) n;
        }
    }

    /**
     * Where the thrown fireball bursts: on the planks of the far wall, in its line of flight. Not where the client last
     * saw it, which can lag a block or two behind.
     */
    private static Vec3 hit() {
        return new Vec3(origin.getX() + 0.5, origin.getY() + 1.4, origin.getZ() + FAR_WALL - 0.5);
    }

    /** The light from fire at {@code at}, {@code blocks} further along +z. */
    private static int lightAt(Vec3 at, double blocks) {
        return FireLight.at(BlockPos.containing(at.add(0.0, 0.0, blocks)));
    }

    /** The brightest light from fire in the cube {@code r} blocks round {@code at}. */
    private static int most(Vec3 at, int r) {
        int best = 0;
        BlockPos c = BlockPos.containing(at);
        for (BlockPos pos : BlockPos.betweenClosed(c.offset(-r, -r, -r), c.offset(r, r, r))) {
            best = Math.max(best, FireLight.at(pos));
        }
        return best;
    }

    /** Human Fireball leaves the game's own fire where you stood: put out, so only Lumen's own fire lights the room. */
    private static void clearFires(ServerLevel level) {
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-5, 0, -5), origin.offset(5, 5, FAR_WALL))) {
            if (level.getBlockState(pos).is(Blocks.FIRE)) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            }
        }
    }

    static void build() {
        run("firelight");
    }

    /** The same with Sodium, which builds the world's blocks itself (run with -Psodium). */
    static void buildSodium() {
        step("firelightsodium: Sodium is in", 0, mc -> check("Sodium is loaded (run with -Psodium)",
                net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("sodium")));
        run("firelightsodium");
    }

    private static void run(String who) {
        step(who + ": set up", 5, mc -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            server(mc, (level, player) -> {
                buildRange(level, player, 20);
                // a closed stone room: no daylight inside
                for (int dx = -6; dx <= 6; dx++) {
                    for (int dz = -6; dz <= FAR_WALL + 1; dz++) {
                        for (int dy = -1; dy <= 6; dy++) {
                            boolean shell = dy == -1 || dy == 6 || Math.abs(dx) == 6 || dz == -6 || dz == FAR_WALL + 1;
                            level.setBlock(origin.offset(dx, dy, dz), shell ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
                        }
                    }
                }
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dy = 0; dy <= 3; dy++) {
                        level.setBlock(origin.offset(dx, dy, FAR_WALL), Blocks.OAK_PLANKS.defaultBlockState(), 2);
                    }
                }
                Legacies.data(player).add(Legacy.LUMEN);
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, 30.0F);
            });
        });
        waitUntil(who + ": Lumen on the client", 200, mc -> Legacies.data(mc.player).has(Legacy.LUMEN));
        step(who + ": the room settles", 60, mc -> view(mc));
        step(who + ": dark", 3, mc -> {
            check("no fire lights anything yet (" + FireLight.count() + ")", FireLight.count() == 0);
            dark = brightness(mc);
            screenshot(mc, who + "_0_dark");
        });

        // --- the burning hand: a little light, round the hand
        step(who + ": choose Pyrokinesis", 0, mc -> ClientPlayNetworking.send(new Packets.Choose(Ability.LUMEN_PYROKINESIS.id)));
        waitUntil(who + ": the hand burns", 60, mc -> Legacies.data(mc.player).burningHand);
        step(who + ": the hand alight", 25, mc -> view(mc));
        step(who + ": lit by the hand", 3, mc -> {
            Vec3 at = BodyFire.handPosition(mc.player, 1.0F);
            int there = lightAt(at, 0.0);
            handAt3 = lightAt(at, 3.0);
            check("the burning hand lights round it (" + there + " at it)", there >= 8 && there <= 9);
            check("a little, 3 blocks off (" + handAt3 + ")", handAt3 >= 1 && handAt3 <= 3);
            check("and nothing 5 blocks off (" + lightAt(at, 5.0) + ")", lightAt(at, 5.0) == 0);
            hand = brightness(mc);
            check("the room is lit by it (brightness " + fmt(dark) + " dark, " + fmt(hand) + " with the burning hand)", hand > dark + 1.0);
            screenshot(mc, who + "_1_hand");
        });

        // --- Human Fireball: much more light, further, still only round you
        step(who + ": left click", 0, mc -> press(LEFT));
        step(who + ": right click", 1, mc -> press(RIGHT));
        step(who + ": let go", 2, mc -> releaseMouse());
        step(who + ": alight all over", BodyFire.CLIMB_TICKS + 30, mc -> server(mc, (level, player) -> clearFires(level)));
        step(who + ": look again", 15, mc -> view(mc));
        step(who + ": lit by Human Fireball", 3, mc -> {
            check("Human Fireball is lit (" + fmt(BodyFire.progress(mc.player, 1.0F)) + ")", BodyFire.progress(mc.player, 1.0F) >= 1.0F);
            Vec3 body = mc.player.getBoundingBox().getCenter();
            int there = lightAt(body, 0.0);
            int at3 = lightAt(body, 3.0);
            check("Human Fireball lights you as brightly as can be (" + there + ")", there == 15);
            check("3 blocks off still well lit (" + at3 + "), far more than by the burning hand (" + handAt3 + ")", at3 >= 7 && at3 > handAt3 + 3);
            check("and nothing 7 blocks off: just around you (" + lightAt(body, 7.0) + ")", lightAt(body, 7.0) == 0);
            human = brightness(mc);
            check("the room far brighter than by the hand (brightness " + fmt(hand) + " hand, " + fmt(human) + " Human Fireball)", human > hand + 2.0);
            screenshot(mc, who + "_2_human_fireball");
        });
        step(who + ": Night Vision for a moment", 0, mc -> mc.player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 400, 0, false, false)));
        step(who + ": with Night Vision", 4, mc -> {
            double vision = brightness(mc);
            check("Night Vision is brighter than Human Fireball's light (" + fmt(vision) + " against " + fmt(human) + ")", vision > human + 2.0);
            screenshot(mc, who + "_3_night_vision");
            mc.player.removeEffect(MobEffects.NIGHT_VISION);
        });

        // --- out again: nothing lit
        step(who + ": left click again", 2, mc -> press(LEFT));
        step(who + ": right click again", 1, mc -> press(RIGHT));
        step(who + ": let go again", 2, mc -> releaseMouse());
        step(who + ": Human Fireball out", BodyFire.CLIMB_TICKS + 15, mc -> {
            check("Human Fireball is out (" + fmt(BodyFire.progress(mc.player, 1.0F)) + ")", BodyFire.progress(mc.player, 1.0F) <= 0.0F);
            check("its light went with it (" + lightAt(mc.player.getBoundingBox().getCenter(), 0.0) + ")",
                    lightAt(mc.player.getBoundingBox().getCenter(), 0.0) <= 9);
            ClientPlayNetworking.send(new Packets.Choose(Ability.LUMEN_PYROKINESIS.id));
        });
        waitUntil(who + ": the hand out", 60, mc -> !Legacies.data(mc.player).burningHand);
        step(who + ": all out", 20, mc -> {
            server(mc, (level, player) -> clearFires(level));
            check("nothing lit once every fire is out (" + FireLight.count() + " fires)", FireLight.count() == 0);
            check("not a block lit round you", most(mc.player.position(), 4) == 0);
        });

        // --- a fireball flies down the room: its light goes with it; it bursts on the planks
        step(who + ": throw", 0, mc -> {
            flyingMost = 0;
            blastMost = 0;
            ballSeen = false;
            ballLast = null;
            server(mc, (level, player) -> level.addFreshEntity(LumenFireball.thrown(player,
                    new Vec3(origin.getX() + 0.5, origin.getY() + 1.4, origin.getZ() + 1.5), new Vec3(0.0, 0.0, 0.6), 1.0F)));
        });
        for (int k = 0; k < 40; k++) {
            step(who + ": flying " + k, 0, mc -> {
                LumenFireball ball = null;
                for (Entity entity : mc.level.entitiesForRendering()) {
                    if (entity instanceof LumenFireball b) {
                        ball = b;
                    }
                }
                if (ball != null) {
                    ballSeen = true;
                    ballLast = ball.position();
                    flyingMost = Math.max(flyingMost, FireLight.at(BlockPos.containing(ball.position())));
                } else if (ballLast != null) {
                    blastMost = Math.max(blastMost, most(hit(), 3));
                }
            });
        }
        step(who + ": burst", 0, mc -> {
            check("a fireball was thrown", ballSeen);
            check("a fireball in flight lights its way (" + flyingMost + ")", flyingMost >= 11 && flyingMost <= 12);
            // the flash starts at 15 and fades every tick: a busy game can read it a tick or two late
            check("its blast flashes brighter than the fireball in flight (" + blastMost + " against " + flyingMost + ")",
                    blastMost >= 13 && blastMost > flyingMost);
            screenshot(mc, who + "_4_burning");
        });
        step(who + ": the flash gone", 20, mc -> {
            int now = ballLast == null ? 99 : most(hit(), 3);
            check("the flash has died away; what still glows is the fire it lit (" + now + ")", now <= 12);
            boolean burns = false;
            int glow = 0;
            for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-2, 0, FAR_WALL), origin.offset(2, 3, FAR_WALL))) {
                if (BlockFlames.burning(pos)) {
                    burns = true;
                    glow = Math.max(glow, FireLight.at(pos));
                }
            }
            check("the planks burn", burns);
            check("and the burning planks glow (" + glow + ")", glow >= 11);
            mc.options.hideGui = false;
        });
    }
}
