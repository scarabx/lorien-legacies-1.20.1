package net.scarab.lorienlegacies.autotest;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.ability.Telekinesis;
import net.scarab.lorienlegacies.client.telekinesis.ClientTelekinesis;
import net.scarab.lorienlegacies.client.telekinesis.Haze;
import net.scarab.lorienlegacies.client.vr.Vr;
import net.scarab.lorienlegacies.client.vr.VrPose;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;
import net.scarab.lorienlegacies.network.Packets;
import net.scarab.lorienlegacies.stamina.StaminaRules;

import java.io.File;
import java.io.IOException;

import static net.scarab.lorienlegacies.autotest.LorienAutotest.*;

/**
 * Piece 23: Telekinesis is one ability, Grab. "telekinesis": a right click at a pig grabs it where it is, a little off
 * the ground (it floats on the client too, and the server never sets NoGravity); the mouse forward pushes it away, back
 * pulls it in; the scroll wheel lifts it (and changes no hotbar slot); a slow push into a wall hurts it a little, a hard
 * one kills it; a right click again lets go and it falls. Stamina: little a tick, more for the Wither, Warden and Ender
 * Dragon. Deflect is sneak and right click: the first hit in 0.5 s is stopped, so is every hit in the 0.25 s after it,
 * an arrow bounces off; a guard nothing hit waits 1 s. An old save with Push chosen has Grab chosen.
 * "telekinesisvr" (needs a Vivecraft jar): the grab along the controller, the grips lift, the haze from the hand, the
 * mouse left alone. Screenshots: run-autotest/screenshots/telekinesis_*.
 */
final class TelekinesisScenario {
    private static final InputConstants.Key RIGHT = InputConstants.Type.MOUSE.getOrCreate(1);
    /** The wall the pigs are pushed into: this many blocks ahead of the player's block. */
    private static final int WALL = 12;
    private static Mob pig;
    private static Zombie zombie;
    private static Arrow arrow;
    private static float before;
    private static double height;
    private static NativeImage withHaze;
    private static NativeImage withoutHaze;

    private TelekinesisScenario() {
    }

    private static void press() {
        KeyMapping.set(RIGHT, true);
        KeyMapping.click(RIGHT);
    }

    private static void release() {
        KeyMapping.set(RIGHT, false);
    }

    /** A right click, let go the next tick. */
    private static void click(String name) {
        step(name, 0, mc -> press());
        step(name + ", up", 1, mc -> release());
    }

    /** The mouse's up and down (its own units) that pushes {@code blocks} away (negative: pulls in). */
    private static double dy(Minecraft mc, double blocks) {
        double s = mc.options.sensitivity().get() * 0.6 + 0.2;
        return -blocks / (s * s * s * 8.0 * 0.15 * 0.08);
    }

    /** {@code blocks} a tick for {@code ticks} ticks, as a hand on the mouse would. */
    private static void mouse(String name, double blocks, int ticks) {
        for (int k = 0; k < ticks; k++) {
            step(name + " " + k, 1, mc -> ClientTelekinesis.mouse(dy(mc, blocks)));
        }
    }

    /** Pixels that differ between two frames, between the middle of the view and the hand at the bottom right (above the bars). */
    private static int differing(NativeImage a, NativeImage b) {
        int w = Math.min(a.getWidth(), b.getWidth());
        int h = Math.min(a.getHeight(), b.getHeight());
        int count = 0;
        for (int y = (int) (h * 0.45); y < (int) (h * 0.74); y++) {
            for (int x = (int) (w * 0.45); x < (int) (w * 0.8); x++) {
                int p = a.getPixelRGBA(x, y);
                int q = b.getPixelRGBA(x, y);
                for (int shift = 0; shift < 24; shift += 8) {
                    if (Math.abs(((p >> shift) & 0xFF) - ((q >> shift) & 0xFF)) > 20) {
                        count++;
                        break;
                    }
                }
            }
        }
        return count;
    }

    private static Telekinesis.Hold hold(ServerPlayer player) {
        return Legacies.data(player).hold;
    }

    private static double distance(ServerPlayer player, Entity entity) {
        return entity.position().subtract(player.position()).horizontalDistance();
    }

