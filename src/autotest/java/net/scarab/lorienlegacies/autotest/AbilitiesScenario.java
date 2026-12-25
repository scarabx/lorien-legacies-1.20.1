package net.scarab.lorienlegacies.autotest;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.scarab.lorienlegacies.ability.Abilities;
import net.scarab.lorienlegacies.ability.VanillaEffects;
import net.scarab.lorienlegacies.content.IceballProjectile;
import net.scarab.lorienlegacies.content.Icicles;
import net.scarab.lorienlegacies.content.ModContent;
import net.scarab.lorienlegacies.ability.Lumen;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;
import net.scarab.lorienlegacies.stamina.StaminaRules;

import java.util.UUID;

import static net.scarab.lorienlegacies.autotest.LorienAutotest.*;

/** Every ability once, rebuilt without status effects: does it do its thing, and does it cost stamina. */
final class AbilitiesScenario {
    private static UUID pigId;

    private AbilitiesScenario() {
    }

    private static Pig pig(ServerLevel level) {
        return level.getEntity(pigId) instanceof Pig pig ? pig : null;
    }

    private static void spawnPig(ServerLevel level, double dz) {
        Pig old = pigId == null ? null : pig(level);
        if (old != null) {
            old.discard();
        }
        Pig pig = EntityType.PIG.create(level);
        pig.moveTo(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5 + dz, 180.0F, 0.0F);
        level.addFreshEntity(pig);
        pigId = pig.getUUID();
        NUM.put("pigZ", pig.getZ());
    }

    private static void fresh(ServerPlayer player) {
        Legacies.data(player).setStamina(StaminaRules.MAX);
        Legacies.data(player).setExhausted(false);
    }

    private static boolean spent(ServerPlayer player) {
        return Legacies.data(player).stamina() < StaminaRules.MAX - 0.5F;
    }

    private static void choose(ServerPlayer player, Ability ability) {
        Abilities.choose(player, ability);
    }

