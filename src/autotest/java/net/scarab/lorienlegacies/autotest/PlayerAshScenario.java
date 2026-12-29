package net.scarab.lorienlegacies.autotest;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.ability.Incineration;
import net.scarab.lorienlegacies.client.body.OwnBody;
import net.scarab.lorienlegacies.client.fire.FireFx;
import net.scarab.lorienlegacies.content.LumenFireball;
import org.joml.Matrix4f;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static net.scarab.lorienlegacies.autotest.LorienAutotest.*;

/**
 * Players burn to ash (the user, 29 Dec 2026: "I want players to turn to ash"), as mobs do; the Warden, the Wither
 * and the Ender Dragon keep their 18 damage. Every round strikes the test's own player:
 * <ol>
 *   <li>A Lumen fireball thrown by a pig ahead bursts on the player, with a pig and a Warden beside them: the player
 *   dies on the spot (the death screen, "was incinerated by"), their body stands and burns to ash on both sides, no
 *   knockback, no hurt shake or death roll of the view; what they carried drops at once (keepInventory off) and their
 *   experience; the pig burns to ash too, the Warden lives and took 18. Their body is not taken away at 20 ticks, as
 *   the game's own death would, but when its ash has burst, on the server and their own client alike. Then they
 *   respawn as an ordinary player, not ash. Seen from the front (third person).</li>
 *   <li>A burning hand's touch (Pyrokinesis), with keepInventory on: the flames spread from where it touched, nothing
 *   drops, and they respawn with all of it. Seen in first person, the victim's own view.</li>
 *   <li>A burning block with no thrower about: the death message names no one ("burned to ash"); they respawn before
 *   the ash has burst, and the body goes at once; what dropped stays on the ground.</li>
 *   <li>A Totem of Undying saves them: alive, not ash on either side, the totem used.</li>
 *   <li>Creative and spectator players are left alone.</li>
 * </ol>
 * Screenshots: playerash_1 .. playerash_8.
 */
final class PlayerAshScenario {
    private static final int LENGTH = 16;
    /** The thrower floats this far ahead. */
    private static final int THROWER_Z = 10;
    /** The pig and the Warden stand this far either side of the player, inside the blast's reach. */
    private static final double SIDE = 1.8;

    private static final Map<String, Mob> MOBS = new ConcurrentHashMap<>();
    private static final List<String> MESSAGES = Collections.synchronizedList(new ArrayList<>());
    private static boolean listening;
    /** The dead player of the round being watched, as the server and the own client have it. */
    private static volatile ServerPlayer serverBody;
    private static volatile LocalPlayer clientBody;
    private static volatile Vec3 stoodAt;
    private static boolean ownBodyWas;

    private PlayerAshScenario() {
    }

    /** At the end of every server tick: the death tick at which the dead player's body was taken away. */
    private static void watch(MinecraftServer server) {
        ServerPlayer body = serverBody;
        if (body != null && body.isRemoved() && !NUM.containsKey("server removed at")) {
            NUM.put("server removed at", (double) body.deathTime);
        }
    }

