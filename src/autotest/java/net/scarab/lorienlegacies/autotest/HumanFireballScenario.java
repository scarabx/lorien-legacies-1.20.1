package net.scarab.lorienlegacies.autotest;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.scarab.lorienlegacies.ability.BlockFire;
import net.scarab.lorienlegacies.ability.Incineration;
import net.scarab.lorienlegacies.client.body.OwnBody;
import net.scarab.lorienlegacies.client.fire.BodyFire;
import net.scarab.lorienlegacies.client.vr.Vr;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;
import net.scarab.lorienlegacies.network.Packets;
import net.scarab.lorienlegacies.stamina.StaminaRules;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.ability.Telekinesis;
import net.scarab.lorienlegacies.client.vr.VrPose;

import static net.scarab.lorienlegacies.autotest.LorienAutotest.*;

/**
 * Piece 20: Human Fireball is part of Pyrokinesis. Left and right click together (either first) lights it: the
 * fireball the left click began is taken back with its stamina, you burn, the flames climb from the feet over the
 * body's shape, and (flat screen) the view tilts down to watch them on your own body (OwnBody, its arms shown looking
 * down) and is given back; crouching, the flames stay on the body; it is saved with the player and goes out on death
 * (piece 21); together again puts it out. A right click
 * on its own still works its right-click ability. The burning hand sets a block it hits burning, and its fire creeps
 * onto a mob it hits. In VR the same, with the view never moved.
 * Screenshots go to run-autotest/screenshots/humanfireball_*.
 */
final class HumanFireballScenario {
    private static final InputConstants.Key LEFT = InputConstants.Type.MOUSE.getOrCreate(0);
    private static final InputConstants.Key RIGHT = InputConstants.Type.MOUSE.getOrCreate(1);
    private static float staminaBefore;
    private static final Mob[] grabbed = new Mob[1];
    private static final java.util.List<Float> IGNITES = new java.util.ArrayList<>();
    private static boolean listening;
    private static Mob pig;

    private HumanFireballScenario() {
    }

    private static LegacyData clientData(Minecraft mc) {
        return Legacies.data(mc.player);
    }

    private static void press(InputConstants.Key key) {
        KeyMapping.set(key, true);
        KeyMapping.click(key);
    }

