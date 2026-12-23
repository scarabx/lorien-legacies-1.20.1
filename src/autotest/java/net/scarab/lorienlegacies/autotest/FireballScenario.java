package net.scarab.lorienlegacies.autotest;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import net.scarab.lorienlegacies.ability.FireballCast;
import net.scarab.lorienlegacies.ability.Incineration;
import net.scarab.lorienlegacies.content.LumenFireball;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;
import net.scarab.lorienlegacies.stamina.StaminaRules;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static net.scarab.lorienlegacies.autotest.LorienAutotest.*;

/**
 * Lumen's fireball (piece 5): a click conjures it on the hand (fire over the hand, then the ball pops off
 * and hovers), the next click throws it; it is the mod's own fireball, never vanilla's. Where it bursts
 * every mob close by burns: a husk it hits, and a pig and a blaze (fire-resistant) beside it, turn to ash
 * and are gone, their loot dropping cooked when the ash bursts; an iron golem melts into a puddle instead.
 * Exhausted, nothing is conjured. Screenshots of every stage go to run-autotest/screenshots/fireball_*.
 */
final class FireballScenario {
    /** The mobs in the test, by name, as the server sees them. */
    private static final Map<String, Mob> MOBS = new ConcurrentHashMap<>();

    private FireballScenario() {
    }

    private static FireballCast serverCast(ServerPlayer player) {
        return Legacies.data(player).fireball;
    }

    private static FireballCast clientCast(Minecraft mc) {
        return Legacies.data(mc.player).fireball;
    }

    private static void click(String name) {
        step(name + ": press", 0, mc -> mc.options.keyAttack.setDown(true));
        step(name + ": release", 1, mc -> mc.options.keyAttack.setDown(false));
    }

    private static <T extends Mob> T spawn(ServerLevel level, EntityType<T> type, double dx, double dz, String name) {
        T mob = type.create(level);
        mob.moveTo(origin.getX() + 0.5 + dx, origin.getY(), origin.getZ() + 0.5 + dz, 180.0F, 0.0F);
        mob.setYHeadRot(180.0F);
        mob.setYBodyRot(180.0F);
        mob.setNoAi(true);
        mob.setPersistenceRequired();
        level.addFreshEntity(mob);
        MOBS.put(name, mob);
        return mob;
    }

    private static int count(ServerLevel level, net.minecraft.world.item.Item item, AABB area) {
        int n = 0;
        for (ItemEntity drop : level.getEntitiesOfClass(ItemEntity.class, area)) {
            if (drop.getItem().is(item)) {
                n += drop.getItem().getCount();
            }
        }
        return n;
    }

    static void build() {
        step("fireball: set up", 5, mc -> {
            MOBS.clear();
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui = false; // F1 would hide the hand too
            server(mc, (level, player) -> {
                buildRange(level, player, 24);
                for (int dz = 3; dz <= 20; dz++) {
                    for (int dx = -4; dx <= 4; dx++) {
                        level.setBlock(origin.offset(dx, -1, dz), Blocks.STONE.defaultBlockState(), 2);
                    }
                }
                LegacyData data = Legacies.data(player);
                data.add(Legacy.LUMEN);
                data.setOn(Ability.LUMEN_PYROKINESIS, true);
                player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, 0.0F);
            });
        });
        waitUntil("fireball: Pyrokinesis chosen on the client", 200, mc -> Legacies.data(mc.player).isOn(Ability.LUMEN_PYROKINESIS));
        // Pyrokinesis (piece 13): the hand burns first, and the conjure carries on from its fire
        waitUntil("fireball: the hand burns", 40, mc -> Legacies.data(mc.player).burningHand);
        step("fireball: the hand's fire has grown", 8, mc -> {
        });

        // --- the conjure, in first person
        click("fireball: conjure");
        // carrying on from the hand's fire, 2 ticks of the conjure are left: the client may first see the pop
        waitUntil("fireball: conjuring", 20, mc -> clientCast(mc).active());
        // checked before any screenshot: a screenshot stalls the client while the server runs on
        step("fireball: conjure checks", 0, mc -> server(mc, (level, player) -> {
            check("a click started the conjure on the server (" + serverCast(player).phase() + ")",
                    serverCast(player).phase() == FireballCast.Phase.CONJURE || serverCast(player).phase() == FireballCast.Phase.POP);
            check("it cost the fireball's stamina (" + fmt(Legacies.data(player).stamina()) + ")",
                    Math.abs(StaminaRules.MAX - StaminaRules.FIREBALL - Legacies.data(player).stamina()) < 0.5F);
            check("nothing was thrown yet", level.getEntitiesOfClass(LumenFireball.class, new AABB(player.blockPosition()).inflate(40)).isEmpty());
        }));
        // the conjure carries on from the burning hand's 6th tick, so 2 ticks of it are left, and the pop takes 4:
        // each step takes a tick plus its delay
        step("fireball: conjure shot", 0, mc -> screenshot(mc, "fireball_1_conjure_late"));
        waitUntil("fireball: popping", 20, mc -> clientCast(mc).phase() == FireballCast.Phase.POP || clientCast(mc).phase() == FireballCast.Phase.HOVER);
        step("fireball: pop shot", 1, mc -> screenshot(mc, "fireball_4_pop"));
        waitUntil("fireball: hovering", 20, mc -> clientCast(mc).phase() == FireballCast.Phase.HOVER);
        step("fireball: hover shot", 4, mc -> {
            screenshot(mc, "fireball_5_hover");
            server(mc, (level, player) -> check("the ball hovers on the server too", serverCast(player).phase() == FireballCast.Phase.HOVER));
        });
        step("fireball: third person", 1, mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        step("fireball: third person shot", 3, mc -> screenshot(mc, "fireball_6_hover_third_person"));
        step("fireball: first person again", 0, mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));

