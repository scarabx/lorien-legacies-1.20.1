package net.scarab.lorienlegacies.autotest;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.scarab.lorienlegacies.ability.Freezing;
import net.scarab.lorienlegacies.ability.HandCast;
import net.scarab.lorienlegacies.ability.Incineration;
import net.scarab.lorienlegacies.client.ice.IceFx;
import net.scarab.lorienlegacies.client.tutorial.Hologram;
import net.scarab.lorienlegacies.client.tutorial.Script;
import net.scarab.lorienlegacies.client.tutorial.Tutorials;
import net.scarab.lorienlegacies.client.vr.Vr;
import net.scarab.lorienlegacies.content.GlacenIcicle;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;
import net.scarab.lorienlegacies.network.Packets;
import net.scarab.lorienlegacies.stamina.StaminaRules;

import java.util.HashMap;
import java.util.Map;

import static net.scarab.lorienlegacies.autotest.LorienAutotest.*;

/**
 * Cryokinesis (piece 22: Glacen's Iceball, Icicles and Ice Hands as one). "cryokinesis", flat: chosen, a cloud of icy
 * air grows over the hand from the wrist and stays; a hit in reach encases the mob in ice (no vanilla damage), the
 * cold hurting it; a second hit cracks it and shatters it with its ice; ice left alone holds until the mob dies of the
 * cold, then breaks off it; an impale on a mob in ice kills it with no shatter; a click further off forms an
 * icicle over the hand, held more form up to three, the next click launches them in a fan (only one strikes a mob far
 * off); both clicks looking at a mob raise spikes from the ground that impale it (a zombie, a spider, a chicken: each its
 * own way), hold it three seconds and let it fall; the tutorial's scene plays. "cryokinesisvr" (needs a Vivecraft jar):
 * the frost hand and the icicles on the real hand, in the eye. Screenshots: run-autotest/screenshots/cryo_*.
 */
final class CryokinesisScenario {
    private static final InputConstants.Key LEFT = InputConstants.Type.MOUSE.getOrCreate(0);
    private static final InputConstants.Key RIGHT = InputConstants.Type.MOUSE.getOrCreate(1);
    private static final Map<String, Mob> MOBS = new HashMap<>();
    private static float staminaBefore;

    private CryokinesisScenario() {
    }

    private static LegacyData clientData(Minecraft mc) {
        return Legacies.data(mc.player);
    }

    private static void click(String name) {
        step(name + ": press", 0, mc -> {
            KeyMapping.set(LEFT, true);
            KeyMapping.click(LEFT);
        });
        step(name + ": release", 1, mc -> KeyMapping.set(LEFT, false));
    }

    private static void bothClick(String name) {
        step(name + ": left", 0, mc -> {
            KeyMapping.set(LEFT, true);
            KeyMapping.click(LEFT);
        });
        step(name + ": right", 1, mc -> {
            KeyMapping.set(RIGHT, true);
            KeyMapping.click(RIGHT);
        });
        step(name + ": release", 1, mc -> {
            KeyMapping.set(LEFT, false);
            KeyMapping.set(RIGHT, false);
        });
    }

