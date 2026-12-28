package net.scarab.lorienlegacies.autotest;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.scarab.lorienlegacies.ability.FireballCast;
import net.scarab.lorienlegacies.ability.Incineration;
import net.scarab.lorienlegacies.client.fire.FireFx;
import net.scarab.lorienlegacies.content.LumenFireball;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;
import net.scarab.lorienlegacies.network.Packets;
import net.scarab.lorienlegacies.stamina.StaminaRules;
import net.scarab.lorienlegacies.stamina.StaminaSettings;

import java.util.HashMap;
import java.util.Map;

import static net.scarab.lorienlegacies.autotest.LorienAutotest.*;

/**
 * Pyrokinesis (piece 13, Fireball and Flaming Hands as one): chosen, the fireball's fire grows over the hand from
 * the wrist and stays, costing nothing while it burns; a hit in reach (12) burns the mob to ash (an iron golem
 * melts) at once, the flames spreading from where the hand touched, with no vanilla fire, no blast and no
 * fireball; the Warden takes 18 damage; a click further off throws a fireball that carries on from the hand's
 * fire; Iceball chosen puts it away; emptied stamina puts the hand out but keeps it chosen (the ball on the hand is still thrown), and it lights again at a full bar; a save with
 * Fireball chosen loads with Pyrokinesis chosen.
 * Screenshots go to run-autotest/screenshots/pyrokinesis_*.
 */
final class PyrokinesisScenario {
    private static final Map<String, Mob> MOBS = new HashMap<>();
    private static float staminaBefore;

    private PyrokinesisScenario() {
    }

    private static LegacyData clientData(Minecraft mc) {
        return Legacies.data(mc.player);
    }

    /** Chosen on the radial menu: the packet the menu sends. */
    private static void choose(String name, Ability ability) {
        step(name, 0, mc -> ClientPlayNetworking.send(new Packets.Choose(ability.id)));
    }

    /** A left click as the mouse makes one: the key held down and one click counted (which is what attacks). */
    private static void click(String name) {
        InputConstants.Key left = InputConstants.Type.MOUSE.getOrCreate(0);
        step(name + ": press", 0, mc -> {
            KeyMapping.set(left, true);
            KeyMapping.click(left);
        });
        step(name + ": release", 1, mc -> KeyMapping.set(left, false));
    }

