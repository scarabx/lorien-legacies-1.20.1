package net.scarab.lorienlegacies.autotest;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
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
 * Flaming Hands (piece 13): switched on, the fireball's fire grows over the hand from the wrist and stays,
 * draining stamina; a hit burns the mob to ash (an iron golem melts) at once, the flames spreading from where the
 * hand touched, with no vanilla fire and no blast; the Warden takes 18 damage; with Fireball chosen too, a hit in
 * reach is the burning hand's and a click further off throws a fireball that carries on from the hand's fire;
 * emptied stamina puts it out and turns it off.
 * Screenshots go to run-autotest/screenshots/flaminghands_*.
 */
final class FlamingHandsScenario {
    private static final Map<String, Mob> MOBS = new HashMap<>();
    private static float staminaBefore;

    private FlamingHandsScenario() {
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
        waitUntil("flaminghands: the crosshair is on the " + name, 40, mc -> mc.hitResult instanceof EntityHitResult hit
                && MOBS.containsKey(name) && hit.getEntity().getId() == MOBS.get(name).getId());
    }

    static void build() {
        step("flaminghands: set up", 5, mc -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui = false; // F1 would hide the hand too
            MOBS.clear();
            server(mc, (level, player) -> {
                buildRange(level, player, 24);
                Legacies.data(player).add(Legacy.LUMEN);
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            });
        });
        waitUntil("flaminghands: Lumen on the client", 200, mc -> clientData(mc).has(Legacy.LUMEN));
        step("flaminghands: before", 2, mc -> {
            check("switched off, the hand does not burn", !clientData(mc).flamingHandsLit);
            screenshot(mc, "flaminghands_0_bare");
        });