        // --- the throw
        step("fireball: wait a moment", 40, mc -> check("it still hovers after two seconds", clientCast(mc).phase() == FireballCast.Phase.HOVER));
        // one shot every tick from the click, named by the client's tick into the throw (the last frame drawn
        // shows the tick before, between the two)
        step("fireball: throw: press", 0, mc -> mc.options.keyAttack.setDown(true));
        for (int i = 0; i < 13; i++) {
            int shot = i;
            step("fireball: throw shot " + i, 0, mc -> {
                if (shot == 1) {
                    mc.options.keyAttack.setDown(false);
                }
                FireballCast cast = clientCast(mc);
                String at = cast.phase() == FireballCast.Phase.THROW ? "t" + String.format("%02d", cast.age()) : cast.phase().name().toLowerCase();
                screenshot(mc, String.format("fireball_7_throw_%02d_%s", shot, at));
            });
            if (i == 9) {
                step("fireball: it leaves from the hand", 0, mc -> {
                    List<LumenFireball> mine = mc.level.getEntitiesOfClass(LumenFireball.class, new AABB(mc.player.blockPosition()).inflate(60));
                    check("the thrower's own fireball leaves from the ball on their hand ("
                                    + (mine.isEmpty() ? "none" : fmt((float) mine.get(0).handOffset.length())) + " blocks off its path)",
                            !mine.isEmpty() && mine.get(0).handOffset != Vec3.ZERO && mine.get(0).handOffset.length() < 3.0);
                });
            }
        }
        step("fireball: released", 0, mc -> {
            server(mc, (level, player) -> {
                List<LumenFireball> balls = level.getEntitiesOfClass(LumenFireball.class, new AABB(player.blockPosition()).inflate(60));
                check("the throw let the fireball go (" + balls.size() + ")", balls.size() == 1);
                check("it is the mod's own fireball, not vanilla's",
                        level.getEntitiesOfClass(SmallFireball.class, new AABB(player.blockPosition()).inflate(60)).isEmpty());
                check("it flies the way the player looks", !balls.isEmpty() && balls.get(0).getDeltaMovement().z > 1.0);
            });
        });
        step("fireball: flight shot", 2, mc -> screenshot(mc, "fireball_10_flight"));
        waitUntil("fireball: burned out or gone", 140, mc -> clientCast(mc).phase() == FireballCast.Phase.NONE
                && mc.level.getEntitiesOfClass(LumenFireball.class, new AABB(mc.player.blockPosition()).inflate(200)).isEmpty());