    /** The player back on the pad, whole, facing the thrower (+z), hittable at once. */
    private static void ready(ServerLevel level, ServerPlayer player, float pitch) {
        player.setGameMode(GameType.SURVIVAL);
        player.removeAllEffects();
        player.setHealth(player.getMaxHealth());
        player.clearFire();
        player.invulnerableTime = 0;
        try {
            java.lang.reflect.Field spawn = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
            spawn.setAccessible(true);
            spawn.setInt(player, 0);
        } catch (ReflectiveOperationException e) {
            fail("cannot reach ServerPlayer.spawnInvulnerableTime: " + e);
        }
        clearDrops(level);
        player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, pitch);
        player.setDeltaMovement(Vec3.ZERO);
    }

    /** What lies on the pad: called while the pad's chunks are loaded (the dead body or the player is there). */
    private static void clearDrops(ServerLevel level) {
        level.getEntitiesOfClass(ItemEntity.class, new AABB(origin).inflate(30)).forEach(e -> e.discard());
        level.getEntitiesOfClass(ExperienceOrb.class, new AABB(origin).inflate(30)).forEach(e -> e.discard());
    }

    private static void give(ServerPlayer player) {
        player.getInventory().clearContent();
        player.getInventory().add(new ItemStack(Items.COBBLESTONE, 16));
        player.getInventory().add(new ItemStack(Items.DIAMOND_SWORD));
    }

    private static int dropped(ServerLevel level, net.minecraft.world.item.Item item) {
        return level.getEntitiesOfClass(ItemEntity.class, new AABB(origin).inflate(8.0), e -> e.getItem().is(item)).stream()
                .mapToInt(e -> e.getItem().getCount()).sum();
    }

    private static Mob spawn(ServerLevel level, EntityType<? extends Mob> type, double x, double y, double z, String name) {
        Mob mob = type.create(level);
        mob.moveTo(origin.getX() + 0.5 + x, origin.getY() + y, origin.getZ() + 0.5 + z, 180.0F, 0.0F);
        mob.setYHeadRot(180.0F);
        mob.setYBodyRot(180.0F);
        mob.setNoAi(true);
        mob.setNoGravity(true);
        mob.setSilent(true);
        mob.setPersistenceRequired();
        level.addFreshEntity(mob);
        MOBS.put(name, mob);
        return mob;
    }

    /** The view as GameRenderer.bobHurt leaves it right now: identity when it neither shakes nor rolls. */
    private static boolean viewStill(Minecraft mc) {
        try {
            Method bob = GameRenderer.class.getDeclaredMethod("bobHurt", PoseStack.class, float.class);
            bob.setAccessible(true);
            PoseStack stack = new PoseStack();
            bob.invoke(mc.gameRenderer, stack, 0.5F);
            Matrix4f m = stack.last().pose();
            return m.equals(new Matrix4f(), 1.0E-5F);
        } catch (ReflectiveOperationException e) {
            fail("cannot call GameRenderer.bobHurt: " + e);
            return false;
        }
    }

    private static boolean lastMessage(String part) {
        synchronized (MESSAGES) {
            return !MESSAGES.isEmpty() && MESSAGES.get(MESSAGES.size() - 1).contains(part);
        }
    }

    private static String lastMessage() {
        synchronized (MESSAGES) {
            return MESSAGES.isEmpty() ? "none" : MESSAGES.get(MESSAGES.size() - 1);
        }
    }

    /** Waits for the client to see its player die burning, and keeps both bodies for the round. */
    private static void dies(String round) {
        waitUntil("player ash: " + round + ": the player dies", 60, mc -> mc.player.isDeadOrDying()
                && Incineration.kind(mc.player) == Incineration.ASH);
        step("player ash: " + round + ": dead on both sides", 0, mc -> {
            clientBody = mc.player;
            FireFx.Body body = FireFx.body(mc.player);
            check(round + ": your own client draws your body burning (kind ash, a burned body)",
                    Incineration.kind(mc.player) == Incineration.ASH && body != null && !body.gone);
            check(round + ": the death screen is up", mc.screen instanceof DeathScreen);
            server(mc, (level, player) -> {
                serverBody = player;
                check(round + ": dead on the server, burning to ash", player.isDeadOrDying() && Incineration.kind(player) == Incineration.ASH);
            });
        });
    }

    /** Waits for the body to be taken away (its ash burst) on both sides, at the burned body's own time. */
    private static void bodyGoes(String round) {
        waitUntil("player ash: " + round + ": the body goes on your client", 60, mc -> clientBody.isRemoved());
        step("player ash: " + round + ": the body went at its time", 1, mc -> {
            int remove = Incineration.removeTick(Incineration.ASH);
            check(round + ": your own client took your body away at death tick " + clientBody.deathTime + " (" + remove
                    + ", after its ash burst at " + Incineration.BURST_TICK + "; the game's own would at 20)",
                    clientBody.deathTime >= remove && clientBody.deathTime <= remove + 1);
            Double at = NUM.get("server removed at");
            check(round + ": the server took it away at death tick " + (at == null ? "never" : at.intValue()) + " (" + remove + ")",
                    at != null && at.intValue() == remove);
        });
    }

    private static void respawn(String round) {
        step("player ash: " + round + ": respawn", 0, mc -> {
            mc.player.respawn();
            mc.setScreen(null);
        });
        waitUntil("player ash: " + round + ": alive again", 100, mc -> mc.player != clientBody && mc.player.isAlive()
                && mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()) != serverBody);
        step("player ash: " + round + ": an ordinary player again", 3, mc -> {
            check(round + ": respawned, not ash on your client (no burned body for your id)",
                    Incineration.kind(mc.player) == Incineration.NONE && FireFx.body(mc.player) == null && mc.screen == null);
            server(mc, (level, player) -> check(round + ": respawned alive, not ash, on the server (" + fmt(player.getHealth()) + " health)",
                    player.isAlive() && Incineration.kind(player) == Incineration.NONE && player.getHealth() == player.getMaxHealth()));
            // they respawn at the world spawn, far from the pad: back to it, and its chunks load again
            server(mc, (level, player) -> player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, 0.0F));
        });
        step("player ash: " + round + ": back on the pad", 20, mc -> { });
    }

    private static void shot(String round, int deathTime, String name) {
        waitUntil("player ash: " + round + ": death tick " + deathTime, 60, mc -> clientBody.deathTime >= deathTime);
        step("player ash: " + round + ": " + name, 0, mc -> screenshot(mc, name));
    }

    static void build() {
        if (!listening) {
            listening = true;
            ServerMessageEvents.GAME_MESSAGE.register((server, message, overlay) -> MESSAGES.add(message.getString()));
        }
        step("player ash: set up", 5, mc -> {
            MOBS.clear();
            MESSAGES.clear();
            NUM.remove("server removed at");
            serverBody = null;
            clientBody = null;
            ownBodyWas = OwnBody.enabled();
            mc.options.hideGui = true;
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            server(mc, (level, player) -> {
                buildRange(level, player, LENGTH);
                level.getGameRules().getRule(GameRules.RULE_KEEPINVENTORY).set(false, level.getServer());
                level.getGameRules().getRule(GameRules.RULE_SHOWDEATHMESSAGES).set(true, level.getServer());
                ready(level, player, 0.0F);
                give(player);
                player.setExperienceLevels(5);
                spawn(level, EntityType.PIG, 0.0, 0.5, THROWER_Z, "thrower");
                spawn(level, EntityType.PIG, SIDE, 0.0, 0.0, "pig");
                spawn(level, EntityType.WARDEN, -SIDE, 0.0, 0.0, "warden");
            });
            serverTick = PlayerAshScenario::watch;
        });

        // --- 1. a fireball bursts on the player: they die and burn to ash; the pig beside burns too, the Warden takes 18
        step("player ash: fireball: thrown", 20, mc -> server(mc, (level, player) -> {
            stoodAt = player.position();
            Mob thrower = MOBS.get("thrower");
            Vec3 from = new Vec3(player.getX(), player.getY() + 1.0, thrower.getZ() - 1.0);
            level.addFreshEntity(LumenFireball.thrown(thrower, from, new Vec3(0.0, 0.0, -LumenFireball.SPEED), 1.0F));
        }));
        dies("fireball");
        step("player ash: fireball: what died and what lived", 1, mc -> server(mc, (level, player) -> {
            check("fireball: the death message: \"" + lastMessage() + "\"", lastMessage("was incinerated by"));
            check("fireball: keepInventory off: nothing left in the inventory", player.getInventory().isEmpty());
            check("fireball: the 16 cobblestone dropped at the death (" + dropped(level, Items.COBBLESTONE) + ")",
                    dropped(level, Items.COBBLESTONE) == 16);
            check("fireball: and the sword (" + dropped(level, Items.DIAMOND_SWORD) + ")", dropped(level, Items.DIAMOND_SWORD) == 1);
            check("fireball: and the experience", !level.getEntitiesOfClass(ExperienceOrb.class, new AABB(origin).inflate(8.0)).isEmpty());
            Mob pig = MOBS.get("pig");
            check("fireball: the pig beside burns to ash, as before", pig.isDeadOrDying() && Incineration.kind(pig) == Incineration.ASH);
            Mob warden = MOBS.get("warden");
            float lost = warden.getMaxHealth() - warden.getHealth();
            check("fireball: the Warden beside lives and took 18 (" + fmt(lost) + "), not ash", warden.isAlive()
                    && Math.abs(lost - Incineration.DAMAGE) < 0.01F && Incineration.kind(warden) == Incineration.NONE);
            check("fireball: the thrower, out of reach, lives", MOBS.get("thrower").isAlive());
            clearDrops(level);   // now, while the dead body keeps the pad loaded
        }));
        waitUntil("player ash: fireball: death tick 3", 40, mc -> clientBody.deathTime >= 3);
        step("player ash: fireball: the view stays still", 0, mc -> {
            check("fireball: hurt (hurt time " + mc.player.hurtTime + "), the view neither shakes nor rolls", mc.player.hurtTime > 0 && viewStill(mc));
        });
        shot("fireball", 4, "playerash_1_engulfed");
        shot("fireball", 12, "playerash_2_charring");
        shot("fireball", 20, "playerash_3_ash");
        step("player ash: fireball: still there at 20", 0, mc -> {
            check("fireball: at death tick " + clientBody.deathTime + " your body is still there (the game's own death takes it at 20)",
                    !clientBody.isRemoved() && !FireFx.body(clientBody).gone);
            check("fireball: the view still has not rolled", viewStill(mc));
            server(mc, (level, player) -> {
                check("fireball: on the server too (death tick " + player.deathTime + ")", !player.isRemoved());
                check("fireball: no knockback: the body stands where it stood (moved " + fmt(Math.sqrt(
                        Math.pow(player.getX() - stoodAt.x, 2) + Math.pow(player.getZ() - stoodAt.z, 2))) + ")",
                        Math.abs(player.getX() - stoodAt.x) < 0.05 && Math.abs(player.getZ() - stoodAt.z) < 0.05);
            });
        });
        shot("fireball", Incineration.BURST_TICK + 1, "playerash_4_burst");
        step("player ash: fireball: the ash burst", 0, mc -> check("fireball: the ash has burst (the body is no longer drawn)",
                FireFx.body(clientBody) == null || FireFx.body(clientBody).gone));
        bodyGoes("fireball");
        respawn("fireball");
        step("player ash: fireball: after respawning", 0, mc -> server(mc, (level, player) ->
                check("fireball: respawned with nothing (it all dropped)", player.getInventory().isEmpty())));

        // --- 2. a burning hand's touch, keepInventory on, seen in first person
        step("player ash: touch: set up", 5, mc -> {
            NUM.remove("server removed at");
            serverBody = null;
            OwnBody.setEnabled(true);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            server(mc, (level, player) -> {
                level.getGameRules().getRule(GameRules.RULE_KEEPINVENTORY).set(true, level.getServer());
                MOBS.remove("pig").discard();
                ready(level, player, 35.0F);
                give(player);
            });
        });
        step("player ash: touch: the burning hand touches", 10, mc -> server(mc, (level, player) ->
                Incineration.touch(level, player, player, player.position().add(0.0, 1.2, 0.3))));
        dies("touch");
        step("player ash: touch: kept", 1, mc -> {
            FireFx.Body body = FireFx.body(clientBody);
            check("touch: the flames spread from where it touched", body != null && body.touched != null);
            server(mc, (level, player) -> {
                check("touch: the death message: \"" + lastMessage() + "\"", lastMessage("was incinerated"));
                check("touch: keepInventory on: nothing dropped (" + (dropped(level, Items.COBBLESTONE) + dropped(level, Items.DIAMOND_SWORD)) + ")",
                        dropped(level, Items.COBBLESTONE) + dropped(level, Items.DIAMOND_SWORD) == 0);
            });
        });
        shot("touch", 4, "playerash_5_touch_first_person");
        shot("touch", 14, "playerash_6_touch_charring_first_person");
        shot("touch", Incineration.BURST_TICK + 1, "playerash_7_touch_burst_first_person");
        bodyGoes("touch");
        respawn("touch");
        step("player ash: touch: after respawning", 0, mc -> server(mc, (level, player) -> {
            check("touch: respawned with all of it (" + player.getInventory().countItem(Items.COBBLESTONE) + " cobblestone, "
                    + player.getInventory().countItem(Items.DIAMOND_SWORD) + " sword)", player.getInventory().countItem(Items.COBBLESTONE) == 16
                    && player.getInventory().countItem(Items.DIAMOND_SWORD) == 1);
        }));

        // --- 3. a burning block with no thrower about, and a respawn before the ash has burst
        step("player ash: burning block: set up", 5, mc -> {
            NUM.remove("server removed at");
            serverBody = null;
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            server(mc, (level, player) -> {
                level.getGameRules().getRule(GameRules.RULE_KEEPINVENTORY).set(false, level.getServer());
                ready(level, player, 0.0F);
                give(player);
            });
        });
        step("player ash: burning block: it touches one", 10, mc -> server(mc, (level, player) ->
                Incineration.burnTouching(level, player, null, Vec3.atCenterOf(player.blockPosition().below()))));
        dies("burning block");
        step("player ash: burning block: the message", 1, mc -> server(mc, (level, player) -> {
            check("burning block, no thrower: the death message names no one: \"" + lastMessage() + "\"", lastMessage("burned to ash")
                    && !lastMessage().contains("%"));
            check("burning block: keepInventory off: it dropped at the death (" + dropped(level, Items.COBBLESTONE) + " cobblestone)",
                    dropped(level, Items.COBBLESTONE) == 16 && dropped(level, Items.DIAMOND_SWORD) == 1);
        }));
        shot("burning block", 8, "playerash_8_before_early_respawn");
        respawn("burning block");
        step("player ash: burning block: respawned early", 0, mc -> {
            check("burning block: respawning before the ash burst takes the body away at once (death tick " + clientBody.deathTime + ")",
                    clientBody.isRemoved() && clientBody.deathTime < Incineration.BURST_TICK);
            check("burning block: ...and its burned body is gone too", FireFx.body(clientBody) == null || FireFx.body(clientBody).entity != clientBody);
            server(mc, (level, player) -> {
                check("burning block: what dropped at the death is still on the ground (" + dropped(level, Items.COBBLESTONE) + " cobblestone)",
                        dropped(level, Items.COBBLESTONE) == 16 && dropped(level, Items.DIAMOND_SWORD) == 1);
                check("burning block: the old body is gone from the server", serverBody.isRemoved());
            });
        });

        // --- 4. a Totem of Undying saves them
        step("player ash: totem: set up", 5, mc -> server(mc, (level, player) -> {
            ready(level, player, 0.0F);
            player.getInventory().clearContent();
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
        }));
        step("player ash: totem: the burning hand touches", 0, mc -> server(mc, (level, player) ->
                Incineration.touch(level, player, player, player.position().add(0.0, 1.2, 0.3))));
        step("player ash: totem: saved", 5, mc -> {
            check("totem: your client: alive, not ash, no burned body", mc.player.isAlive() && Incineration.kind(mc.player) == Incineration.NONE
                    && FireFx.body(mc.player) == null && !(mc.screen instanceof DeathScreen));
            server(mc, (level, player) -> {
                check("totem: the totem saved them: alive, not ash, the totem used", player.isAlive()
                        && Incineration.kind(player) == Incineration.NONE && player.getOffhandItem().isEmpty());
                check("totem: not set alight", player.getRemainingFireTicks() <= 0);
            });
        });

        // --- 5. creative and spectator players are left alone
        step("player ash: creative", 5, mc -> server(mc, (level, player) -> {
            ready(level, player, 0.0F);
            player.setGameMode(GameType.CREATIVE);
            Incineration.touch(level, player, player, player.position().add(0.0, 1.2, 0.3));
            check("creative: left alone (alive, " + fmt(player.getHealth()) + " health, not ash, not alight)", player.isAlive()
                    && player.getHealth() == player.getMaxHealth() && Incineration.kind(player) == Incineration.NONE
                    && player.getRemainingFireTicks() <= 0);
        }));
        step("player ash: spectator", 5, mc -> server(mc, (level, player) -> {
            player.setGameMode(GameType.SPECTATOR);
            Incineration.touch(level, player, player, player.position().add(0.0, 1.2, 0.3));
            check("spectator: left alone", player.isAlive() && Incineration.kind(player) == Incineration.NONE);
        }));
        step("player ash: no burned body on your client", 5, mc -> check("creative, spectator: your client never drew one",
                FireFx.body(mc.player) == null && Incineration.kind(mc.player) == Incineration.NONE));

        step("player ash: done", 0, mc -> {
            serverTick = null;
            serverBody = null;
            clientBody = null;
            mc.options.hideGui = false;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            OwnBody.setEnabled(ownBodyWas);
            server(mc, (level, player) -> {
                MOBS.values().forEach(Mob::discard);
                MOBS.clear();
                level.getGameRules().getRule(GameRules.RULE_KEEPINVENTORY).set(false, level.getServer());
                ready(level, player, 0.0F);
                player.getInventory().clearContent();
            });
        });
    }
}