    /** A mob standing still {@code dz} blocks in front of the player, facing them. */
    private static Mob spawn(ServerLevel level, ServerPlayer player, EntityType<? extends Mob> type, double dz, String name) {
        level.getEntitiesOfClass(ItemEntity.class, new AABB(origin).inflate(30)).forEach(e -> e.discard());
        Mob mob = type.create(level);
        mob.moveTo(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5 + dz, 180.0F, 0.0F);
        mob.setYHeadRot(180.0F);
        mob.setYBodyRot(180.0F);
        mob.setNoAi(true);
        mob.setPersistenceRequired();
        level.addFreshEntity(mob);
        MOBS.put(name, mob);
        // look at its middle
        double rise = player.getEyeY() - (origin.getY() + mob.getBbHeight() * 0.5);
        float pitch = (float) Math.toDegrees(Math.atan2(rise, dz - mob.getBbWidth() * 0.5));
        player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, pitch);
        Legacies.data(player).setStamina(StaminaRules.MAX);
        return mob;
    }

    /** The client's copy of a mob the server spawned. */
    private static LivingEntity onClient(Minecraft mc, String name) {
        return mc.level.getEntity(MOBS.get(name).getId()) instanceof LivingEntity living ? living : null;
    }

    private static void aimAt(String name) {
        waitUntil("pyrokinesis: the crosshair is on the " + name, 40, mc -> mc.hitResult instanceof EntityHitResult hit
                && MOBS.containsKey(name) && hit.getEntity().getId() == MOBS.get(name).getId());
    }

    static void build() {
        step("pyrokinesis: set up", 5, mc -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui = false; // F1 would hide the hand too
            MOBS.clear();
            server(mc, (level, player) -> {
                buildRange(level, player, 24);
                Legacies.data(player).add(Legacy.LUMEN);
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            });
        });
        waitUntil("pyrokinesis: Lumen on the client", 200, mc -> clientData(mc).has(Legacy.LUMEN));
        step("pyrokinesis: before", 2, mc -> {
            check("not chosen, the hand does not burn", !clientData(mc).burningHand);
            screenshot(mc, "pyrokinesis_0_bare");
        });

        // --- switched on: the conjure's start, the fire over the whole hand, and there it stays
        choose("pyrokinesis: choose it", Ability.LUMEN_PYROKINESIS);
        waitUntil("pyrokinesis: the client hears it is lit", 20, mc -> clientData(mc).burningHand);
        for (int i = 0; i < 11; i++) {
            int shot = i;
            step("pyrokinesis: grow shot " + i, 0, mc -> screenshot(mc, String.format("pyrokinesis_1_grow_%02d", shot)));
        }
        step("pyrokinesis: lit on the server", 0, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            check("it is lit on the server", data.burningHand && data.isOn(Ability.LUMEN_PYROKINESIS));
            check("no fireball came of it", !data.fireball.active()
                    && level.getEntitiesOfClass(LumenFireball.class, new AABB(player.blockPosition()).inflate(30)).isEmpty());
            staminaBefore = data.stamina();
            markServerTick(level, "lit");
        }));
        step("pyrokinesis: held shot 1", 5, mc -> screenshot(mc, "pyrokinesis_2_held_a"));
        step("pyrokinesis: held shot 2", 10, mc -> screenshot(mc, "pyrokinesis_2_held_b"));
        step("pyrokinesis: held shot 3", 25, mc -> {
            screenshot(mc, "pyrokinesis_2_held_c");
            server(mc, (level, player) -> {
                LegacyData data = Legacies.data(player);
                double ticks = level.getServer().getTickCount() - NUM.get("lit");
                float used = staminaBefore - data.stamina();
                check("it stays lit (" + (int) ticks + " ticks)", data.burningHand);
                check("it costs nothing while it burns (" + fmt(used) + " in " + (int) ticks + " ticks)", Math.abs(used) < 0.01F);
                data.setStamina(50.0F);
                markServerTick(level, "half");
            });
        });
        step("pyrokinesis: stamina comes back", 50, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            check("stamina comes back while the hand burns (50 to " + fmt(data.stamina()) + " in "
                    + (int) (level.getServer().getTickCount() - NUM.get("half")) + " ticks)", data.burningHand && data.stamina() > 52.0F);
        }));
        step("pyrokinesis: third person front", 0, mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        for (int i = 0; i < 4; i++) {
            int shot = i;
            step("pyrokinesis: third person front shot " + i, 3, mc -> screenshot(mc, "pyrokinesis_3_third_person_front_" + shot));
        }
        step("pyrokinesis: third person back", 0, mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        step("pyrokinesis: third person back shot", 3, mc -> screenshot(mc, "pyrokinesis_3_third_person_back"));
        step("pyrokinesis: first person again", 0, mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));

        // --- a husk hit: it burns to ash from where the hand touched it
        step("pyrokinesis: a husk", 5, mc -> server(mc, (level, player) -> {
            Mob husk = spawn(level, player, EntityType.HUSK, 2.0, "husk");
            husk.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        }));
        aimAt("husk");
        step("pyrokinesis: before the hit", 0, mc -> screenshot(mc, "pyrokinesis_4_husk"));
        click("pyrokinesis: hit the husk");
        waitUntil("pyrokinesis: the husk burns", 20, mc -> Incineration.kind(MOBS.get("husk")) == Incineration.ASH);
        step("pyrokinesis: the hit's price", 0, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            check("the burning hit cost " + StaminaRules.BURNING_HIT + " (" + fmt(StaminaRules.MAX - data.stamina()) + ")",
                    Math.abs(StaminaRules.MAX - data.stamina() - StaminaRules.BURNING_HIT) < 0.5F);
            check("a hit in reach throws no fireball", !data.fireball.active()
                    && level.getEntitiesOfClass(LumenFireball.class, new AABB(player.blockPosition()).inflate(40)).isEmpty());
        }));
        for (int i = 0; i < 9; i++) {
            int shot = i;
            step("pyrokinesis: spread shot " + i, 0, mc -> screenshot(mc, String.format("pyrokinesis_5_spread_%02d", shot)));
        }
        step("pyrokinesis: the husk burned", 0, mc -> {
            LivingEntity seen = onClient(mc, "husk");
            FireFx.Body body = seen == null ? null : FireFx.body(seen);
            check("the client burns it from where the hand touched it", body != null && body.touched != null);
            if (body != null && body.touched != null) {
                // the player stands to its north (-z): the hand touched its near face, high on its body
                check("the touch is on its side facing the player (" + fmt(body.touched.x) + ", " + fmt(body.touched.y) + ", "
                        + fmt(body.touched.z) + " from its feet)", body.touched.z < -0.2F && body.touched.y > 0.3F);
                check("the flames reach the far side later (" + fmt(body.delay(0.0F, 0.0F, 0.3F)) + " ticks), where it touched at once",
                        body.delay(body.touched.x, body.touched.y, body.touched.z) == 0.0F
                                && body.delay(0.0F, 0.0F, 0.3F) > Incineration.SPREAD_TICKS * 0.5F);
            }
            server(mc, (level, player) -> {
                Mob husk = MOBS.get("husk");
                check("the husk died at once", husk.isDeadOrDying());
                check("no vanilla fire on it", husk.getRemainingFireTicks() <= 0);
                BlockPos under = husk.blockPosition().below();
                check("nothing blasted: the ground under it is still stone", level.getBlockState(under).is(Blocks.STONE));
                check("the hand still burns after the hit", Legacies.data(player).burningHand);
            });
        });
        step("pyrokinesis: charred shot", 4, mc -> screenshot(mc, "pyrokinesis_6_charred"));
        step("pyrokinesis: ash shot", 8, mc -> screenshot(mc, "pyrokinesis_7_ash"));
        waitUntil("pyrokinesis: the ash bursts", 40, mc -> MOBS.get("husk").isRemoved());

        // --- a pig: its loot comes out cooked, as from a fireball
        step("pyrokinesis: a pig", 5, mc -> server(mc, (level, player) -> spawn(level, player, EntityType.PIG, 1.8, "pig")));
        aimAt("pig");
        click("pyrokinesis: hit the pig");
        waitUntil("pyrokinesis: the pig burns", 20, mc -> Incineration.kind(MOBS.get("pig")) == Incineration.ASH);
        step("pyrokinesis: pig spread shot", 3, mc -> screenshot(mc, "pyrokinesis_8_pig"));
        waitUntil("pyrokinesis: the pig is gone", 40, mc -> MOBS.get("pig").isRemoved());
        step("pyrokinesis: the pig's loot", 2, mc -> server(mc, (level, player) -> {
            AABB area = new AABB(origin).inflate(20);
            int cooked = 0, raw = 0;
            for (ItemEntity drop : level.getEntitiesOfClass(ItemEntity.class, area)) {
                cooked += drop.getItem().is(Items.COOKED_PORKCHOP) ? drop.getItem().getCount() : 0;
                raw += drop.getItem().is(Items.PORKCHOP) ? drop.getItem().getCount() : 0;
            }
            check("the pig's loot came out cooked (" + cooked + " cooked, " + raw + " raw)", cooked > 0 && raw == 0);
        }));

        // --- an iron golem melts
        step("pyrokinesis: a golem", 5, mc -> server(mc, (level, player) -> spawn(level, player, EntityType.IRON_GOLEM, 2.4, "golem")));
        aimAt("golem");
        click("pyrokinesis: hit the golem");
        waitUntil("pyrokinesis: the golem melts", 20, mc -> Incineration.kind(MOBS.get("golem")) == Incineration.MOLTEN);
        step("pyrokinesis: golem shot 1", 2, mc -> {
            screenshot(mc, "pyrokinesis_9_golem_a");
            server(mc, (level, player) -> check("the golem died at once", MOBS.get("golem").isDeadOrDying()));
        });
        step("pyrokinesis: golem shot 2", 12, mc -> screenshot(mc, "pyrokinesis_9_golem_b"));
        waitUntil("pyrokinesis: the golem has run away", 80, mc -> MOBS.get("golem").isRemoved());

        // --- the Warden is not burned outright: 18 damage, and no fire
        step("pyrokinesis: a warden", 5, mc -> server(mc, (level, player) -> {
            Mob warden = spawn(level, player, EntityType.WARDEN, 2.2, "warden");
            warden.setSilent(true);
        }));
        aimAt("warden");
        click("pyrokinesis: hit the warden");
        step("pyrokinesis: the warden", 5, mc -> server(mc, (level, player) -> {
            Mob warden = MOBS.get("warden");
            float lost = warden.getMaxHealth() - warden.getHealth();
            check("the Warden lives and took the burn's 18 (" + fmt(lost) + ")", warden.isAlive() && Math.abs(lost - Incineration.DAMAGE) < 0.01F
                    && Incineration.kind(warden) == Incineration.NONE);
            check("no vanilla fire on the Warden", warden.getRemainingFireTicks() <= 0);
            warden.discard();
        }));

        // --- a click further off: a fireball that carries on from the hand's fire, pops off the hand and is thrown
        step("pyrokinesis: look at the sky", 10, mc -> server(mc, (level, player) -> {
            player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, -10.0F);
            Legacies.data(player).setStamina(StaminaRules.MAX);
        }));
        step("pyrokinesis: the held hand before the click", 0, mc -> screenshot(mc, "pyrokinesis_11_carry_held"));
        click("pyrokinesis: both on, click at the sky");
        // a shot every tick from the click: the held fire carries on into the conjure, draws together and pops
        String[] firstSeen = {null};
        for (int i = 0; i < 9; i++) {
            int shot = i;
            step("pyrokinesis: carry on shot " + i, 0, mc -> {
                FireballCast cast = clientData(mc).fireball;
                String at = cast.active() ? cast.phase().name().toLowerCase() + String.format("%02d", cast.age()) : "none";
                if (cast.active() && firstSeen[0] == null) {
                    firstSeen[0] = at;
                    check("a click at the sky: the fireball carries on from the hand's fire: first seen at " + at + ", its conjure starting at tick "
                            + FireballCast.HANDS_HOLD_TICKS, (cast.phase() == FireballCast.Phase.CONJURE && cast.age() >= FireballCast.HANDS_HOLD_TICKS)
                            || cast.phase() == FireballCast.Phase.POP);
                }
                screenshot(mc, String.format("pyrokinesis_11_carry_%02d_%s", shot, at));
            });
        }
        step("pyrokinesis: a fireball came", 0, mc -> check("a click at the sky conjures a fireball", firstSeen[0] != null));
        waitUntil("pyrokinesis: the ball hovers", 20, mc -> clientData(mc).fireball.phase() == FireballCast.Phase.HOVER);
        step("pyrokinesis: hover shot", 10, mc -> {
            screenshot(mc, "pyrokinesis_12_hover");
            server(mc, (level, player) -> {
                LegacyData data = Legacies.data(player);
                check("the ball hovers and grows (" + data.fireball.charge() + " ticks grown)", data.fireball.phase() == FireballCast.Phase.HOVER
                        && data.fireball.charge() > 0);
                check("Pyrokinesis stays chosen under the ball", data.isOn(Ability.LUMEN_PYROKINESIS));
            });
        });
        click("pyrokinesis: throw it");
        waitUntil("pyrokinesis: it flies", 30, mc -> !mc.level.getEntitiesOfClass(LumenFireball.class, new AABB(mc.player.blockPosition()).inflate(60)).isEmpty());
        waitUntil("pyrokinesis: the throw is over", 30, mc -> !clientData(mc).fireball.active());
        for (int i = 0; i < 7; i++) {
            int shot = i;
            step("pyrokinesis: regrow shot " + i, 1, mc -> screenshot(mc, String.format("pyrokinesis_13_regrow_%02d", shot)));
        }
        step("pyrokinesis: after the throw", 0, mc -> server(mc, (level, player) ->
                check("after the throw the hand burns on", Legacies.data(player).burningHand && !Legacies.data(player).fireball.active())));

        // --- Cryokinesis chosen puts Pyrokinesis away (one left-click ability at a time), and the hand goes out
        step("pyrokinesis: Glacen too", 0, mc -> server(mc, (level, player) -> Legacies.data(player).add(Legacy.GLACEN)));
        waitUntil("pyrokinesis: Glacen on the client", 40, mc -> clientData(mc).has(Legacy.GLACEN));
        choose("pyrokinesis: choose Cryokinesis", Ability.GLACEN_CRYOKINESIS);
        waitUntil("pyrokinesis: out for Cryokinesis", 20, mc -> !clientData(mc).burningHand);
        step("pyrokinesis: Cryokinesis chosen", 0, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            check("choosing Cryokinesis put Pyrokinesis away and the hand went out", data.isOn(Ability.GLACEN_CRYOKINESIS)
                    && !data.isOn(Ability.LUMEN_PYROKINESIS) && !data.burningHand);
        }));
        choose("pyrokinesis: Pyrokinesis again", Ability.LUMEN_PYROKINESIS);
        waitUntil("pyrokinesis: lit again for the rest", 20, mc -> clientData(mc).burningHand);
        step("pyrokinesis: Cryokinesis put away", 0, mc -> server(mc, (level, player) ->
                check("choosing Pyrokinesis put Cryokinesis away", !Legacies.data(player).isOn(Ability.GLACEN_CRYOKINESIS))));

        // --- put away on the menu (chosen again): it goes out
        choose("pyrokinesis: put away", Ability.LUMEN_PYROKINESIS);
        waitUntil("pyrokinesis: out", 20, mc -> !clientData(mc).burningHand);
        // going out is the lighting run backwards: the flames draw back from the fingertips to the wrist in 6 ticks
        for (int i = 0; i < 7; i++) {
            int shot = i;
            step("pyrokinesis: going out shot " + i, 0, mc -> screenshot(mc, String.format("pyrokinesis_12_going_out_%02d", shot)));
        }
        step("pyrokinesis: off shot", 6, mc -> {
            screenshot(mc, "pyrokinesis_12_switched_off");
            server(mc, (level, player) -> check("put away, it is out on the server", !Legacies.data(player).burningHand));
        });

        // --- the stamina emptied by a fireball: the hand goes out, the ball on it is still thrown, Pyrokinesis stays chosen (28 Dec 2026)
        step("pyrokinesis: no overexertion", 0, mc -> overexertion(false));
        choose("pyrokinesis: choose it again", Ability.LUMEN_PYROKINESIS);
        waitUntil("pyrokinesis: lit again", 20, mc -> clientData(mc).burningHand);
        step("pyrokinesis: almost empty", 10, mc -> server(mc, (level, player) -> Legacies.data(player).setStamina(5.0F)));
        click("pyrokinesis: a fireball it cannot pay for in full");
        waitUntil("pyrokinesis: exhausted, the ball hovers", 40, mc -> clientData(mc).fireball.phase() == FireballCast.Phase.HOVER);
        step("pyrokinesis: exhausted with a ball", 2, mc -> {
            screenshot(mc, "pyrokinesis_13_exhausted_ball");
            server(mc, (level, player) -> {
                LegacyData data = Legacies.data(player);
                check("the conjure emptied the stamina: exhausted", data.exhausted());
                check("the ball stays on the hand, Pyrokinesis still chosen", data.fireball.active() && data.isOn(Ability.LUMEN_PYROKINESIS));
                check("the hand does not burn under it", !data.burningHand);
            });
        });
        click("pyrokinesis: throw it exhausted");
        waitUntil("pyrokinesis: thrown exhausted", 30, mc -> !mc.level.getEntitiesOfClass(LumenFireball.class, new AABB(mc.player.blockPosition()).inflate(60)).isEmpty());
        step("pyrokinesis: after the throw", 10, mc -> {
        });
        for (int i = 0; i < 4; i++) {
            int shot = i;
            step("pyrokinesis: after shot " + i, 1, mc -> screenshot(mc, String.format("pyrokinesis_14_out_%02d", shot)));
        }
        step("pyrokinesis: emptied", 0, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            check("the ball was thrown even so, and Pyrokinesis stays chosen", data.isOn(Ability.LUMEN_PYROKINESIS) && !data.fireball.active());
            check("and the hand is out", !data.burningHand);
            data.setStamina(StaminaRules.MAX - 10.0F);
            data.lastDrainTick = player.tickCount;
        }));
        step("pyrokinesis: not yet full", 4, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            check("not yet full (" + fmt(data.stamina()) + "): still exhausted, the hand still out", data.exhausted() && !data.burningHand
                    && data.isOn(Ability.LUMEN_PYROKINESIS));
        }));
        waitUntil("pyrokinesis: full again", 100, mc -> clientData(mc).burningHand);
        step("pyrokinesis: lit at full", 0, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            check("the bar full again: no longer exhausted, the hand burns again by itself (" + fmt(data.stamina()) + ")",
                    !data.exhausted() && data.burningHand && data.stamina() >= StaminaRules.MAX);
        }));

        // --- a save from before: Fireball chosen loads as Pyrokinesis chosen, Flaming Hands is dropped
        step("pyrokinesis: an old save", 0, mc -> server(mc, (level, player) -> {
            CompoundTag tag = Legacies.data(player).save();
            ListTag on = new ListTag();
            on.add(StringTag.valueOf("lumen.fireball"));
            on.add(StringTag.valueOf("lumen.flaming_hands"));
            tag.put("on", on);
            LegacyData old = new LegacyData();
            old.load(tag);
            String saved = old.save().getList("on", Tag.TAG_STRING).toString();
            check("an old save with Fireball chosen loads with Pyrokinesis chosen", old.isOn(Ability.LUMEN_PYROKINESIS));
            check("and keeps neither old name (" + saved + ")", !saved.contains("lumen.fireball") && !saved.contains("flaming"));
        }));
        step("pyrokinesis: done", 0, mc -> {
            StaminaSettings.load();
            server(mc, (level, player) -> {
                Legacies.data(player).setExhausted(false);
                Legacies.data(player).setStamina(StaminaRules.MAX);
            });
        });
    }
}