        // --- three mobs: a husk struck, a pig and a blaze beside it
        step("fireball: hide the hud", 0, mc -> mc.options.hideGui = true);
        step("fireball: mobs", 10, mc -> server(mc, (level, player) -> {
            // loot left by an earlier scenario's burned mobs would count as this one's
            level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(origin).inflate(40)).forEach(e -> e.discard());
            Mob husk = spawn(level, EntityType.HUSK, 0.0, 8.0, "husk");
            husk.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            husk.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
            spawn(level, EntityType.PIG, 1.6, 8.3, "pig");
            spawn(level, EntityType.BLAZE, -1.6, 8.5, "blaze");
            Legacies.data(player).setStamina(StaminaRules.MAX);
        }));
        click("fireball: conjure for the mobs");
        waitUntil("fireball: hovering again", 40, mc -> clientCast(mc).phase() == FireballCast.Phase.HOVER);
        click("fireball: throw at the mobs");
        waitUntil("fireball: the husk burns", 40, mc -> {
            Mob husk = MOBS.get("husk");
            return husk != null && Incineration.kind(husk) == Incineration.ASH;
        });
        step("fireball: blast shot", 1, mc -> {
            screenshot(mc, "fireball_11_blast");
            server(mc, (level, player) -> {
                for (String name : List.of("husk", "pig", "blaze")) {
                    Mob mob = MOBS.get(name);
                    check(name + " died at once", mob.isDeadOrDying());
                    check(name + " burns to ash", Incineration.kind(mob) == Incineration.ASH);
                }
                check("its loot waits for the ash", count(level, Items.COOKED_PORKCHOP, new AABB(origin).inflate(20)) == 0);
            });
        });
        step("fireball: engulfed shot", 4, mc -> screenshot(mc, "fireball_12_engulfed"));
        step("fireball: close up", 0, mc -> server(mc, (level, player) ->
                player.connection.teleport(origin.getX() + 3.5, origin.getY(), origin.getZ() + 4.5, 32.0F, 12.0F)));
        step("fireball: charred shot", 5, mc -> screenshot(mc, "fireball_13_charred"));
        step("fireball: ash shot", 6, mc -> screenshot(mc, "fireball_14_ash"));
        waitUntil("fireball: the ash bursts", 40, mc -> MOBS.containsKey("husk") && MOBS.get("husk").isRemoved());
        step("fireball: cloud shot", 1, mc -> screenshot(mc, "fireball_15_ash_cloud"));
        step("fireball: gone", 0, mc -> server(mc, (level, player) -> {
            for (String name : List.of("husk", "pig", "blaze")) {
                check(name + " is gone", MOBS.get(name).isRemoved());
            }
            AABB area = new AABB(origin).inflate(20);
            int cooked = count(level, Items.COOKED_PORKCHOP, area);
            check("the pig's loot came out cooked (" + cooked + " cooked, " + count(level, Items.PORKCHOP, area) + " raw)",
                    cooked > 0 && count(level, Items.PORKCHOP, area) == 0);
        }));
        step("fireball: settling shot", 30, mc -> screenshot(mc, "fireball_16_ash_settling"));

        // --- an iron golem melts
        step("fireball: golem", 20, mc -> server(mc, (level, player) -> {
            level.getEntitiesOfClass(ItemEntity.class, new AABB(origin).inflate(30)).forEach(e -> e.discard());
            player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, 0.0F);
            spawn(level, EntityType.IRON_GOLEM, 0.0, 8.0, "golem");
            Legacies.data(player).setStamina(StaminaRules.MAX);
        }));
        click("fireball: conjure for the golem");
        waitUntil("fireball: hovering for the golem", 40, mc -> clientCast(mc).phase() == FireballCast.Phase.HOVER);
        click("fireball: throw at the golem");
        waitUntil("fireball: the golem melts", 40, mc -> MOBS.containsKey("golem") && Incineration.kind(MOBS.get("golem")) == Incineration.MOLTEN);
        step("fireball: golem close up", 0, mc -> {
            server(mc, (level, player) -> {
                check("the golem died at once", MOBS.get("golem").isDeadOrDying());
                check("it melts instead of burning to ash", Incineration.kind(MOBS.get("golem")) == Incineration.MOLTEN);
                player.connection.teleport(origin.getX() + 3.0, origin.getY(), origin.getZ() + 4.0, 35.0F, 15.0F);
            });
        });
        step("fireball: golem shot 1", 6, mc -> screenshot(mc, "fireball_17_golem_hot"));
        step("fireball: golem shot 2", 10, mc -> screenshot(mc, "fireball_18_golem_melting"));
        step("fireball: golem shot 3", 10, mc -> screenshot(mc, "fireball_19_golem_running"));
        waitUntil("fireball: the golem has run away", 60, mc -> MOBS.get("golem").isRemoved());
        step("fireball: puddle shot", 2, mc -> {
            screenshot(mc, "fireball_20_puddle_hot");
            server(mc, (level, player) -> check("the golem's iron dropped (" + count(level, Items.IRON_INGOT, new AABB(origin).inflate(20)) + ")",
                    count(level, Items.IRON_INGOT, new AABB(origin).inflate(20)) >= 3));
        });
        step("fireball: puddle cooling shot", 80, mc -> screenshot(mc, "fireball_21_puddle_cooling"));
        step("fireball: puddle hard shot", 100, mc -> screenshot(mc, "fireball_22_puddle_hard"));

        // --- a hand against a wall: the throw bursts at the wall
        step("fireball: wall", 2, mc -> server(mc, (level, player) -> {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dy = 0; dy <= 2; dy++) {
                    level.setBlock(origin.offset(dx, dy, 1), Blocks.STONE.defaultBlockState(), 2);
                }
            }
            player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, 0.0F);
            Legacies.data(player).setStamina(StaminaRules.MAX);
        }));
        click("fireball: conjure at the wall");
        waitUntil("fireball: hovering at the wall", 40, mc -> clientCast(mc).phase() == FireballCast.Phase.HOVER);
        click("fireball: throw into the wall");
        step("fireball: thrown into the wall", 14, mc -> server(mc, (level, player) -> {
            List<LumenFireball> balls = level.getEntitiesOfClass(LumenFireball.class, new AABB(origin).inflate(120));
            check("thrown against a wall, it burst at the wall (" + balls.size() + " still flying)", balls.isEmpty());
            for (int dx = -2; dx <= 2; dx++) {
                for (int dy = 0; dy <= 2; dy++) {
                    level.setBlock(origin.offset(dx, dy, 1), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }));

        // --- exhausted: nothing is conjured
        step("fireball: exhausted", 2, mc -> server(mc, (level, player) -> {
            Legacies.data(player).setStamina(0.0F);
            Legacies.data(player).setExhausted(true);
        }));
        click("fireball: click exhausted");
        step("fireball: nothing conjured", 4, mc -> {
            server(mc, (level, player) -> check("exhausted, a click conjures nothing", !serverCast(player).active()));
            mc.options.hideGui = false;
        });
    }
}