    private static Mob spawnPig(ServerLevel level, double ahead) {
        Mob mob = EntityType.PIG.create(level);
        mob.setNoAi(true); // stays where it is put until it is grabbed (NoAI: no gravity either, so set it free before the fall)
        mob.moveTo(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5 + ahead, 180.0F, 0.0F);
        level.addFreshEntity(mob);
        return mob;
    }

    private static void lookAtPig(Minecraft mc, double ahead) {
        mc.player.setYRot(0.0F);
        mc.player.setXRot((float) Math.toDegrees(Math.atan2(1.62 - 0.45, ahead)));
    }

    private static void setUp(String who) {
        step(who + ": set up", 5, mc -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui = false;
            server(mc, (level, player) -> {
                buildRange(level, player, 20);
                for (int dx = -6; dx <= 6; dx++) {
                    for (int dz = -4; dz <= WALL + 2; dz++) {
                        level.setBlock(origin.offset(dx, -1, dz), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
                    }
                }
                for (int dx = -3; dx <= 3; dx++) {
                    for (int dy = 0; dy <= 4; dy++) {
                        level.setBlock(origin.offset(dx, dy, WALL), Blocks.STONE_BRICKS.defaultBlockState(), 2);
                    }
                }
                level.getServer().setDifficulty(Difficulty.NORMAL, true); // a zombie's blow hurts
                Legacies.data(player).add(Legacy.TELEKINESIS);
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, 15.0F);
            });
        });
        waitUntil(who + ": Telekinesis on the client", 200, mc -> Legacies.data(mc.player).has(Legacy.TELEKINESIS));
        step(who + ": choose Grab", 0, mc -> {
            if (!Legacies.data(mc.player).isOn(Ability.TELEKINESIS_GRAB)) {
                ClientPlayNetworking.send(new Packets.Choose(Ability.TELEKINESIS_GRAB.id));
            }
        });
        waitUntil(who + ": Grab chosen", 40, mc -> Legacies.data(mc.player).isOn(Ability.TELEKINESIS_GRAB));
    }

    static void build() {
        String who = "telekinesis";
        setUp(who);
        step(who + ": one ability", 0, mc -> {
            check("Telekinesis is one right-click ability, Grab",
                    Ability.TELEKINESIS_GRAB.legacy == Legacy.TELEKINESIS && Ability.TELEKINESIS_GRAB.kind == Ability.Kind.RIGHT_CLICK
                            && Ability.byId("telekinesis.push") == null && Ability.byId("telekinesis.pull") == null
                            && Ability.byId("telekinesis.move") == null && Ability.byId("telekinesis.deflect") == null);
            // an old save: Push chosen there is Grab chosen here
            CompoundTag old = new CompoundTag();
            ListTag legacies = new ListTag();
            legacies.add(StringTag.valueOf(Legacy.TELEKINESIS.id));
            ListTag on = new ListTag();
            on.add(StringTag.valueOf("telekinesis.push"));
            on.add(StringTag.valueOf("telekinesis.move"));
            old.put("legacies", legacies);
            old.put("on", on);
            LegacyData loaded = new LegacyData();
            loaded.load(old);
            check("an old save with Push chosen has Grab chosen", loaded.isOn(Ability.TELEKINESIS_GRAB));
            // stamina: little for anything, more for the three bosses by their size
            server(mc, (level, player) -> {
                float pigCost = Telekinesis.cost(EntityType.PIG.create(level));
                float warden = Telekinesis.cost(EntityType.WARDEN.create(level));
                float wither = Telekinesis.cost(EntityType.WITHER.create(level));
                float dragon = Telekinesis.cost(EntityType.ENDER_DRAGON.create(level));
                float ironGolem = Telekinesis.cost(EntityType.IRON_GOLEM.create(level));
                check("a pig costs " + fmt(pigCost) + " a tick (" + fmt(StaminaRules.MAX / pigCost / 20.0F) + " s on a full bar)",
                        pigCost == StaminaRules.GRAB_PER_TICK);
                check("an iron golem, big but no boss, costs as little (" + fmt(ironGolem) + ")", ironGolem == pigCost);
                check("the Warden " + fmt(warden) + ", the Wither " + fmt(wither) + ", the Ender Dragon " + fmt(dragon)
                        + ": more, and more the bigger", warden > pigCost * 3 && wither > pigCost * 3 && dragon > warden && dragon > wither);
            });
        });

        // --- the grab: at once where it is, a little off the ground
        step(who + ": a pig", 3, mc -> server(mc, (level, player) -> pig = spawnPig(level, 4.0)));
        step(who + ": aim at it", 3, mc -> {
            lookAtPig(mc, 4.0);
            check("nothing held yet: the mouse is the view's", !ClientTelekinesis.takesMouse());
        });
        step(who + ": aimed", 1, mc -> check("the pig is what a grab would take", ClientTelekinesis.aimed(mc) != null
                && ClientTelekinesis.aimed(mc).getUUID().equals(pig.getUUID())));
        click(who + ": right click");
        step(who + ": grabbed", 12, mc -> {
            server(mc, (level, player) -> {
                Telekinesis.Hold hold = hold(player);
                check("the pig is held", hold != null && hold.entity() == pig);
                check("it stays where it was grabbed (" + fmt(distance(player, pig)) + " away)", Math.abs(distance(player, pig) - 4.0) < 0.3);
                check("it floats a little off the ground (" + fmt(pig.getY() - origin.getY()) + ")",
                        Math.abs(pig.getY() - origin.getY() - 0.6) < 0.15);
                check("the server never sets NoGravity on it (nothing about a hold is saved)", !pig.isNoGravity());
                check("the server knows who holds it", Telekinesis.holder(pig) == player);
                before = Legacies.data(player).stamina();
            });
            Entity seen = mc.level.getEntity(pig.getId());
            check("the client knows you hold it", seen != null && ClientTelekinesis.held(seen) && ClientTelekinesis.holding() == seen);
            check("on the client it floats between the server's moves", seen != null && seen.isNoGravity());
            check("the mouse's up and down is taken now", ClientTelekinesis.takesMouse());
            check("the haze is drawn (" + Haze.count() + ")", Haze.count() >= 1 && Haze.loaded());
            screenshot(mc, "telekinesis_1_grabbed");
        });
        step(who + ": held a second", 20, mc -> server(mc, (level, player) -> {
            float spent = before - Legacies.data(player).stamina();
            check("a second's hold cost about " + fmt(StaminaRules.GRAB_PER_TICK * 20) + " (" + fmt(spent) + ")",
                    spent > StaminaRules.GRAB_PER_TICK * 10 && spent < StaminaRules.GRAB_PER_TICK * 40);
            check("still held, still up (" + fmt(pig.getY() - origin.getY()) + ")", hold(player) != null && pig.getY() > origin.getY() + 0.4);
        }));
        // the haze really bends the picture: frames with it and without it, compared where it runs (hand to pig), once the view has settled on it
        step(who + ": the haze in the picture", 0, mc -> {
            withHaze = Screenshot.takeScreenshot(mc.getMainRenderTarget());
            Haze.hidden = true;
        });
        step(who + ": without it", 2, mc -> withoutHaze = Screenshot.takeScreenshot(mc.getMainRenderTarget()));
        step(who + ": without it again", 2, mc -> {
            NativeImage again = Screenshot.takeScreenshot(mc.getMainRenderTarget());
            Haze.hidden = false;
            int haze = differing(withHaze, withoutHaze);
            int still = differing(withoutHaze, again);
            check("the haze bends what is behind it (" + haze + " pixels changed by it, " + still + " between two frames without it)",
                    haze > 300 && haze > still * 5 + 100);
            try {
                withHaze.writeToFile(new File(mc.gameDirectory, "screenshots/telekinesis_haze_on.png"));
                withoutHaze.writeToFile(new File(mc.gameDirectory, "screenshots/telekinesis_haze_off.png"));
            } catch (IOException e) {
                fail("saving the haze frames: " + e);
            }
            withHaze.close();
            withoutHaze.close();
            again.close();
        });
        step(who + ": side view", 2, mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        step(who + ": side view seen", 3, mc -> screenshot(mc, "telekinesis_2_from_behind"));
        step(who + ": first person", 0, mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));

        // --- mouse forward pushes it away, back pulls it in
        mouse(who + ": push", 0.4, 10);
        step(who + ": pushed", 10, mc -> {
            server(mc, (level, player) -> check("the mouse forward pushed it away (" + fmt(distance(player, pig)) + ")",
                    Math.abs(distance(player, pig) - 8.0) < 0.5));
            screenshot(mc, "telekinesis_3_pushed");
        });
        mouse(who + ": pull", -0.4, 5);
        step(who + ": pulled", 10, mc -> server(mc, (level, player) -> check("the mouse back pulled it in (" + fmt(distance(player, pig)) + ")",
                Math.abs(distance(player, pig) - 6.0) < 0.5)));

        // --- the scroll wheel lifts it, and the hotbar stays
        step(who + ": scroll up", 0, mc -> {
            server(mc, (level, player) -> height = pig.getY());
            int slot = mc.player.getInventory().selected;
            mc.player.getInventory().swapPaint(1.0);
            mc.player.getInventory().swapPaint(1.0);
            check("the scroll wheel did not change the hotbar slot", mc.player.getInventory().selected == slot);
        });
        step(who + ": lifted", 12, mc -> {
            server(mc, (level, player) -> check("two notches lifted it a block (" + fmt(pig.getY() - height) + ")",
                    Math.abs(pig.getY() - height - 2 * Telekinesis.LIFT_STEP) < 0.15));
            screenshot(mc, "telekinesis_4_lifted");
        });
        step(who + ": scroll down", 0, mc -> {
            mc.player.getInventory().swapPaint(-1.0);
            mc.player.getInventory().swapPaint(-1.0);
        });

        // --- slowly into the wall: hurt a little, and it rests there
        step(who + ": back down", 12, mc -> server(mc, (level, player) -> pig.setHealth(pig.getMaxHealth())));
        mouse(who + ": slow push", 0.4, 20);
        step(who + ": against the wall", 10, mc -> server(mc, (level, player) -> {
            check("it came to rest against the wall (" + fmt(pig.getZ() - origin.getZ()) + ")", pig.getZ() > origin.getZ() + WALL - 0.8);
            check("a slow push hurt it a little (" + fmt(pig.getHealth()) + " of " + fmt(pig.getMaxHealth()) + ")",
                    pig.getHealth() < pig.getMaxHealth() && pig.getHealth() > pig.getMaxHealth() * 0.5F);
            check("it is still held", hold(player) != null);
            check("it was the wall that hurt it, by you", pig.getLastDamageSource() != null
                    && pig.getLastDamageSource().is(DamageTypes.FLY_INTO_WALL) && pig.getLastDamageSource().getEntity() == player);
            height = pig.getY();
            pig.setNoAi(false); // free to fall now
        }));

        // --- a right click again lets go: it falls
        click(who + ": let go");
        step(who + ": let go of", 2, mc -> {
            server(mc, (level, player) -> check("nothing held", hold(player) == null && Telekinesis.holder(pig) == null));
            Entity seen = mc.level.getEntity(pig.getId());
            check("the client knows it was let go", seen != null && !ClientTelekinesis.held(seen) && ClientTelekinesis.holding() == null);
            check("the mouse is the view's again", !ClientTelekinesis.takesMouse());
        });
        step(who + ": fallen", 20, mc -> server(mc, (level, player) -> {
            check("it fell to the ground (" + fmt(pig.getY() - origin.getY()) + ")", pig.onGround() && pig.getY() < origin.getY() + 0.1);
            check("and has its gravity (never taken)", !pig.isNoGravity());
            pig.discard();
        }));

        // --- a hard push into the wall: dead at once
        step(who + ": another pig", 3, mc -> server(mc, (level, player) -> pig = spawnPig(level, 4.0)));
        step(who + ": aim at it", 3, mc -> lookAtPig(mc, 4.0));
        click(who + ": grab it");
        step(who + ": held", 10, mc -> server(mc, (level, player) -> check("the second pig is held", hold(player) != null && hold(player).entity() == pig)));
        mouse(who + ": hard push", 6.0, 4);
        step(who + ": slammed", 6, mc -> {
            server(mc, (level, player) -> {
                check("a hard push into the wall killed it at once (" + fmt(pig.getHealth()) + ")", pig.isDeadOrDying());
                check("the kill is yours", pig.getLastDamageSource() != null && pig.getLastDamageSource().getEntity() == player);
                check("dead, it is let go", hold(player) == null);
            });
            screenshot(mc, "telekinesis_5_slammed");
        });

        // --- Deflect: sneak and right click
        step(who + ": look level", 25, mc -> {
            mc.player.setXRot(0.0F);
            server(mc, (level, player) -> {
                zombie = EntityType.ZOMBIE.create(level);
                zombie.setNoAi(true);
                zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET)); // no burning in the sun
                // behind you: not in the way of the arrow, nor where it is knocked to
                zombie.moveTo(origin.getX() + 0.5, origin.getY(), origin.getZ() - 2.5, 0.0F, 0.0F);
                level.addFreshEntity(zombie);
                player.setHealth(player.getMaxHealth());
                Legacies.data(player).setStamina(StaminaRules.MAX);
            });
        });
        step(who + ": sneak", 3, mc -> mc.options.keyShift.setDown(true));
        click(who + ": sneak and right click");
        waitUntil(who + ": the guard is up", 10, mc -> mc.getSingleplayerServer() != null && Telekinesis.guarding(mc.getSingleplayerServer().getPlayerList().getPlayers().get(0)));
        step(who + ": hit inside the guard", 0, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            check("raising the guard cost " + fmt(StaminaRules.DEFLECT), data.stamina() < StaminaRules.MAX - StaminaRules.DEFLECT + 0.5F);
            check("nothing is grabbed by sneak and right click", data.hold == null);
            player.invulnerableTime = 0;
            boolean hurt = player.hurt(level.damageSources().mobAttack(zombie), 4.0F);
            check("the zombie's blow is stopped (" + Telekinesis.guardState(level, data) + ")", !hurt && player.getHealth() == player.getMaxHealth());
        }));
        step(who + ": hit in the moment after", 2, mc -> server(mc, (level, player) -> {
            player.invulnerableTime = 0;
            boolean hurt = player.hurt(level.damageSources().mobAttack(zombie), 4.0F);
            check("a second blow right after is stopped too (" + Telekinesis.guardState(level, Legacies.data(player)) + ")",
                    !hurt && player.getHealth() == player.getMaxHealth());
        }));
        step(who + ": hit after the moment", 6, mc -> server(mc, (level, player) -> {
            player.invulnerableTime = 0;
            boolean hurt = player.hurt(level.damageSources().mobAttack(zombie), 4.0F);
            check("a blow after the moment lands (" + Telekinesis.guardState(level, Legacies.data(player)) + ")",
                    hurt && player.getHealth() < player.getMaxHealth());
            player.setHealth(player.getMaxHealth());
        }));

        // --- a guard nothing hits: over in 0.5 s, then 1 s before the next
        click(who + ": raise it again");
        waitUntil(who + ": up again at once after a block", 10, mc -> Telekinesis.guarding(mc.getSingleplayerServer().getPlayerList().getPlayers().get(0)));
        step(who + ": nothing hits it", Telekinesis.GUARD_TICKS + 2, mc -> server(mc, (level, player) -> {
            check("the guard is down after half a second (" + Telekinesis.guardState(level, Legacies.data(player)) + ")", !Telekinesis.guarding(player));
            player.invulnerableTime = 0;
            check("a blow now lands", player.hurt(level.damageSources().mobAttack(zombie), 2.0F));
            player.setHealth(player.getMaxHealth());
            float stamina = Legacies.data(player).stamina();
            Telekinesis.raiseGuard(player);
            check("it cannot be raised again yet (" + Telekinesis.guardState(level, Legacies.data(player)) + ")",
                    !Telekinesis.guarding(player) && Legacies.data(player).stamina() == stamina);
        }));
        step(who + ": a second later", Telekinesis.RECOVER_TICKS, mc -> server(mc, (level, player) -> {
            Telekinesis.raiseGuard(player);
            check("after a second it can (" + Telekinesis.guardState(level, Legacies.data(player)) + ")", Telekinesis.guarding(player));
            // an arrow at you while it is up: it is knocked away and falls (aimed where you stand: the blows that landed
            // knocked you about)
            Vec3 chest = player.position().add(0.0, 1.0, 0.0);
            Vec3 from = chest.add(0.0, 0.2, 3.0);
            arrow = new Arrow(level, zombie);
            arrow.moveTo(from.x, from.y, from.z, 0.0F, 0.0F);
            arrow.setDeltaMovement(chest.subtract(from).normalize().scale(1.5));
            level.addFreshEntity(arrow);
        }));
        step(who + ": the arrow", 4, mc -> {
            screenshot(mc, "telekinesis_6_deflected");
            server(mc, (level, player) -> {
                check("the arrow did not hurt you (" + fmt(player.getHealth()) + ")", player.getHealth() == player.getMaxHealth());
                Vec3 velocity = arrow.getDeltaMovement();
                Vec3 away = arrow.position().subtract(player.position()).multiply(1.0, 0.0, 1.0);
                check("it was knocked away from you (" + fmt(velocity.x) + ", " + fmt(velocity.z) + ")",
                        velocity.x * away.x + velocity.z * away.z > 0.0);
                check("its speed is gone: not shot back at whoever shot it (" + fmt(velocity.horizontalDistance()) + " a tick, it came at 1,5)",
                        velocity.horizontalDistance() < 0.5);
                check("it is not sent straight back down its own line (" + fmt(Math.abs(velocity.x)) + " sideways)", Math.abs(velocity.x) > 0.05);
                check("it is still the skeleton's arrow (nothing changes hands)", arrow.getOwner() == zombie);
            });
        });
        step(who + ": the arrow falls", 25, mc -> {
            server(mc, (level, player) -> {
                double off = arrow.position().subtract(player.position()).horizontalDistance();
                check("it fell to the ground (" + fmt(arrow.getY() - origin.getY()) + " up)", arrow.getY() < origin.getY() + 0.5);
                check("a few blocks off you (" + fmt(off) + ")", off > 1.0 && off < 7.0);
            });
        });
        step(who + ": done", 0, mc -> {
            mc.options.keyShift.setDown(false);
            server(mc, (level, player) -> {
                zombie.discard();
                arrow.discard();
            });
        });
    }

    static void buildVr() {
        String who = "telekinesisvr";
        setUp(who);
        step(who + ": in VR", 10, mc -> {
            check("the mod sees that Vivecraft is in VR", Vr.active());
            VrScenario.turnHead(0.0F, -15.0F);
            VrScenario.aimHand(-12.0F);
        });
        // a pig where the controller points, 4 blocks along it
        step(who + ": a pig", 3, mc -> {
            VrPose hand = Vr.hand(InteractionHand.MAIN_HAND);
            check("the controller is known", hand != null);
            Vec3 at = hand.position().add(new Vec3(hand.forward()).scale(4.0));
            server(mc, (level, player) -> {
                pig = EntityType.PIG.create(level);
                pig.setNoAi(true);
                pig.moveTo(at.x, at.y - 0.45, at.z, 180.0F, 0.0F);
                level.addFreshEntity(pig);
            });
        });
        step(who + ": aimed", 3, mc -> check("the pig along the controller is what a grab would take",
                ClientTelekinesis.aimed(mc) != null && ClientTelekinesis.aimed(mc).getUUID().equals(pig.getUUID())));
        click(who + ": the trigger");
        step(who + ": grabbed", 12, mc -> {
            server(mc, (level, player) -> check("the pig is held", hold(player) != null && hold(player).entity() == pig));
            check("in VR the mouse is never taken (the hand turns you)", !ClientTelekinesis.takesMouse());
            check("the haze is drawn (" + Haze.count() + ")", Haze.count() >= 1 && Haze.loaded());
            VrScenario.eyeShot(mc, "telekinesis_vr_1_grabbed");
        });
        step(who + ": a grip", 0, mc -> {
            server(mc, (level, player) -> height = pig.getY());
            int slot = mc.player.getInventory().selected;
            mc.player.getInventory().swapPaint(1.0); // Vivecraft's grips change the hotbar through this, as the wheel does
            mc.player.getInventory().swapPaint(1.0);  // (up: the pig hangs just off the ground)
            check("the grips did not change the hotbar slot", mc.player.getInventory().selected == slot);
        });
        step(who + ": lifted", 12, mc -> {
            server(mc, (level, player) -> check("two presses lifted it a block (" + fmt(pig.getY() - height) + ")",
                    Math.abs(pig.getY() - height - 2 * Telekinesis.LIFT_STEP) < 0.15));
            VrScenario.eyeShot(mc, "telekinesis_vr_2_lifted");
        });
        click(who + ": let go");
        step(who + ": let go of", 3, mc -> {
            server(mc, (level, player) -> check("nothing held", hold(player) == null));
            server(mc, (level, player) -> pig.discard());
            VrScenario.restHand();
        });
    }
}