        // --- switched on: the conjure's start, the fire over the whole hand, and there it stays
        choose("flaminghands: switch on", Ability.LUMEN_FLAMING_HANDS);
        waitUntil("flaminghands: the client hears it is lit", 20, mc -> clientData(mc).flamingHandsLit);
        for (int i = 0; i < 11; i++) {
            int shot = i;
            step("flaminghands: grow shot " + i, 0, mc -> screenshot(mc, String.format("flaminghands_1_grow_%02d", shot)));
        }
        step("flaminghands: lit on the server", 0, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            check("it is lit on the server", data.flamingHandsLit && data.isOn(Ability.LUMEN_FLAMING_HANDS));
            check("no fireball came of it", !data.fireball.active()
                    && level.getEntitiesOfClass(LumenFireball.class, new AABB(player.blockPosition()).inflate(30)).isEmpty());
            staminaBefore = data.stamina();
            markServerTick(level, "lit");
        }));
        step("flaminghands: held shot 1", 5, mc -> screenshot(mc, "flaminghands_2_held_a"));
        step("flaminghands: held shot 2", 10, mc -> screenshot(mc, "flaminghands_2_held_b"));
        step("flaminghands: held shot 3", 25, mc -> {
            screenshot(mc, "flaminghands_2_held_c");
            server(mc, (level, player) -> {
                LegacyData data = Legacies.data(player);
                double ticks = level.getServer().getTickCount() - NUM.get("lit");
                float used = staminaBefore - data.stamina();
                check("it stays lit (" + (int) ticks + " ticks)", data.flamingHandsLit);
                check("it drains stamina while lit: " + fmt(used) + " in " + (int) ticks + " ticks, " + StaminaRules.FLAMING_HANDS_PER_TICK + " a tick",
                        Math.abs(used - ticks * StaminaRules.FLAMING_HANDS_PER_TICK) < 3 * StaminaRules.FLAMING_HANDS_PER_TICK);
            });
        });
        step("flaminghands: third person front", 0, mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        step("flaminghands: third person front shot", 3, mc -> screenshot(mc, "flaminghands_3_third_person_front"));
        step("flaminghands: third person back", 0, mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        step("flaminghands: third person back shot", 3, mc -> screenshot(mc, "flaminghands_3_third_person_back"));
        step("flaminghands: first person again", 0, mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));

        // --- a husk hit: it burns to ash from where the hand touched it
        step("flaminghands: a husk", 5, mc -> server(mc, (level, player) -> {
            Mob husk = spawn(level, player, EntityType.HUSK, 2.0, "husk");
            husk.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        }));
        aimAt("husk");
        step("flaminghands: before the hit", 0, mc -> screenshot(mc, "flaminghands_4_husk"));
        click("flaminghands: hit the husk");
        waitUntil("flaminghands: the husk burns", 20, mc -> Incineration.kind(MOBS.get("husk")) == Incineration.ASH);
        for (int i = 0; i < 9; i++) {
            int shot = i;
            step("flaminghands: spread shot " + i, 0, mc -> screenshot(mc, String.format("flaminghands_5_spread_%02d", shot)));
        }
        step("flaminghands: the husk burned", 0, mc -> {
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
                check("the hand still burns after the hit", Legacies.data(player).flamingHandsLit);
            });
        });
        step("flaminghands: charred shot", 4, mc -> screenshot(mc, "flaminghands_6_charred"));
        step("flaminghands: ash shot", 8, mc -> screenshot(mc, "flaminghands_7_ash"));
        waitUntil("flaminghands: the ash bursts", 40, mc -> MOBS.get("husk").isRemoved());

        // --- a pig: its loot comes out cooked, as from a fireball
        step("flaminghands: a pig", 5, mc -> server(mc, (level, player) -> spawn(level, player, EntityType.PIG, 1.8, "pig")));
        aimAt("pig");
        click("flaminghands: hit the pig");
        waitUntil("flaminghands: the pig burns", 20, mc -> Incineration.kind(MOBS.get("pig")) == Incineration.ASH);
        step("flaminghands: pig spread shot", 3, mc -> screenshot(mc, "flaminghands_8_pig"));
        waitUntil("flaminghands: the pig is gone", 40, mc -> MOBS.get("pig").isRemoved());
        step("flaminghands: the pig's loot", 2, mc -> server(mc, (level, player) -> {
            AABB area = new AABB(origin).inflate(20);
            int cooked = 0, raw = 0;
            for (ItemEntity drop : level.getEntitiesOfClass(ItemEntity.class, area)) {
                cooked += drop.getItem().is(Items.COOKED_PORKCHOP) ? drop.getItem().getCount() : 0;
                raw += drop.getItem().is(Items.PORKCHOP) ? drop.getItem().getCount() : 0;
            }
            check("the pig's loot came out cooked (" + cooked + " cooked, " + raw + " raw)", cooked > 0 && raw == 0);
        }));

        // --- an iron golem melts
        step("flaminghands: a golem", 5, mc -> server(mc, (level, player) -> spawn(level, player, EntityType.IRON_GOLEM, 2.4, "golem")));
        aimAt("golem");
        click("flaminghands: hit the golem");
        waitUntil("flaminghands: the golem melts", 20, mc -> Incineration.kind(MOBS.get("golem")) == Incineration.MOLTEN);
        step("flaminghands: golem shot 1", 2, mc -> {
            screenshot(mc, "flaminghands_9_golem_a");
            server(mc, (level, player) -> check("the golem died at once", MOBS.get("golem").isDeadOrDying()));
        });
        step("flaminghands: golem shot 2", 12, mc -> screenshot(mc, "flaminghands_9_golem_b"));
        waitUntil("flaminghands: the golem has run away", 80, mc -> MOBS.get("golem").isRemoved());

        // --- the Warden is not burned outright: 18 damage, and no fire
        step("flaminghands: a warden", 5, mc -> server(mc, (level, player) -> {
            Mob warden = spawn(level, player, EntityType.WARDEN, 2.2, "warden");
            warden.setSilent(true);
        }));
        aimAt("warden");
        click("flaminghands: hit the warden");
        step("flaminghands: the warden", 5, mc -> server(mc, (level, player) -> {
            Mob warden = MOBS.get("warden");
            float lost = warden.getMaxHealth() - warden.getHealth();
            check("the Warden lives and took the burn's 18 (" + fmt(lost) + ")", warden.isAlive() && Math.abs(lost - Incineration.DAMAGE) < 0.01F
                    && Incineration.kind(warden) == Incineration.NONE);
            check("no vanilla fire on the Warden", warden.getRemainingFireTicks() <= 0);
            warden.discard();
        }));

        // --- both on: a click on a mob in reach is the burning hand's hit; further off, a fireball that carries on
        // from the hand's fire, pops off the hand and is thrown as always
        choose("flaminghands: choose Fireball too", Ability.LUMEN_FIREBALL);
        waitUntil("flaminghands: Fireball chosen", 40, mc -> clientData(mc).isOn(Ability.LUMEN_FIREBALL));
        step("flaminghands: a husk in reach", 10, mc -> server(mc, (level, player) -> spawn(level, player, EntityType.HUSK, 2.0, "husk2")));
        aimAt("husk2");
        click("flaminghands: both on, hit the husk");
        waitUntil("flaminghands: the husk burns", 20, mc -> Incineration.kind(MOBS.get("husk2")) == Incineration.ASH);
        step("flaminghands: both on, a hit in reach", 6, mc -> {
            screenshot(mc, "flaminghands_10_both_hit");
            check("no fireball came of the hit (client)", !clientData(mc).fireball.active());
            server(mc, (level, player) -> {
                check("both on, a hit in reach is the burning hand's: no fireball", !Legacies.data(player).fireball.active()
                        && level.getEntitiesOfClass(LumenFireball.class, new AABB(player.blockPosition()).inflate(40)).isEmpty());
                check("the hand still burns", Legacies.data(player).flamingHandsLit);
            });
        });
        waitUntil("flaminghands: the husk is gone", 40, mc -> MOBS.get("husk2").isRemoved());
        step("flaminghands: look at the sky", 10, mc -> server(mc, (level, player) -> {
            player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, -10.0F);
            Legacies.data(player).setStamina(StaminaRules.MAX);
        }));
        step("flaminghands: the held hand before the click", 0, mc -> screenshot(mc, "flaminghands_11_carry_held"));
        click("flaminghands: both on, click at the sky");
        // a shot every tick from the click: the held fire carries on into the conjure, draws together and pops
        String[] firstSeen = {null};
        for (int i = 0; i < 9; i++) {
            int shot = i;
            step("flaminghands: carry on shot " + i, 0, mc -> {
                FireballCast cast = clientData(mc).fireball;
                String at = cast.active() ? cast.phase().name().toLowerCase() + String.format("%02d", cast.age()) : "none";
                if (cast.active() && firstSeen[0] == null) {
                    firstSeen[0] = at;
                    check("the fireball carries on from the hand's fire: first seen at " + at + ", its conjure starting at tick "
                            + FireballCast.HANDS_HOLD_TICKS, (cast.phase() == FireballCast.Phase.CONJURE && cast.age() >= FireballCast.HANDS_HOLD_TICKS)
                            || cast.phase() == FireballCast.Phase.POP);
                }
                screenshot(mc, String.format("flaminghands_11_carry_%02d_%s", shot, at));
            });
        }
        step("flaminghands: a fireball came", 0, mc -> check("a click at the sky with both on conjures a fireball", firstSeen[0] != null));
        waitUntil("flaminghands: the ball hovers", 20, mc -> clientData(mc).fireball.phase() == FireballCast.Phase.HOVER);
        step("flaminghands: hover shot", 10, mc -> {
            screenshot(mc, "flaminghands_12_hover");
            server(mc, (level, player) -> {
                LegacyData data = Legacies.data(player);
                check("the ball hovers and grows (" + data.fireball.charge() + " ticks grown)", data.fireball.phase() == FireballCast.Phase.HOVER
                        && data.fireball.charge() > 0);
                check("Flaming Hands stays on under the ball", data.flamingHandsLit);
            });
        });
        click("flaminghands: throw it");
        waitUntil("flaminghands: it flies", 30, mc -> !mc.level.getEntitiesOfClass(LumenFireball.class, new AABB(mc.player.blockPosition()).inflate(60)).isEmpty());
        waitUntil("flaminghands: the throw is over", 30, mc -> !clientData(mc).fireball.active());
        for (int i = 0; i < 7; i++) {
            int shot = i;
            step("flaminghands: regrow shot " + i, 1, mc -> screenshot(mc, String.format("flaminghands_13_regrow_%02d", shot)));
        }
        step("flaminghands: after the throw", 0, mc -> server(mc, (level, player) ->
                check("after the throw the hand burns on", Legacies.data(player).flamingHandsLit && !Legacies.data(player).fireball.active())));

        // --- Fireball alone conjures from the wrist, as always
        choose("flaminghands: Flaming Hands off for Fireball alone", Ability.LUMEN_FLAMING_HANDS);
        waitUntil("flaminghands: out for Fireball alone", 20, mc -> !clientData(mc).flamingHandsLit);
        click("flaminghands: Fireball alone");
        waitUntil("flaminghands: a fireball alone", 10, mc -> clientData(mc).fireball.active());
        step("flaminghands: Fireball alone starts at the wrist", 0, mc -> {
            FireballCast cast = clientData(mc).fireball;
            check("Fireball alone conjures from the start, not from the hand's frame (" + cast.phase() + " " + cast.age() + ")",
                    cast.phase() == FireballCast.Phase.CONJURE && cast.age() < FireballCast.HANDS_HOLD_TICKS);
        });
        waitUntil("flaminghands: Fireball alone hovers", 30, mc -> clientData(mc).fireball.phase() == FireballCast.Phase.HOVER);
        click("flaminghands: Fireball alone thrown");
        waitUntil("flaminghands: Fireball alone's throw is over", 30, mc -> !clientData(mc).fireball.active());
        choose("flaminghands: put Fireball away", Ability.LUMEN_FIREBALL);
        choose("flaminghands: Flaming Hands on again", Ability.LUMEN_FLAMING_HANDS);
        waitUntil("flaminghands: lit again for the rest", 20, mc -> clientData(mc).flamingHandsLit);

        // --- switched off on the menu: it goes out
        choose("flaminghands: switch off", Ability.LUMEN_FLAMING_HANDS);
        waitUntil("flaminghands: out", 20, mc -> !clientData(mc).flamingHandsLit);
        step("flaminghands: off shot", 6, mc -> {
            screenshot(mc, "flaminghands_12_switched_off");
            server(mc, (level, player) -> check("switched off, it is out on the server", !Legacies.data(player).flamingHandsLit));
        });

        // --- stamina emptied: it goes out and turns off
        step("flaminghands: no overexertion", 0, mc -> overexertion(false));
        choose("flaminghands: switch on again", Ability.LUMEN_FLAMING_HANDS);
        waitUntil("flaminghands: lit again", 20, mc -> clientData(mc).flamingHandsLit);
        step("flaminghands: almost empty", 12, mc -> server(mc, (level, player) -> Legacies.data(player).setStamina(0.3F)));
        waitUntil("flaminghands: the stamina ran out", 30, mc -> !clientData(mc).flamingHandsLit);
        for (int i = 0; i < 5; i++) {
            int shot = i;
            step("flaminghands: going out shot " + i, 0, mc -> screenshot(mc, String.format("flaminghands_13_out_%02d", shot)));
        }
        step("flaminghands: emptied", 0, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            check("the stamina is empty: exhausted", data.exhausted());
            check("it went out", !data.flamingHandsLit);
            check("and turned off (the switch is off)", !data.isOn(Ability.LUMEN_FLAMING_HANDS));
        }));
        step("flaminghands: off on the client", 2, mc -> check("the menu shows it off", !clientData(mc).isOn(Ability.LUMEN_FLAMING_HANDS)));
        choose("flaminghands: choose it exhausted", Ability.LUMEN_FLAMING_HANDS);
        step("flaminghands: chosen exhausted", 6, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            check("chosen while exhausted, it does not light", !data.flamingHandsLit);
            check("and turns straight off again", !data.isOn(Ability.LUMEN_FLAMING_HANDS));
        }));
        step("flaminghands: done", 0, mc -> {
            StaminaSettings.load();
            server(mc, (level, player) -> {
                Legacies.data(player).setExhausted(false);
                Legacies.data(player).setStamina(StaminaRules.MAX);
            });
        });
    }
}