    /** A mob standing still {@code dz} blocks in front of the player, facing them; the player looks at its middle. */
    private static Mob spawn(ServerLevel level, ServerPlayer player, EntityType<? extends Mob> type, double dz, String name) {
        level.getEntitiesOfClass(ItemEntity.class, new AABB(origin).inflate(40)).forEach(e -> e.discard());
        Mob mob = type.create(level);
        mob.moveTo(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5 + dz, 180.0F, 0.0F);
        mob.setYHeadRot(180.0F);
        mob.setYBodyRot(180.0F);
        mob.setNoAi(true);
        mob.setPersistenceRequired();
        level.addFreshEntity(mob);
        MOBS.put(name, mob);
        double rise = player.getEyeY() - (origin.getY() + mob.getBbHeight() * 0.5);
        float pitch = (float) Math.toDegrees(Math.atan2(rise, dz - mob.getBbWidth() * 0.5));
        player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, pitch);
        Legacies.data(player).setStamina(StaminaRules.MAX);
        return mob;
    }

    private static void aimAt(String who, String name) {
        waitUntil(who + ": the crosshair is on the " + name, 40, mc -> mc.hitResult instanceof EntityHitResult hit
                && MOBS.containsKey(name) && hit.getEntity().getId() == MOBS.get(name).getId());
    }

    private static LivingEntity onClient(Minecraft mc, String name) {
        return MOBS.containsKey(name) && mc.level.getEntity(MOBS.get(name).getId()) instanceof LivingEntity living ? living : null;
    }

    private static void shots(String who, String name, int count, int every) {
        for (int i = 0; i < count; i++) {
            int shot = i;
            step(who + ": " + name + " shot " + i, i == 0 ? 0 : every, mc -> screenshot(mc, String.format("cryo_%s_%02d", name, shot)));
        }
    }

    private static void setUp(String who) {
        step(who + ": set up", 5, mc -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui = false;
            MOBS.clear();
            server(mc, (level, player) -> {
                buildRange(level, player, 40);
                // ground out to the far targets: the impale's spikes rise from it (the range is a small pad in the sky)
                for (int dx = -6; dx <= 6; dx++) {
                    for (int dz = -4; dz <= 22; dz++) {
                        level.setBlock(origin.offset(dx, -1, dz), net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState(), 2);
                        level.setBlock(origin.offset(dx, -2, dz), net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState(), 2);
                    }
                }
                Legacies.data(player).add(Legacy.GLACEN);
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, 10.0F);
            });
        });
        waitUntil(who + ": Glacen on the client", 200, mc -> clientData(mc).has(Legacy.GLACEN));
    }

    static void build() {
        String who = "cryokinesis";
        setUp(who);
        step(who + ": before", 2, mc -> {
            check("not chosen, no frost on the hand", !clientData(mc).frostHand);
            screenshot(mc, "cryo_0_bare");
        });

        // --- chosen: the cloud of icy air grows from the wrist over the hand, and stays
        step(who + ": choose it", 0, mc -> ClientPlayNetworking.send(new Packets.Choose(Ability.GLACEN_CRYOKINESIS.id)));
        waitUntil(who + ": the client hears of the frost", 20, mc -> clientData(mc).frostHand);
        shots(who, "1_grow", 8, 1);
        step(who + ": on, on the server", 0, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            check("the frost hand is on on the server", data.frostHand && data.isOn(Ability.GLACEN_CRYOKINESIS));
            check("no icicle came of it", !data.icicles.active());
            staminaBefore = data.stamina();
        }));
        step(who + ": held shot", 20, mc -> {
            screenshot(mc, "cryo_2_held");
            server(mc, (level, player) -> check("the frost hand costs nothing while on (" + fmt(staminaBefore) + " -> "
                    + fmt(Legacies.data(player).stamina()) + ")", Legacies.data(player).stamina() >= staminaBefore - 0.01F));
        });
        step(who + ": third person front", 0, mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        step(who + ": third person shot", 3, mc -> screenshot(mc, "cryo_2_third_person"));
        step(who + ": first person again", 0, mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));

        // --- a hit in reach: the pig is encased, takes no hit of the game's own, and the ice grows from the hand
        step(who + ": a pig up close", 5, mc -> server(mc, (level, player) -> spawn(level, player, EntityType.PIG, 2.2, "pig")));
        aimAt(who, "pig");
        click(who + ": hit the pig");
        step(who + ": encased on the server", 1, mc -> server(mc, (level, player) -> {
            Mob pig = MOBS.get("pig");
            check("the pig is encased (" + Freezing.encased(pig) + ")", Freezing.encased(pig) > 0);
            check("the hit did none of the game's damage (" + fmt(pig.getHealth()) + ")", pig.getHealth() >= pig.getMaxHealth() - 0.01F);
            float spent = StaminaRules.MAX - Legacies.data(player).stamina();
            check("a frost hit costs " + StaminaRules.FROST_HIT + " (" + fmt(spent) + ")", Math.abs(spent - StaminaRules.FROST_HIT) < 0.5F);
        }));
        shots(who, "3_encase", 8, 1);
        step(who + ": encased on the client", 0, mc -> check("the client draws the pig in ice", IceFx.encasedCount() >= 1));
        step(who + ": third person side", 0, mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        step(who + ": encased third person shot", 3, mc -> screenshot(mc, "cryo_3_encased_third"));
        step(who + ": first person", 0, mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        step(who + ": the cold hurts it", 30, mc -> server(mc, (level, player) -> {
            Mob pig = MOBS.get("pig");
            check("the cold hurts the pig (" + fmt(pig.getHealth()) + ")", pig.getHealth() < pig.getMaxHealth());
            check("it is still encased", Freezing.encased(pig) > 0);
        }));
        // --- a second hit: the ice cracks, and a moment later it shatters with its ice
        aimAt(who, "pig");
        click(who + ": break the ice");
        step(who + ": cracking first", 0, mc -> server(mc, (level, player) -> {
            Mob pig = MOBS.get("pig");
            check("the hit cracks the ice: the pig is still in it, alive", pig.isAlive() && Freezing.encased(pig) > 0);
        }));
        step(who + ": crack shot", 1, mc -> screenshot(mc, "cryo_4_struck"));
        step(who + ": shattered on the server", Freezing.STRIKE_TICKS + 1, mc -> server(mc, (level, player) -> {
            Mob pig = MOBS.get("pig");
            check("the pig shattered (kind " + Incineration.kind(pig) + ", alive " + pig.isAlive() + ")",
                    !pig.isAlive() && Incineration.kind(pig) == Freezing.SHATTERED);
        }));
        shots(who, "4_shatter", 8, 1);
        step(who + ": shards on the client", 0, mc -> check("chunks of ice and pig fly (" + IceFx.chunkCount() + ")", IceFx.chunkCount() > 10));
        step(who + ": the pig's loot", 10, mc -> server(mc, (level, player) -> {
            check("the pig is gone", MOBS.get("pig").isRemoved());
            boolean raw = !level.getEntitiesOfClass(ItemEntity.class, new AABB(origin).inflate(6),
                    e -> e.getItem().is(net.minecraft.world.item.Items.PORKCHOP)).isEmpty();
            boolean cooked = !level.getEntitiesOfClass(ItemEntity.class, new AABB(origin).inflate(6),
                    e -> e.getItem().is(net.minecraft.world.item.Items.COOKED_PORKCHOP)).isEmpty();
            // (or the player, standing by it, picked it up)
            raw |= player.getInventory().countItem(net.minecraft.world.item.Items.PORKCHOP) > 0;
            cooked |= player.getInventory().countItem(net.minecraft.world.item.Items.COOKED_PORKCHOP) > 0;
            check("it dropped raw pork, not cooked (raw " + raw + ", cooked " + cooked + ")", raw && !cooked);
        }));

        // --- ice left alone holds until what is in it dies (the user, 26 Dec 2026): never thaws; then it cracks and breaks
        //     off the body, which falls. A zombie in the sun: the ice puts its fire out and the sun's fire does not break
        //     the ice (only something that strikes it does)
        step(who + ": a zombie up close", 5, mc -> server(mc, (level, player) -> spawn(level, player, EntityType.ZOMBIE, 2.2, "zombie")));
        aimAt(who, "zombie");
        click(who + ": freeze the zombie");
        step(who + ": zombie encased", 2, mc -> server(mc, (level, player) ->
                check("the zombie is encased", Freezing.encased(MOBS.get("zombie")) > 0)));
        step(who + ": in the sun", 60, mc -> server(mc, (level, player) -> {
            Mob zombie = MOBS.get("zombie");
            check("in the sun, the ice holds (" + Freezing.encased(zombie) + ") and the zombie is not burning", Freezing.encased(zombie) > 0 && !zombie.isOnFire());
        }));
        step(who + ": past the old thaw", Freezing.ENCASE_TICKS - 40, mc -> server(mc, (level, player) -> {
            Mob zombie = MOBS.get("zombie");
            check("after more than 10 seconds the ice still holds it (" + Freezing.encased(zombie) + "), hurt ("
                    + fmt(zombie.getHealth()) + ")", Freezing.encased(zombie) > 0 && zombie.isAlive() && zombie.getHealth() < zombie.getMaxHealth());
            zombie.setHealth(1.5F);                              // (the rest of its 20 hearts' worth of cold, skipped)
        }));
        waitUntil(who + ": frozen to death", 60, mc -> Incineration.kind(MOBS.get("zombie")) == Freezing.FROZEN);
        step(who + ": dead in the ice", 2, mc -> {
            screenshot(mc, "cryo_5_frozen_dead");
            check("the client still draws the ice round the dead zombie", IceFx.encasedCount() == 1);
            server(mc, (level, player) -> {
                Mob zombie = MOBS.get("zombie");
                check("it died of the cold, still in its ice", !zombie.isAlive() && Freezing.encased(zombie) > 0);
            });
        });
        step(who + ": cracking", Freezing.FROZEN_HOLD_TICKS - 10, mc -> screenshot(mc, "cryo_5_cracking"));
        waitUntil(who + ": the ice breaks", 30, mc -> Incineration.kind(MOBS.get("zombie")) == Freezing.FALLEN);
        step(who + ": ice broken", 3, mc -> {
            screenshot(mc, "cryo_5_ice_breaks");
            check("the client let go of the ice", IceFx.encasedCount() == 0);
        });
        step(who + ": falling", 6, mc -> screenshot(mc, "cryo_5_falls"));
        waitUntil(who + ": zombie gone", 40, mc -> MOBS.get("zombie").isRemoved());

        // --- further off: an icicle forms, more form while held, up to three; the next click launches them in a fan
        step(who + ": a husk far off", 5, mc -> server(mc, (level, player) -> spawn(level, player, EntityType.HUSK, 14.0, "far")));
        step(who + ": looking at it", 3, mc -> server(mc, (level, player) -> check("the husk is ahead (" + MOBS.get("far").blockPosition() + ")",
                MOBS.get("far").isAlive())));
        click(who + ": conjure");
        shots(who, "6_form", 12, 1);
        step(who + ": one icicle", 0, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            check("an icicle is on the hand (" + data.icicles.count() + ")", data.icicles.count() == 1 && data.icicles.active());
            check("an icicle costs " + StaminaRules.ICICLE, Math.abs(StaminaRules.MAX - data.stamina() - StaminaRules.ICICLE) < 0.5F);
        }));
        waitUntil(who + ": two icicles", 60, mc -> clientData(mc).icicles.count() == 2);
        shots(who, "7_second", 6, 2);
        waitUntil(who + ": three icicles", 60, mc -> clientData(mc).icicles.count() == 3);
        shots(who, "8_third", 6, 2);
        // (the client shows the cast ahead of the server: wait for the server's own count)
        waitUntil(who + ": three on the server", 80, mc -> mc.getSingleplayerServer() != null
                && Legacies.data(mc.getSingleplayerServer().getPlayerList().getPlayers().get(0)).icicles.count() == 3);
        step(who + ": three paid for", 0, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            check("three icicles at most (" + data.icicles.count() + ")", data.icicles.count() == 3);
            float spent = StaminaRules.MAX - data.stamina();
            // stamina comes back a little meanwhile: all three were paid for when more than two icicles' worth went
            check("each paid for as it formed (" + fmt(spent) + ")", spent > 2 * StaminaRules.ICICLE + 0.5F && spent < 3 * StaminaRules.ICICLE + 0.5F);
        }));
        step(who + ": third person icicles", 0, mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        step(who + ": third person icicles shot", 3, mc -> screenshot(mc, "cryo_8_third_person"));
        step(who + ": back", 3, mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        click(who + ": launch");
        shots(who, "9_launch", 10, 1);
        step(who + ": three icicles fly", 0, mc -> server(mc, (level, player) -> {
            int flying = level.getEntitiesOfClass(GlacenIcicle.class, new AABB(origin).inflate(40)).size();
            // (a slow machine may take the press twice: the second queues the next icicle, as the fireball's does)
            check("three icicles were launched (" + flying + " still flying)", flying == 3 || !Legacies.data(player).icicles.active());
        }));
        step(who + ": struck", 12, mc -> server(mc, (level, player) -> {
            Mob far = MOBS.get("far");
            check("one icicle struck the husk far off: 10 damage (" + fmt(far.getHealth()) + ")",
                    Math.abs(far.getHealth() - (far.getMaxHealth() - 10.0F)) < 0.5F);
            check("and it is frozen still", far.getAttributeValue(Attributes.MOVEMENT_SPEED) <= 0.001);
            far.discard();
        }));

        // --- both clicks looking at a mob: spikes from the ground impale it, each its own way
        impale(who, EntityType.HUSK, 8.0, "husk", "10_impale_husk");
        impale(who, EntityType.SPIDER, 8.0, "spider", "11_impale_spider");
        impale(who, EntityType.CHICKEN, 6.0, "chicken", "12_impale_chicken");
        impale(who, EntityType.HUSK, 4.5, "husk2", "12b_impale_husk_close");

        // --- an impale on a mob in ice: it dies on the spikes, the ice breaks off it, it does not shatter
        step(who + ": a cow up close", 5, mc -> server(mc, (level, player) -> spawn(level, player, EntityType.COW, 2.4, "cow")));
        aimAt(who, "cow");
        click(who + ": freeze the cow");
        step(who + ": cow encased", 10, mc -> server(mc, (level, player) -> check("the cow is encased", Freezing.encased(MOBS.get("cow")) > 0)));
        aimAt(who, "cow");
        bothClick(who + ": impale the cow in ice");
        step(who + ": cow impaled, not shattered", Freezing.STRIKE_TICKS + 2, mc -> server(mc, (level, player) -> {
            Mob cow = MOBS.get("cow");
            check("the cow in ice was impaled, not shattered (kind " + Incineration.kind(cow) + ", alive " + cow.isAlive() + ")",
                    !cow.isAlive() && Incineration.kind(cow) == Freezing.IMPALED && Freezing.encased(cow) == 0);
        }));
        step(who + ": cow shot", 0, mc -> {
            screenshot(mc, "cryo_12c_impale_in_ice");
            check("the client let go of the ice and draws the spikes", IceFx.encasedCount() == 0 && IceFx.impaleCount() >= 1);
        });
        step(who + ": cow held", 12, mc -> screenshot(mc, "cryo_12c_impale_in_ice_held"));
        waitUntil(who + ": cow gone", 120, mc -> MOBS.get("cow").isRemoved());

        // --- put away: the frost draws back off the hand
        step(who + ": put away", 0, mc -> ClientPlayNetworking.send(new Packets.Choose(Ability.GLACEN_CRYOKINESIS.id)));
        waitUntil(who + ": off", 20, mc -> !clientData(mc).frostHand);
        shots(who, "13_off", 7, 1);

        // --- the tutorial's scene
        step(who + ": the tutorial", 0, mc -> {
            check("Cryokinesis has a use scene", Tutorials.hasUse(Ability.GLACEN_CRYOKINESIS));
            check("it plays", Tutorials.showUse(Ability.GLACEN_CRYOKINESIS));
            Script script = Hologram.script();
            check("it is Cryokinesis's", script != null && script.id.equals("use.glacen.cryokinesis"));
        });
        for (int n = 1; n <= 7; n++) {
            int line = n;
            step(who + ": tutorial line " + n, 0, mc -> {
                Script script = Hologram.script();
                int[] times = script.lineTimes();
                int to = line < times.length ? Math.min(times[line - 1] + 12, times[line] - 1) : times[line - 1] + 12;
                script.skipTo(to);
            });
            step(who + ": tutorial line " + n + ", seen", 4, mc -> {
                Script script = Hologram.script();
                Component shown = script.line();
                String words = Component.translatable("tutorial.lorienlegacies.use.glacen.cryokinesis." + line).getString();
                check("tutorial " + line + ": \"" + words + "\" (" + (shown == null ? "" : shown.getString()) + ")",
                        shown != null && shown.getString().equals(words));
                screenshot(mc, "cryo_14_tutorial_" + line);
            });
            // later in the same line: the ice as it goes on
            for (int k = 1; k <= 2; k++) {
                int later = k;
                step(who + ": tutorial line " + n + " later " + k, 0, mc -> {
                    Script script = Hologram.script();
                    int[] times = script.lineTimes();
                    int end = line < times.length ? times[line] - 1 : script.length();
                    script.skipTo(Math.min(end, times[line - 1] + 12 + later * (end - times[line - 1] - 12) / 3));
                });
                step(who + ": tutorial line " + n + " later " + k + ", seen", 3, mc -> screenshot(mc, "cryo_15_tutorial_" + line + "_" + later));
            }
        }
        step(who + ": tutorial ends", 0, mc -> Hologram.script().skipTo(10000));
        waitUntil(who + ": tutorial gone", 60, mc -> !Hologram.showing() && mc.screen == null);
        // again, to the scene's moments of ice (GlacenScenes' times): frozen, shattering, three icicles over the hand,
        // the icicles in flight, the spikes bursting up, the zombie held on them
        step(who + ": the tutorial again", 0, mc -> check("it plays again", Tutorials.showUse(Ability.GLACEN_CRYOKINESIS)));
        int launch = 262, impale = launch + 60 + 16;
        int[] moments = {96, 138, 255, launch + net.scarab.lorienlegacies.ability.HandCast.RELEASE_TICK + 3, impale + 3, impale + 30};
        for (int at : moments) {
            step(who + ": moment " + at, 0, mc -> Hologram.script().skipTo(at));
            step(who + ": moment " + at + ", seen", 2, mc -> screenshot(mc, "cryo_16_moment_" + at));
        }
        step(who + ": tutorial ends again", 0, mc -> Hologram.script().skipTo(10000));
        waitUntil(who + ": tutorial gone again", 60, mc -> !Hologram.showing() && mc.screen == null);
    }

    private static void impale(String who, EntityType<? extends Mob> type, double dz, String name, String shot) {
        step(who + ": " + name + " to impale", 5, mc -> server(mc, (level, player) -> {
            spawn(level, player, type, dz, name);
            staminaBefore = Legacies.data(player).stamina();
        }));
        step(who + ": looking at the " + name, 3, mc -> {
        });
        bothClick(who + ": impale the " + name);
        step(who + ": " + name + " impaled", 2, mc -> server(mc, (level, player) -> {
            Mob mob = MOBS.get(name);
            check("the " + name + " died at once (alive " + mob.isAlive() + ", kind " + Incineration.kind(mob) + ")",
                    !mob.isAlive() && Incineration.kind(mob) == Freezing.IMPALED);
            LegacyData data = Legacies.data(player);
            float spent = StaminaRules.MAX - data.stamina();
            check("an impale costs " + StaminaRules.IMPALE + ", the left click's icicle given back (" + fmt(spent) + ")",
                    Math.abs(spent - StaminaRules.IMPALE) < 0.5F && !data.icicles.active());
        }));
        for (int i = 0; i < 6; i++) {
            int k = i;
            step(who + ": " + name + " shot " + i, i == 0 ? 0 : 1, mc -> screenshot(mc, String.format("cryo_%s_%02d", shot, k)));
        }
        step(who + ": " + name + " on the client", 0, mc -> check("the client draws the spikes", IceFx.impaleCount() >= 1));
        step(who + ": " + name + " held", 20, mc -> screenshot(mc, "cryo_" + shot + "_held"));
        step(who + ": " + name + " side", 0, mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        step(who + ": " + name + " side shot", 3, mc -> screenshot(mc, "cryo_" + shot + "_third"));
        step(who + ": " + name + " back", 0, mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        step(who + ": " + name + " still held", 10, mc -> server(mc, (level, player) -> {
            Mob mob = MOBS.get(name);
            check("it hangs on the spikes, not yet fallen", !mob.isRemoved() && Incineration.kind(mob) == Freezing.IMPALED);
        }));
        waitUntil(who + ": " + name + " let go", 60, mc -> Incineration.kind(MOBS.get(name)) == Freezing.FALLEN);
        step(who + ": " + name + " falls", 4, mc -> screenshot(mc, "cryo_" + shot + "_falls"));
        waitUntil(who + ": " + name + " gone", 40, mc -> MOBS.get(name).isRemoved());
        if (type == EntityType.CHICKEN) {
            // a chicken always drops its meat (raw: ice does not cook it)
            step(who + ": " + name + " loot", 0, mc -> server(mc, (level, player) -> check("the chicken dropped raw chicken",
                    !level.getEntitiesOfClass(ItemEntity.class, new AABB(origin).inflate(20),
                            e -> e.getItem().is(net.minecraft.world.item.Items.CHICKEN)).isEmpty())));
        }
    }

    static void buildVr() {
        String who = "cryokinesisvr";
        setUp(who);
        step(who + ": in VR", 20, mc -> {
            check("the mod sees that Vivecraft is in VR", Vr.active());
            VrScenario.restHand();
            VrScenario.turnHead(0.0F, 10.0F);
        });
        step(who + ": choose it", 0, mc -> ClientPlayNetworking.send(new Packets.Choose(Ability.GLACEN_CRYOKINESIS.id)));
        waitUntil(who + ": frost", 20, mc -> clientData(mc).frostHand);
        for (int i = 0; i < 7; i++) {
            int shot = i;
            step(who + ": grow shot " + i, i == 0 ? 0 : 1, mc -> VrScenario.eyeShot(mc, String.format("cryo_vr_1_grow_%02d", shot)));
        }
        step(who + ": hand raised", 0, mc -> VrScenario.aimHand(30.0F));
        step(who + ": raised shot", 6, mc -> VrScenario.eyeShot(mc, "cryo_vr_2_raised"));
        step(who + ": a zombie far off", 0, mc -> server(mc, (level, player) -> spawn(level, player, EntityType.ZOMBIE, 14.0, "far")));
        step(who + ": aim", 4, mc -> {
            VrScenario.aimHand(-5.0F);
            VrScenario.turnHead(0.0F, 5.0F);
        });
        click(who + ": conjure");
        waitUntil(who + ": three icicles", 100, mc -> clientData(mc).icicles.count() == 3);
        step(who + ": icicles shot", 8, mc -> VrScenario.eyeShot(mc, "cryo_vr_3_icicles"));
        step(who + ": raised icicles", 0, mc -> VrScenario.aimHand(30.0F));
        step(who + ": raised icicles shot", 6, mc -> VrScenario.eyeShot(mc, "cryo_vr_3_icicles_raised"));
        step(who + ": aim again", 0, mc -> VrScenario.aimHand(-5.0F));
        click(who + ": launch");
        for (int i = 0; i < 6; i++) {
            int shot = i;
            step(who + ": launch shot " + i, i == 0 ? 2 : 1, mc -> VrScenario.eyeShot(mc, String.format("cryo_vr_4_launch_%02d", shot)));
        }
        step(who + ": launched", 6, mc -> server(mc, (level, player) -> {
            check("the icicles left the hand", !Legacies.data(player).icicles.active());
            MOBS.get("far").discard();
        }));
        step(who + ": put away", 0, mc -> {
            VrScenario.restHand();
            ClientPlayNetworking.send(new Packets.Choose(Ability.GLACEN_CRYOKINESIS.id));
        });
        waitUntil(who + ": off", 20, mc -> !clientData(mc).frostHand);
        step(who + ": off shot", 8, mc -> VrScenario.eyeShot(mc, "cryo_vr_5_off"));
    }
}