    static void build() {
        step("abilities: set up", 5, mc -> server(mc, (level, player) -> {
            buildRange(level, player, 20);
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 16; dz++) {
                    level.setBlock(origin.offset(dx, -1, dz), Blocks.STONE.defaultBlockState(), 2);
                }
            }
            for (Legacy legacy : Legacy.values()) {
                Legacies.data(player).add(legacy);
            }
            // only Avex and Noxen stay on for the run; the others are switched on where they are tested
            for (Ability ability : new Ability[]{Ability.ACCELIX_SPEED, Ability.REGENERAS_HEALING}) {
                Legacies.data(player).setOn(ability, false);
            }
        }));
        waitUntil("abilities: everything on the client", 200, mc -> Legacies.data(mc.player).has(Legacy.XIMIC));

        // --- Teletras: look down the range at the floor, right click
        step("abilities: look at the floor", 0, mc -> {
            mc.player.setYRot(0.0F);
            mc.player.setXRot(40.0F);
        });
        step("abilities: teleport", 5, mc -> server(mc, (level, player) -> {
            fresh(player);
            NUM.put("z", player.getZ());
            choose(player, Ability.TELETRAS_TELEPORT);
            Abilities.click(player, true);
            check("Teletras: teleported down the range (" + fmt(player.getZ() - NUM.get("z")) + " blocks)", player.getZ() > NUM.get("z") + 1.0);
            check("Teletras: cost stamina", spent(player));
            player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, 0.0F);
        }));

        // --- Telekinesis
        step("abilities: look level", 5, mc -> {
            mc.player.setYRot(0.0F);
            mc.player.setXRot(0.0F);
        });
        step("abilities: push", 3, mc -> server(mc, (level, player) -> {
            fresh(player);
            spawnPig(level, 3.0);
        }));
        step("abilities: push the pig", 0, mc -> server(mc, (level, player) -> {
            choose(player, Ability.TELEKINESIS_PUSH);
            Abilities.click(player, true);
            check("Push: cost stamina", spent(player));
        }));
        step("abilities: pushed", 10, mc -> server(mc, (level, player) ->
                check("Push: the pig flew away (" + fmt(pig(level).getZ() - NUM.get("pigZ")) + ")", pig(level).getZ() > NUM.get("pigZ") + 1.0)));
        step("abilities: pull", 3, mc -> server(mc, (level, player) -> {
            fresh(player);
            spawnPig(level, 5.0);
        }));
        step("abilities: pull the pig", 0, mc -> server(mc, (level, player) -> {
            choose(player, Ability.TELEKINESIS_PULL);
            check("Pull: choosing Pull put Push away", !Legacies.data(player).isOn(Ability.TELEKINESIS_PUSH));
            Abilities.click(player, true);
        }));
        step("abilities: pulled", 8, mc -> server(mc, (level, player) ->
                check("Pull: the pig came closer (" + fmt(pig(level).getZ() - NUM.get("pigZ")) + ")", pig(level).getZ() < NUM.get("pigZ") - 1.0)));
        step("abilities: move", 0, mc -> server(mc, (level, player) -> {
            fresh(player);
            spawnPig(level, 3.0);
            choose(player, Ability.TELEKINESIS_MOVE);
        }));
        step("abilities: moving", 15, mc -> server(mc, (level, player) -> {
            check("Move: the pig floats (gravity off)", pig(level).isNoGravity());
            check("Move: the pig is held up in front (" + fmt(pig(level).getY() - origin.getY()) + " up)", pig(level).getY() > origin.getY() + 0.4);
            check("Move: costs stamina", spent(player));
            choose(player, Ability.TELEKINESIS_MOVE);
        }));
        step("abilities: let go", 3, mc -> server(mc, (level, player) ->
                check("Move: letting go gives the pig its gravity back", !pig(level).isNoGravity())));
        step("abilities: deflect", 0, mc -> server(mc, (level, player) -> {
            fresh(player);
            choose(player, Ability.TELEKINESIS_DEFLECT);
            Abilities.click(player, true);
            check("Deflect: a hit right after is stopped", !player.hurt(player.damageSources().generic(), 2.0F));
            check("Deflect: cost stamina", spent(player));
        }));
        step("abilities: deflect ends", 25, mc -> server(mc, (level, player) -> {
            check("Deflect: over after a second", player.hurt(player.damageSources().generic(), 1.0F));
            player.setHealth(player.getMaxHealth());
        }));

        // --- Sturma
        step("abilities: aim at the pig's height", 3, mc -> mc.player.setXRot(13.0F));
        step("abilities: lightning", 2, mc -> server(mc, (level, player) -> {
            fresh(player);
            spawnPig(level, 5.0);
        }));
        step("abilities: strike", 0, mc -> server(mc, (level, player) -> {
            choose(player, Ability.STURMA_LIGHTNING);
            Abilities.click(player, false);
            check("Lightning: a bolt at the pig", !level.getEntitiesOfClass(LightningBolt.class, new AABB(origin).inflate(12)).isEmpty());
            check("Lightning: cost stamina", spent(player));
        }));
        step("abilities: weather", 5, mc -> server(mc, (level, player) -> {
            fresh(player);
            level.setWeatherParameters(12000, 0, false, false);
            choose(player, Ability.STURMA_WEATHER);
            check("Weather: clear to rain", level.getLevelData().isRaining() && !level.getLevelData().isThundering());
            choose(player, Ability.STURMA_WEATHER);
            check("Weather: rain to thunder, straight away", level.getLevelData().isThundering());
            choose(player, Ability.STURMA_WEATHER);
            check("Weather: thunder to clear", !level.getLevelData().isRaining());
            check("Weather: costs stamina", spent(player));
        }));

        // --- Glacen and Lumen
        step("abilities: iceball", 5, mc -> server(mc, (level, player) -> {
            fresh(player);
            choose(player, Ability.GLACEN_ICEBALL);
            check("Iceball: choosing it put Lightning away", !Legacies.data(player).isOn(Ability.STURMA_LIGHTNING));
            Abilities.click(player, false);
            check("Iceball: thrown", !level.getEntitiesOfClass(IceballProjectile.class, new AABB(origin).inflate(5)).isEmpty());
        }));
        step("abilities: hands", 10, mc -> server(mc, (level, player) -> {
            fresh(player);
            spawnPig(level, 1.5);
            // Flaming Hands burns what it hits to ash since piece 13: its own scenario, flaminghands
            choose(player, Ability.GLACEN_ICE_HANDS);
            choose(player, Ability.GLACEN_ICICLES);
        }));
        step("abilities: hit the pig", 0, mc -> server(mc, (level, player) -> {
            Pig pig = pig(level);
            Abilities.onAttack(player, pig);
            check("Ice Hands: the pig is frozen", pig.getTicksFrozen() > 0);
            check("Ice Hands: the pig cannot move", pig.getAttributeValue(Attributes.MOVEMENT_SPEED) <= 0.001);
            check("Icicles: icicles burst out", !level.getEntitiesOfClass(Icicles.class, new AABB(pig.blockPosition()).inflate(2)).isEmpty());
            check("hits: no status effects on the pig", pig.getActiveEffects().isEmpty());
            check("hits: cost stamina (" + fmt(Legacies.data(player).stamina()) + ")", Legacies.data(player).stamina() <= StaminaRules.MAX - 7.0F);
            for (Ability ability : new Ability[]{Ability.GLACEN_ICE_HANDS, Ability.GLACEN_ICICLES}) {
                choose(player, ability);
            }
        }));
        step("abilities: human fireball", 0, mc -> server(mc, (level, player) -> {
            fresh(player);
            spawnPig(level, 0.8);
            choose(player, Ability.LUMEN_PYROKINESIS);
            Lumen.ignite(player); // left and right click together (piece 20)
        }));
        step("abilities: burning", 6, mc -> server(mc, (level, player) -> {
            check("Human Fireball: you burn", player.isOnFire());
            check("Human Fireball: what touches you burns", pig(level) == null || pig(level).isOnFire() || !pig(level).isAlive());
            check("Lumen: fire does not hurt you", player.getHealth() >= player.getMaxHealth());
            check("Lumen: no Fire Resistance effect used", !player.hasEffect(MobEffects.FIRE_RESISTANCE));
            Lumen.ignite(player);
            choose(player, Ability.LUMEN_PYROKINESIS);
            level.setBlock(player.blockPosition(), Blocks.AIR.defaultBlockState(), 3); // step out of the flames it left
        }));
        step("abilities: fire out", 3, mc -> server(mc, (level, player) ->
                check("Human Fireball off: the fire goes out", !player.isOnFire())));
        step("abilities: freeze water", 0, mc -> server(mc, (level, player) -> {
            fresh(player);
            level.setBlock(player.blockPosition().below(), Blocks.WATER.defaultBlockState(), 3);
            choose(player, Ability.GLACEN_FREEZE_WATER);
        }));
        step("abilities: frozen", 3, mc -> server(mc, (level, player) -> {
            check("Freeze Water: the water under you is ice", level.getBlockState(player.blockPosition().below()).is(Blocks.ICE));
            check("Freeze Water: costs stamina", spent(player));
            check("Glacen: you never freeze", !player.canFreeze());
            choose(player, Ability.GLACEN_FREEZE_WATER);
        }));

        // --- Kinetic Detonation
        step("abilities: charge", 0, mc -> server(mc, (level, player) -> {
            fresh(player);
            player.getInventory().clearContent();
            player.getInventory().selected = 0;
            player.getInventory().setItem(0, new ItemStack(Items.COBBLESTONE, 4));
            choose(player, Ability.KINETIC_CHARGE);
        }));
        step("abilities: charged", 3, mc -> server(mc, (level, player) -> {
            check("Kinetic Detonation: one block charged", player.getInventory().items.stream().anyMatch(s -> s.is(ModContent.KINETIC_PROJECTILE))
                    && player.getInventory().getItem(0).getCount() == 3);
            check("Kinetic Detonation: costs stamina", spent(player));
            choose(player, Ability.KINETIC_CHARGE);
            player.getInventory().clearContent();
        }));

        // --- the body legacies
        step("abilities: Novis on", 0, mc -> server(mc, (level, player) -> {
            fresh(player);
            choose(player, Ability.NOVIS_INVISIBILITY);
        }));
        step("abilities: invisible", 3, mc -> server(mc, (level, player) -> {
            check("Novis: invisible", player.isInvisible());
            check("Novis: no Invisibility effect used", !player.hasEffect(MobEffects.INVISIBILITY));
            choose(player, Ability.NOVIS_INVISIBILITY);
        }));
        step("abilities: visible again", 3, mc -> server(mc, (level, player) -> check("Novis off: visible again", !player.isInvisible())));
        step("abilities: Noxen", 0, mc -> {
            check("Noxen: night vision without the effect", VanillaEffects.emulates(mc.player, MobEffects.NIGHT_VISION)
                    && !mc.player.hasEffect(MobEffects.NIGHT_VISION));
            check("Noxen: at full strength", GameRenderer.getNightVisionScale(mc.player, 1.0F) == 1.0F);
        });
        step("abilities: Regeneras", 0, mc -> server(mc, (level, player) -> {
            fresh(player);
            player.setHealth(8.0F);
            choose(player, Ability.REGENERAS_HEALING);
        }));
        step("abilities: healed", 20, mc -> server(mc, (level, player) -> {
            check("Regeneras: heals (" + fmt(player.getHealth()) + ")", player.getHealth() > 12.0F);
            check("Regeneras: healing costs stamina", spent(player));
            check("Regeneras: no Regeneration effect used", !player.hasEffect(MobEffects.REGENERATION));
            check("Submari: breathes underwater", player.canBreatheUnderwater());
        }));
        step("abilities: Accelix on", 0, mc -> server(mc, (level, player) -> {
            fresh(player);
            choose(player, Ability.ACCELIX_SPEED);
        }));
        step("abilities: sprint", 5, mc -> {
            mc.player.setXRot(0.0F);
            mc.options.keyUp.setDown(true);
            mc.options.keySprint.setDown(true);
        });
        step("abilities: running", 10, mc -> {
            double speed = mc.player.getAttributeValue(Attributes.MOVEMENT_SPEED);
            check("Accelix: superspeed while sprinting (" + fmt(speed) + ")", speed > 0.2);
            check("Accelix: no Speed effect used", !mc.player.hasEffect(MobEffects.MOVEMENT_SPEED));
            server(mc, (level, player) -> check("Accelix: running costs stamina", spent(player)));
            releaseKeys(mc);
        });
        step("abilities: stopped", 5, mc ->
                check("Accelix: normal speed when not sprinting", mc.player.getAttributeValue(Attributes.MOVEMENT_SPEED) < 0.15));
        step("abilities: Pondus checks", 0, mc -> server(mc, (level, player) -> {
            fresh(player);
            player.connection.teleport(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, 0.0F, 0.0F);
            choose(player, Ability.PONDUS_INTANGIBILITY);
        }));
        step("abilities: intangible", 3, mc -> server(mc, (level, player) -> {
            check("Intangibility: nothing hurts", !player.hurt(player.damageSources().generic(), 5.0F));
            check("Intangibility: projectiles pass through", !player.canBeHitByProjectile());
            check("Intangibility: /kill still works", player.isInvulnerableTo(player.damageSources().genericKill()) == false);
            choose(player, Ability.PONDUS_INTANGIBILITY);
        }));
        step("abilities: clean up", 5, mc -> server(mc, (level, player) -> {
            for (Entity entity : level.getEntities((Entity) null, new AABB(origin).inflate(30), e -> !(e instanceof ServerPlayer))) {
                entity.discard();
            }
            LegacyData data = Legacies.data(player);
            fresh(player);
            check("abilities: no status effects on the player after all of it", player.getActiveEffects().isEmpty());
            for (Legacy legacy : Legacy.values()) {
                data.remove(legacy);
            }
        }));
    }
}