    /** Human Fireball leaves fire where you stood; standing in it sets you alight as any fire does. */
    private static void clearFires(net.minecraft.server.level.ServerLevel level) {
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-3, 0, -3), origin.offset(3, 2, 3))) {
            if (level.getBlockState(pos).is(Blocks.FIRE)) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            }
        }
    }

    /** {@code blocks} ahead of the player's feet, along the way it faces (level). */
    private static net.minecraft.world.phys.Vec3 ahead(net.minecraft.server.level.ServerPlayer player, double blocks) {
        double yaw = Math.toRadians(player.getYRot());
        return new net.minecraft.world.phys.Vec3(origin.getX() + 0.5 - Math.sin(yaw) * blocks, origin.getY(), origin.getZ() + 0.5 + Math.cos(yaw) * blocks);
    }

    private static void releaseMouse() {
        KeyMapping.set(LEFT, false);
        KeyMapping.set(RIGHT, false);
    }

    static void build() {
        run("humanfireball", false);
    }

    static void buildVr() {
        run("humanfireballvr", true);
    }

    private static void run(String who, boolean vr) {
        BlockPos[] planks = new BlockPos[1];
        step(who + ": set up", 5, mc -> {
            if (!listening) {
                listening = true;
                mc.getSoundManager().addListener((sound, events) -> {
                    if (sound.getLocation().equals(net.scarab.lorienlegacies.content.ModContent.LUMEN_IGNITE.getLocation())) {
                        IGNITES.add(sound.getPitch());
                    }
                });
            }
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui = false;
            server(mc, (level, player) -> {
                buildRange(level, player, 20);
                LegacyData data = Legacies.data(player);
                data.add(Legacy.LUMEN);
                data.add(Legacy.TELEKINESIS);
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                planks[0] = origin.offset(0, 1, 2);
                // look up at the sky: a left click there is a fireball, which the both-click takes back
                player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, -60.0F);
            });
        });
        waitUntil(who + ": Lumen on the client", 200, mc -> clientData(mc).has(Legacy.LUMEN));
        if (vr) {
            step(who + ": in VR", 10, mc -> {
                check("the mod sees that Vivecraft is in VR", Vr.active());
                VrScenario.restHand();
                VrScenario.turnHead(0.0F, -50.0F);
            });
        }
        step(who + ": choose Pyrokinesis and Grab", 0, mc -> {
            ClientPlayNetworking.send(new Packets.Choose(Ability.LUMEN_PYROKINESIS.id));
            ClientPlayNetworking.send(new Packets.Choose(Ability.TELEKINESIS_GRAB.id));
        });
        waitUntil(who + ": the hand burns", 40, mc -> clientData(mc).burningHand);
        step(who + ": the menu has no Human Fireball of its own", 10, mc -> {
            check("Human Fireball is no ability of its own any more", Ability.byId("lumen.human_fireball") == null);
            server(mc, (level, player) -> staminaBefore = Legacies.data(player).stamina());
        });

        // --- left, then right a tick later: together
        step(who + ": left click", 0, mc -> press(LEFT));
        step(who + ": right click", 1, mc -> press(RIGHT));
        int[] armsBefore = new int[1];
        int[] vrBefore = new int[1];
        step(who + ": let go", 2, mc -> {
            releaseMouse();
            armsBefore[0] = OwnBody.armsDrawnCount();
            vrBefore[0] = OwnBody.vrDrawnCount();
        });
        for (int i = 0; i < 9; i++) {
            int shot = i;
            step(who + ": climbing " + i, 3, mc -> {
                if (!vr && shot == 2) {
                    check("the view tilts down to watch (pitch " + fmt(mc.player.getXRot()) + ")", mc.player.getXRot() > 60.0F);
                    check("the mouse does not turn the view meanwhile", BodyFire.tilting());
                }
                if (!vr && shot == 4) {
                    check("looking down, your body's own arms are drawn (" + (OwnBody.armsDrawnCount() - armsBefore[0]) + " frames)",
                            OwnBody.armsDrawnCount() > armsBefore[0]);
                    check("...and the first-person hands are away", OwnBody.handsAway(1.0F) >= 1.0F);
                }
                if (vr) {
                    VrScenario.eyeShot(mc, String.format("%s_1_climb_%d", who, shot));
                } else {
                    screenshot(mc, String.format("%s_1_climb_%d", who, shot));
                }
            });
        }
        step(who + ": lit", 0, mc -> {
            check("lit on the client", clientData(mc).humanFireball);
            check("the flames have climbed over the whole body (" + fmt(BodyFire.progress(mc.player, 1.0F)) + ")",
                    BodyFire.progress(mc.player, 1.0F) >= 1.0F);
            check("the game's own fire is hidden on you", BodyFire.hidesVanillaFire(mc.player));
            if (vr) {
                check("VR: Vivecraft draws your body in the headset, asked by the mod (" + (OwnBody.vrDrawnCount() - vrBefore[0]) + " times)",
                        OwnBody.vrDrawnCount() > vrBefore[0]);
                check("VR: Vivecraft's own show body setting is given back after each frame (still off)", !VrScenario.showBodySetting());
                check("VR: outside the eyes' drawing you are still on fire to the game", mc.player.isOnFire());
            } else {
                check("your body shows in first person", OwnBody.shown());
            }
            server(mc, (level, player) -> {
                LegacyData data = Legacies.data(player);
                check("lit on the server", data.humanFireball && data.humanFireballBurning);
                check("you burn", player.isOnFire());
                check("the fireball the left click began is gone", !data.fireball.active());
                check("its stamina came back (" + fmt(staminaBefore) + " -> " + fmt(data.stamina()) + ")",
                        data.stamina() > staminaBefore - StaminaRules.FIREBALL * 0.5F);
                check("Grab did not go off (Pyrokinesis still chosen, nothing held)", data.isOn(Ability.LUMEN_PYROKINESIS) && data.hold == null);
                // saved with the player: still lit when you come back to the world (piece 21)
                LegacyData saved = new LegacyData();
                saved.load(player.saveWithoutId(new net.minecraft.nbt.CompoundTag()).getCompound(LegacyData.KEY));
                check("Human Fireball is saved with the player (still lit after leaving and coming back)", saved.humanFireball);
                LegacyData reborn = new LegacyData();
                reborn.copyFrom(data, false);
                check("a fresh body after death is not alight", !reborn.humanFireball);
                LegacyData fromEnd = new LegacyData();
                fromEnd.copyFrom(data, true);
                check("coming back from the End it is still lit", fromEnd.humanFireball);
            });
        });
        if (!vr) {
            step(who + ": the view is given back", 20, mc -> {
                check("the tilt is over", !BodyFire.tilting());
                check("the view is back where it was (pitch " + fmt(mc.player.getXRot()) + ")", mc.player.getXRot() < -45.0F);
                mc.player.setXRot(82.0F);
            });
            step(who + ": looking down", 3, mc -> {
                // your own body: the skin of fire on the legs, the body and the arms (looking down it shows them), never the head
                check("looking down, the fire's skin lies on your legs, body and arms, not the head (" + BodyFire.skinnedParts() + " parts)",
                        BodyFire.skinnedParts() == 5);
                screenshot(mc, who + "_2_look_down");
            });
            // bending forward: the flames stay on the body
            step(who + ": crouch", 0, mc -> KeyMapping.set(mc.options.keyShift.getDefaultKey(), true));
            step(who + ": crouching, looking down", 8, mc -> screenshot(mc, who + "_2_crouch_down"));
            step(who + ": crouching, from the side", 0, mc -> {
                mc.player.setXRot(10.0F);
                mc.player.setYRot(mc.player.getYRot() + 90.0F);
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            });
            step(who + ": crouching, side shot", 4, mc -> {
                screenshot(mc, who + "_3_crouch_side");
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.player.setYRot(mc.player.getYRot() - 90.0F);
                KeyMapping.set(mc.options.keyShift.getDefaultKey(), false);
            });
            step(who + ": third person", 0, mc -> {
                mc.player.setXRot(10.0F);   // level first: looking down, the front camera would sit in the ground
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            });
            step(who + ": third person shot", 4, mc -> {
                mc.player.setXRot(10.0F);
                check("seen from outside, the fire's skin covers every part: legs, body, arms, head (" + BodyFire.skinnedParts() + " parts)",
                        BodyFire.skinnedParts() == 6);
                screenshot(mc, who + "_3_front");
            });
            step(who + ": third person back", 0, mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
            step(who + ": third person back shot", 4, mc -> screenshot(mc, who + "_3_back"));
            step(who + ": first person again", 0, mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        } else {
            step(who + ": all over, in the eye", 4, mc -> {
                // Vivecraft's body: the skin of fire on its legs, body and arms (reaching to the controllers), no head
                check("VR: the fire's skin lies on your legs, body and arms, not the head (" + BodyFire.skinnedParts() + " parts)",
                        BodyFire.skinnedParts() == 5);
                VrScenario.eyeShot(mc, who + "_2_all_over");
            });
            // looking down at the body Vivecraft draws: the flames on its legs, body and arms
            step(who + ": look straight down", 0, mc -> VrScenario.turnHead(0.0F, -80.0F));
            step(who + ": looking down, in the eye", 6, mc -> VrScenario.eyeShot(mc, who + "_2_look_down"));
            step(who + ": the hand held out", 0, mc -> VrScenario.aimHand(-20.0F));
            step(who + ": the arm, in the eye", 6, mc -> VrScenario.eyeShot(mc, who + "_2_arm"));
            // the key turns it off in VR too: then Vivecraft is not asked to draw your body
            int[] drawn = new int[1];
            step(who + ": body off", 2, mc -> OwnBody.setEnabled(false));
            step(who + ": body off, counted", 0, mc -> drawn[0] = OwnBody.vrDrawnCount());
            step(who + ": body off, in the eye", 4, mc -> {
                check("VR: with the body off, Vivecraft does not draw it", OwnBody.vrDrawnCount() == drawn[0]);
                VrScenario.eyeShot(mc, who + "_2_body_off");
                OwnBody.setEnabled(true);
                VrScenario.restHand();
                VrScenario.turnHead(0.0F, -50.0F);
            });
        }

        // --- mobs touching you: Lumen's fire reaches out from the body, they burn to ash (a blaze too, fire or not)
        Mob[] touchers = new Mob[2];
        step(who + ": a zombie and a blaze beside you", 0, mc -> server(mc, (level, player) -> {
            check("still lit before the mobs come (at " + player.position() + ")", Legacies.data(player).humanFireball);
            // beside where you really stand (in VR the room moves you off the teleport)
            net.minecraft.world.phys.Vec3 me = player.position();
            double yaw = Math.toRadians(player.getYRot());
            touchers[0] = EntityType.ZOMBIE.create(level);
            touchers[1] = EntityType.BLAZE.create(level);
            touchers[0].moveTo(me.x - Math.sin(yaw) * 0.9, me.y, me.z + Math.cos(yaw) * 0.9, 0.0F, 0.0F);
            touchers[1].moveTo(me.x + 0.9, me.y, me.z, 0.0F, 0.0F);
            for (Mob mob : touchers) {
                mob.setNoAi(true);
                level.addFreshEntity(mob);
            }
        }));
        step(who + ": the touch, shot", 3, mc -> {
            if (vr) {
                VrScenario.eyeShot(mc, who + "_2_touch");
            } else {
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            }
        });
        if (!vr) {
            step(who + ": the touch from the front", 3, mc -> {
                screenshot(mc, who + "_2_touch");
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            });
        }
        step(who + ": they burned", 4, mc -> server(mc, (level, player) -> {
            check("a zombie touching you burns to ash with Lumen's fire", Incineration.kind(touchers[0]) == Incineration.ASH);
            check("a blaze touching you burns to ash too (no fire immunity)", Incineration.kind(touchers[1]) == Incineration.ASH);
        }));
        step(who + ": the ash gone", 60, mc -> server(mc, (level, player) -> {
            check("both are gone", !touchers[0].isAlive() && !touchers[1].isAlive());
            // what they dropped (a blaze rod) would be picked up into the hand, and the burning hand is a bare one
            player.getInventory().clearContent();
            level.getEntities(EntityType.ITEM, new AABB(origin).inflate(8.0), item -> true).forEach(net.minecraft.world.entity.Entity::discard);
        }));

        // --- the trail: the ground you leave burns with Lumen's fire and chars; what grows there burns to ash
        step(who + ": a grassy path", 0, mc -> server(mc, (level, player) -> {
            for (int dz = 0; dz <= 3; dz++) {
                level.setBlock(origin.offset(0, -1, dz), Blocks.GRASS_BLOCK.defaultBlockState(), 3);
            }
            level.setBlock(origin.offset(0, 0, 1), Blocks.GRASS.defaultBlockState(), 3);
            Legacies.data(player).setStamina(StaminaRules.MAX);
        }));
        for (int dz = 1; dz <= 3; dz++) {
            int to = dz;
            step(who + ": walk to " + dz, 3, mc -> server(mc, (level, player) ->
                    player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5 + to, player.getYRot(), player.getXRot())));
        }
        step(who + ": the path burns", 6, mc -> server(mc, (level, player) -> {
            check("still lit on the path (at " + player.position() + ", stamina " + Legacies.data(player).stamina() + ")",
                    Legacies.data(player).humanFireball);
            // burning, or already charred (it catches a moment after you leave it, and burns 2 to 4 seconds)
            java.util.function.Predicate<BlockPos> caught = pos -> BlockFire.burning(level, pos)
                    || level.getBlockState(pos).is(net.scarab.lorienlegacies.content.ModContent.CHARRED_EARTH);
            check("the trail: the ground you left burns with Lumen's fire", caught.test(origin.below()) && caught.test(origin.offset(0, -1, 1)));
            check("the trail: the grass you walked through burns", BlockFire.burning(level, origin.offset(0, 0, 1))
                    || level.getBlockState(origin.offset(0, 0, 1)).isAir());
            boolean vanillaFire = false;
            for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-3, -1, -3), origin.offset(3, 2, 6))) {
                vanillaFire |= level.getBlockState(pos).is(Blocks.FIRE);
            }
            check("the trail: no vanilla fire", !vanillaFire);
            check("the trail: not where you stand", !BlockFire.burning(level, origin.offset(0, -1, 3)));
        }));
        step(who + ": the path burning, shot", 6, mc -> {
            if (vr) {
                VrScenario.eyeShot(mc, who + "_3_trail");
            } else {
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
        });
        if (!vr) {
            step(who + ": the trail from behind", 4, mc -> {
                screenshot(mc, who + "_3_trail");
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            });
        }
        step(who + ": the path charred", 80, mc -> server(mc, (level, player) -> {
            check("the trail: the ground chars (" + level.getBlockState(origin.below()).getBlock() + ")",
                    level.getBlockState(origin.below()).is(net.scarab.lorienlegacies.content.ModContent.CHARRED_EARTH));
            player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, player.getYRot(), player.getXRot());
        }));

        // --- right, then left: out again
        step(who + ": right click to put out", 0, mc -> {
            IGNITES.clear();
            press(RIGHT);
        });
        step(who + ": left click to put out", 2, mc -> press(LEFT));
        step(who + ": let go again", 1, mc -> releaseMouse());
        // what stays: standing in the fire it left lights you as any fire does (as before piece 20), so step out of it
        step(who + ": step out of its fire", 2, mc -> server(mc, (level, player) -> {
            clearFires(level);
            player.clearFire();
        }));
        for (int i = 0; i < 3; i++) {
            int shot = i;
            step(who + ": going out " + i, 5, mc -> {
                if (vr) {
                    VrScenario.eyeShot(mc, String.format("%s_4_out_%d", who, shot));
                } else {
                    screenshot(mc, String.format("%s_4_out_%d", who, shot));
                }
            });
        }
        step(who + ": out", 20, mc -> {
            check("going out it plays the rush of fire, lower (" + IGNITES + ")", IGNITES.stream().anyMatch(p -> p < 0.9F));
            check("out on the client", !clientData(mc).humanFireball && BodyFire.progress(mc.player, 1.0F) <= 0.0F);
            check(vr ? "VR: your body still shown (by Vivecraft)" : "your body still shows in first person (it always does)",
                    vr ? OwnBody.shownInVr() : OwnBody.shown());
            server(mc, (level, player) -> {
                LegacyData data = Legacies.data(player);
                check("out on the server", !data.humanFireball);
                check("the fire on you went out", !player.isOnFire());
                check("Pyrokinesis is still chosen", data.isOn(Ability.LUMEN_PYROKINESIS));
            });
        });

        // --- a right click on its own still works Grab (Telekinesis, piece 23), a few ticks later: a zombie where you aim
        step(who + ": something to grab", 5, mc -> {
            Vec3 eye;
            Vec3 look;
            VrPose hand = Vr.hand(InteractionHand.MAIN_HAND);
            if (hand != null) {
                eye = hand.position();
                look = new Vec3(hand.forward());
            } else {
                eye = mc.player.getEyePosition();
                look = mc.player.getViewVector(1.0F);
            }
            Vec3 at = eye.add(look.scale(3.0));
            server(mc, (level, player) -> {
                Mob mob = EntityType.ZOMBIE.create(level);
                mob.setNoAi(true);
                mob.moveTo(at.x, at.y - 1.0, at.z, 180.0F, 0.0F);
                level.addFreshEntity(mob);
                grabbed[0] = mob;
            });
        });
        step(who + ": right click alone", 0, mc -> press(RIGHT));
        step(who + ": let go of it", 1, mc -> releaseMouse());
        step(who + ": it grabbed", 8, mc -> server(mc, (level, player) -> {
            Telekinesis.Hold hold = Legacies.data(player).hold;
            check("Grab went off on its own right click: the zombie is held", hold != null && hold.entity() == grabbed[0]);
            Telekinesis.release(player);
            grabbed[0].discard();
        }));

        // --- the burning hand on a block: it catches
        step(who + ": face the planks", 0, mc -> server(mc, (level, player) -> {
            Legacies.data(player).setStamina(StaminaRules.MAX);
            staminaBefore = StaminaRules.MAX;
            // two blocks ahead of the way you face (in VR the room decides that, not the teleport)
            planks[0] = BlockPos.containing(ahead(player, 2.0).add(0.0, 1.0, 0.0));
            level.setBlock(planks[0], Blocks.OAK_PLANKS.defaultBlockState(), 3);
            float yaw = player.getYRot();
            player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, yaw, 15.0F);
        }));
        if (vr) {
            step(who + ": head level, the hand on the planks", 0, mc -> {
                VrScenario.turnHead(0.0F, -10.0F);
                VrScenario.aimHand(0.0F);
            });
        }
        waitUntil(who + ": the crosshair is on the planks", 40, mc -> mc.hitResult instanceof BlockHitResult hit
                && hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(planks[0]));
        step(who + ": hit the planks", 0, mc -> press(LEFT));
        step(who + ": let go of the planks", 1, mc -> releaseMouse());
        for (int i = 0; i < 4; i++) {
            int shot = i;
            step(who + ": creeping onto the block " + i, 1, mc -> {
                if (vr) {
                    VrScenario.eyeShot(mc, String.format("%s_5_block_%d", who, shot));
                } else {
                    screenshot(mc, String.format("%s_5_block_%d", who, shot));
                }
            });
        }
        step(who + ": the block burns", 12, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            check("the planks burn", BlockFire.burning(level, planks[0]));
            check("no fireball came of it", !data.fireball.active());
            check("it cost a burning hit (" + fmt(data.stamina()) + ")", data.stamina() <= StaminaRules.MAX - StaminaRules.BURNING_HIT * 0.5F);
        }));
        step(who + ": the block burning", 10, mc -> {
            if (vr) {
                VrScenario.eyeShot(mc, who + "_5_block_burning");
            } else {
                screenshot(mc, who + "_5_block_burning");
            }
        });

        // --- the burning hand on a mob: its fire creeps onto it, then spreads
        step(who + ": a pig", 30, mc -> server(mc, (level, player) -> {
            level.setBlock(planks[0], Blocks.AIR.defaultBlockState(), 3);
            level.getEntitiesOfClass(Mob.class, new AABB(origin).inflate(20)).forEach(Mob::discard);
            Mob mob = EntityType.PIG.create(level);
            net.minecraft.world.phys.Vec3 at = ahead(player, 2.3);
            mob.moveTo(at.x, origin.getY(), at.z, 180.0F, 0.0F);
            mob.setNoAi(true);
            level.addFreshEntity(mob);
            pig = mob;
            Legacies.data(player).setStamina(StaminaRules.MAX);
            player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, player.getYRot(), 30.0F);
        }));
        if (vr) {
            step(who + ": the hand on the pig", 0, mc -> VrScenario.aimHand(-28.0F));
        }
        waitUntil(who + ": the crosshair is on the pig", 40, mc -> mc.hitResult instanceof EntityHitResult hit
                && pig != null && hit.getEntity().getId() == pig.getId());
        step(who + ": hit the pig", 0, mc -> press(LEFT));
        step(who + ": let go of the pig", 1, mc -> releaseMouse());
        for (int i = 0; i < 5; i++) {
            int shot = i;
            step(who + ": creeping onto the pig " + i, 1, mc -> {
                if (vr) {
                    VrScenario.eyeShot(mc, String.format("%s_6_pig_%d", who, shot));
                } else {
                    screenshot(mc, String.format("%s_6_pig_%d", who, shot));
                }
            });
        }
        step(who + ": the pig burned", 5, mc -> server(mc, (level, player) ->
                check("the pig burns to ash", Incineration.kind(pig) != Incineration.NONE
                        || level.getEntitiesOfClass(Mob.class, new AABB(origin).inflate(6)).isEmpty())));
        step(who + ": done", 0, mc -> {
            if (vr) {
                VrScenario.turnHead(0.0F, 0.0F);
            }
        });
    }
}
