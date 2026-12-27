package net.scarab.lorienlegacies.autotest;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Ocelot;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.scarab.lorienlegacies.bestowal.Bestowal;
import net.scarab.lorienlegacies.bestowal.Watching;
import net.scarab.lorienlegacies.client.bestowal.Stirring;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static net.scarab.lorienlegacies.autotest.LorienAutotest.*;

/**
 * Bestowal (pieces 12 and 16): close calls instead of stress, the growing chance, each legacy's 30 second wait, the
 * stirring on the screen, the situations,
 * the cap and Ximic, a fall that would kill you (and one into water that would not), and Ximic learning by
 * watching creatures. The dice are set by the test (0 is lucky, 0.99 unlucky).
 */
final class BestowalScenario {
    private static volatile double dice = 0.5;
    private static final List<Entity> SPAWNED = new ArrayList<>();

    private BestowalScenario() {
    }

    private static void unlock(LegacyData data) {
        data.clearTries();
    }

    /** No close call happened: every close call starts Regeneras' wait. */
    private static boolean noCloseCall(LegacyData data) {
        return data.lastTry(Legacy.REGENERAS) == LegacyData.NEVER;
    }

    /** Puts the player at {@code health}, then hurts them (no hit window in the way). */
    private static void hurt(ServerPlayer player, DamageSource source, float amount, float health) {
        player.setHealth(health);
        player.invulnerableTime = 0;
        // a player who just joined cannot be hurt for 3 seconds (the game's own): run on its own, this test begins sooner
        try {
            java.lang.reflect.Field spawn = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
            spawn.setAccessible(true);
            spawn.setInt(player, 0);
        } catch (ReflectiveOperationException e) {
            fail("cannot reach ServerPlayer.spawnInvulnerableTime: " + e);
        }
        player.hurt(source, amount);
    }

    private static <T extends Entity> T spawn(ServerLevel level, EntityType<T> type, double dx, double dy, double dz) {
        T entity = type.create(level);
        entity.moveTo(origin.getX() + 0.5 + dx, origin.getY() + dy, origin.getZ() + 0.5 + dz, 0.0F, 0.0F);
        if (entity instanceof Mob mob) {
            mob.setPersistenceRequired();
        }
        level.addFreshEntity(entity);
        SPAWNED.add(entity);
        return entity;
    }

    private static void clearSpawned() {
        SPAWNED.forEach(Entity::discard);
        SPAWNED.clear();
    }

    private static void fill(ServerLevel level, int x0, int y0, int z0, int x1, int y1, int z1, BlockState state) {
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                for (int z = z0; z <= z1; z++) {
                    level.setBlock(origin.offset(x, y, z), state, Block.UPDATE_CLIENTS);
                }
            }
        }
    }

    private static void teleport(ServerPlayer player, double dx, double dy, double dz) {
        player.connection.teleport(origin.getX() + 0.5 + dx, origin.getY() + dy, origin.getZ() + 0.5 + dz, 0.0F, 0.0F);
    }

    static void build() {
        step("bestowal: set up", 5, mc -> server(mc, (level, player) -> {
            check("every player has Telekinesis from joining on", Legacies.has(player, Legacy.TELEKINESIS));
            buildRange(level, player, 20);
            fill(level, -6, -1, -8, 6, -1, 20, Blocks.STONE.defaultBlockState()); // room for an ocelot to run
            level.getServer().setDifficulty(Difficulty.NORMAL, true);
            level.getGameRules().getRule(GameRules.RULE_MOBGRIEFING).set(false, level.getServer());
            Bestowal.dice = () -> dice;
            LegacyData data = Legacies.data(player);
            data.setCloseCallMisses(0);
            unlock(data);
        }));

        // --- close calls and the growing chance
        step("bestowal: close calls", 5, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            long now = level.getGameTime();

            dice = 0.0;
            hurt(player, level.damageSources().drown(), 2.0F, 20.0F);
            check("damage that leaves 9 hearts is no close call", noCloseCall(data) && !data.has(Legacy.SUBMARI));

            dice = 0.99;
            hurt(player, level.damageSources().drown(), 3.0F, 6.0F);
            check("drowning down to 1.5 hearts is a close call, a try for Submari (" + player.getHealth() + " HP)",
                    data.lastTry(Legacy.SUBMARI) == now);
            check("unlucky: no legacy, one miss (" + data.closeCallMisses() + ")", !data.has(Legacy.SUBMARI) && data.closeCallMisses() == 1);
            check("the chance grew from 20% to 40% (" + fmt(Bestowal.chance(data)) + ")", Math.abs(Bestowal.chance(data) - 0.40) < 1e-9);
        }));
        step("bestowal: Submari stirs", 3, mc -> {
            check("Submari stirs on the screen, faintly (" + Stirring.showing() + ", " + Stirring.stage() + ")",
                    Stirring.showing() == Legacy.SUBMARI && Stirring.stage() == 1);
            check("\"" + Stirring.line().getString() + "\"", Stirring.line().getString().equals("Something stirs in you..."));
        });
        step("bestowal: Submari stirring", 12, mc -> screenshot(mc, "bestowal_stir_1"));
        step("bestowal: each legacy waits", 2, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            long now = level.getGameTime();
            dice = 0.0;
            data.setLastTry(Legacy.SUBMARI, now - 100);
            hurt(player, level.damageSources().drown(), 3.0F, 6.0F);
            check("5 seconds later, still in danger: no roll for Submari, even when lucky",
                    !data.has(Legacy.SUBMARI) && data.closeCallMisses() == 1);
            check("and its 30 seconds start again", data.lastTry(Legacy.SUBMARI) == now);
            dice = 0.99;
            hurt(player, level.damageSources().inFire(), 3.0F, 6.0F);
            check("a try for Submari does not make Lumen wait: burning at once tries for Lumen ("
                    + data.closeCallMisses() + " misses)", data.lastTry(Legacy.LUMEN) == now && data.closeCallMisses() == 2);
            check("the chance is 60% (" + fmt(Bestowal.chance(data)) + ")", Math.abs(Bestowal.chance(data) - 0.60) < 1e-9);
        }));
        step("bestowal: Lumen stirs", 3, mc -> {
            check("Lumen stirs, stronger (" + Stirring.showing() + ", " + Stirring.stage() + ")",
                    Stirring.showing() == Legacy.LUMEN && Stirring.stage() == 2);
            check("\"" + Stirring.line().getString() + "\"", Stirring.line().getString().equals("It is waking..."));
        });
        step("bestowal: Lumen stirring", 14, mc -> {
            screenshot(mc, "bestowal_stir_2");
            Stirring.start(Legacy.LUMEN, 4);
            check("the third time and after: \"" + Stirring.line().getString() + "\"",
                    Stirring.line().getString().equals("It is almost awake."));
        });
        step("bestowal: almost awake", 30, mc -> screenshot(mc, "bestowal_stir_3"));
        step("bestowal: more close calls", 2, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            long now = level.getGameTime();
            dice = 0.0;
            data.setLastTry(Legacy.SUBMARI, now - Bestowal.SAFE_TICKS);
            hurt(player, level.damageSources().drown(), 3.0F, 6.0F);
            check("after 30 seconds, drowning gives Submari", data.has(Legacy.SUBMARI));
            check("and the chance is back to 20% (" + fmt(Bestowal.chance(data)) + ")", data.closeCallMisses() == 0
                    && Math.abs(Bestowal.chance(data) - 0.20) < 1e-9);
            data.setCloseCallMisses(4);
            check("never more than 5 tries: after 4 misses the chance is 100%", Bestowal.chance(data) >= 1.0);
            data.setCloseCallMisses(0);

            dice = 0.5;
            unlock(data);
            hurt(player, level.damageSources().generic(), 3.0F, 6.0F);
            check("a plain close call (no situation) does not raise the chance", data.closeCallMisses() == 0
                    && data.lastTry(Legacy.REGENERAS) == now);
            check("and starts no legacy's wait", data.lastTry(Legacy.LUMEN) == LegacyData.NEVER);
            dice = 0.99;
            hurt(player, level.damageSources().inFire(), 3.0F, 6.0F);
            check("so burning right after it still tries for Lumen", data.lastTry(Legacy.LUMEN) == now && data.closeCallMisses() == 1);
            dice = 0.0;
            hurt(player, level.damageSources().generic(), 3.0F, 6.0F);
            check("Regeneras waits 30 seconds after any close call", !data.has(Legacy.REGENERAS));
            unlock(data);
            hurt(player, level.damageSources().generic(), 3.0F, 6.0F);
            check("a plain close call can give Regeneras (its own 1%)", data.has(Legacy.REGENERAS));
            data.setCloseCallMisses(0);

            unlock(data);
            hurt(player, level.damageSources().inFire(), 3.0F, 6.0F);
            check("burning gives Lumen", data.has(Legacy.LUMEN));
            unlock(data);
            hurt(player, level.damageSources().explosion(null, null), 3.0F, 6.0F);
            check("an explosion gives Kinetic Detonation", data.has(Legacy.KINETIC_DETONATION));
            unlock(data);
            hurt(player, level.damageSources().freeze(), 3.0F, 6.0F);
            check("freezing gives Glacen", data.has(Legacy.GLACEN));

            data.add(Legacy.TELEKINESIS);
            check("5 legacies and Telekinesis: at the cap (Telekinesis does not count)", Bestowal.atCap(data));
            unlock(data);
            hurt(player, level.damageSources().generic(), 3.0F, 6.0F);
            check("at the cap a plain close call gives nothing, and does not use a Ximic roll", !data.has(Legacy.XIMIC) && data.ximicRolls() == 0);
            // Ximic: 5 rolls in a player's life, 2% each, at most one a minute (the user, 26-27 Dec 2026)
            check("Ximic: 5 rolls of 2%, about 1 player in 10", Math.abs(Bestowal.XIMIC_CHANCE - 0.02) < 1e-9 && Bestowal.XIMIC_ROLLS == 5
                    && Math.abs(1 - Math.pow(1 - Bestowal.XIMIC_CHANCE, Bestowal.XIMIC_ROLLS) - 0.096) < 0.001);
            dice = 0.03;
            unlock(data);
            hurt(player, level.damageSources().inWall(), 3.0F, 6.0F);
            check("at the cap, a close call that fits a danger is a Ximic roll: missed (dice 3%), no Ximic, no Pondus",
                    data.ximicRolls() == 1 && !data.has(Legacy.XIMIC) && !data.has(Legacy.PONDUS));
            check("a missed roll does not count as a miss for the others", data.closeCallMisses() == 0);
            dice = 0.0;
            hurt(player, level.damageSources().inWall(), 3.0F, 6.0F);
            check("within a minute of a roll, no other: even the luckiest close call gives nothing, no roll used",
                    !data.has(Legacy.XIMIC) && data.ximicRolls() == 1);
            data.setLastTry(Legacy.XIMIC, level.getGameTime() - Bestowal.XIMIC_WAIT);
            dice = 0.03;
            hurt(player, level.damageSources().inWall(), 3.0F, 6.0F);
            check("a minute later the next close call rolls again (2 of 5 used)", data.ximicRolls() == 2 && !data.has(Legacy.XIMIC));
            data.setXimicRolls(Bestowal.XIMIC_ROLLS);
            data.setLastTry(Legacy.XIMIC, LegacyData.NEVER);
            dice = 0.0;
            hurt(player, level.damageSources().inWall(), 3.0F, 6.0F);
            check("all 5 rolls used: never another, even the luckiest close call gives nothing", !data.has(Legacy.XIMIC));
            data.setXimicRolls(0);                               // (a second player, for the lucky roll)
            unlock(data);
            hurt(player, level.damageSources().inWall(), 3.0F, 6.0F);
            check("a lucky roll (dice 0) gives Ximic, not Pondus", data.has(Legacy.XIMIC) && !data.has(Legacy.PONDUS) && data.ximicRolls() == 1);
            check("with Ximic there is no cap", !Bestowal.atCap(data));
            unlock(data);
            hurt(player, level.damageSources().inWall(), 3.0F, 6.0F);
            check("with Ximic, suffocating gives Pondus, a sixth legacy", data.has(Legacy.PONDUS));

            Zombie zombie = EntityType.ZOMBIE.create(level);
            data.setOn(Ability.PONDUS_SKIN, true);
            unlock(data);
            hurt(player, level.damageSources().mobAttack(zombie), 3.0F, 3.0F);
            check("a hit Impenetrable Skin stops is no close call (" + player.getHealth() + " HP)",
                    noCloseCall(data) && player.getHealth() == 3.0F);
            data.setOn(Ability.PONDUS_SKIN, false);

            unlock(data);
            hurt(player, level.damageSources().fall(), 3.0F, 6.0F);
            check("a fall that leaves 1.5 hearts gives Avex", data.has(Legacy.AVEX));
            player.setHealth(player.getMaxHealth());
        }));
        // the plain close calls above (one below the cap, one at it) said nothing in chat (the user, 26 Dec 2026: the old
        // "You felt a surge of power... but nothing happened" is gone)
        step("bestowal: no message for nothing", 3, mc -> {
            try {
                java.lang.reflect.Field field = net.minecraft.client.gui.components.ChatComponent.class.getDeclaredField("allMessages");
                field.setAccessible(true);
                java.util.List<?> lines = (java.util.List<?>) field.get(mc.gui.getChat());
                boolean surge = false;
                for (Object line : lines) {
                    String text = ((net.minecraft.client.GuiMessage) line).content().getString().toLowerCase(java.util.Locale.ROOT);
                    surge |= text.contains("surge") || text.contains("nothing happened");
                }
                check("a close call that gave nothing put nothing in chat (" + lines.size() + " lines)", !surge);
            } catch (ReflectiveOperationException e) {
                fail("cannot read the chat: " + e);
            }
        });

        // --- what nearly killed you: the fights
        step("bestowal: fights", 5, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            teleport(player, 0, 0, 0);
            data.lastSprintTick = -1000;
            Zombie south = spawn(level, EntityType.ZOMBIE, 0, 0, 3);
            south.setNoAi(true);
            DamageSource hit = level.damageSources().mobAttack(south);
            Set<Legacy> plain = Bestowal.situations(player, hit);
            check("a zombie's hit in daylight, in the open: no situation (" + plain + ")", plain.isEmpty());

            data.lastSprintTick = player.tickCount;
            check("running: Accelix", Bestowal.situations(player, hit).contains(Legacy.ACCELIX));
            data.lastSprintTick = -1000;

            spawn(level, EntityType.ZOMBIE, 4, 0, 0).setNoAi(true);
            spawn(level, EntityType.ZOMBIE, -4, 0, 0).setNoAi(true);
            check("monsters on 3 sides: cornered, Teletras", Bestowal.situations(player, hit).contains(Legacy.TELETRAS));

            level.setWeatherParameters(0, 6000, true, true);
            check("a fight outside in a thunderstorm: Sturma", Bestowal.situations(player, hit).contains(Legacy.STURMA));
            clearSpawned();
            check("a thunderstorm without monsters: not Sturma",
                    !Bestowal.situations(player, level.damageSources().generic()).contains(Legacy.STURMA));
            level.setWeatherParameters(12000, 0, false, false);

            // a closed stone cell, 3 by 3 inside and 2 high: no light, walls 2 blocks away all round
            fill(level, -2, 0, -2, 2, 2, 2, Blocks.STONE.defaultBlockState());
            fill(level, -1, 0, -1, 1, 1, 1, Blocks.AIR.defaultBlockState());
        }));
        step("bestowal: in the dark cell", 20, mc -> server(mc, (level, player) -> {
            check("the cell is completely dark (" + level.getMaxLocalRawBrightness(BlockPos.containing(player.getEyePosition())) + ")",
                    level.getMaxLocalRawBrightness(BlockPos.containing(player.getEyePosition())) == 0);
            Set<Legacy> alone = Bestowal.situations(player, level.damageSources().generic());
            check("alone in it: neither Novis nor Noxen, it takes a fight (" + alone + ")",
                    !alone.contains(Legacy.NOVIS) && !alone.contains(Legacy.NOXEN));
            Zombie zombie = spawn(level, EntityType.ZOMBIE, 1, 0, 0);
            zombie.setNoAi(true);
            Set<Legacy> fight = Bestowal.situations(player, level.damageSources().mobAttack(zombie));
            check("a fight in it: trapped (Novis) and in complete darkness (Noxen) (" + fight + ")",
                    fight.contains(Legacy.NOVIS) && fight.contains(Legacy.NOXEN));
            clearSpawned();
            // Noxen's darkness is light 3 or less (27 Dec 2026): a faint light (3) at your eyes still fits, 4 does not
            level.setBlock(BlockPos.containing(player.getEyePosition()),
                    Blocks.LIGHT.defaultBlockState().setValue(net.minecraft.world.level.block.LightBlock.LEVEL, 3), 3);
        }));
        step("bestowal: a faint light in the cell", 20, mc -> server(mc, (level, player) -> {
            int light = level.getMaxLocalRawBrightness(BlockPos.containing(player.getEyePosition()));
            Zombie zombie = spawn(level, EntityType.ZOMBIE, 1, 0, 0);
            zombie.setNoAi(true);
            check("a fight at light 3: still dark enough for Noxen (" + light + ")",
                    light == 3 && Bestowal.situations(player, level.damageSources().mobAttack(zombie)).contains(Legacy.NOXEN));
            clearSpawned();
            level.setBlock(BlockPos.containing(player.getEyePosition()),
                    Blocks.LIGHT.defaultBlockState().setValue(net.minecraft.world.level.block.LightBlock.LEVEL, 4), 3);
        }));
        step("bestowal: a little more light in the cell", 20, mc -> server(mc, (level, player) -> {
            int light = level.getMaxLocalRawBrightness(BlockPos.containing(player.getEyePosition()));
            Zombie zombie = spawn(level, EntityType.ZOMBIE, 1, 0, 0);
            zombie.setNoAi(true);
            check("a fight at light 4 (an open field at night): not Noxen (" + light + ")",
                    light == 4 && !Bestowal.situations(player, level.damageSources().mobAttack(zombie)).contains(Legacy.NOXEN));
            clearSpawned();
            fill(level, -2, 0, -2, 2, 2, 2, Blocks.AIR.defaultBlockState());
        }));

        // --- a fall that would kill you: into water it would not
        step("bestowal: a pool", 2, mc -> server(mc, (level, player) -> {
            fill(level, -2, -5, 10, 2, -1, 14, Blocks.STONE.defaultBlockState());
            fill(level, -1, -4, 11, 1, -1, 13, Blocks.WATER.defaultBlockState());
            LegacyData data = Legacies.data(player);
            data.remove(Legacy.AVEX);
            unlock(data);
            dice = 0.0;
            player.setHealth(player.getMaxHealth());
            teleport(player, 0, 40, 12);
        }));
        waitUntil("bestowal: into the water", 200, mc -> mc.player.getY() < origin.getY() + 1 && mc.player.isInWater());
        step("bestowal: in the water", 5, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            check("a 40 block fall into water is no close call", noCloseCall(data) && !data.has(Legacy.AVEX));
            check("and did not hurt (" + player.getHealth() + " HP)", player.getHealth() == player.getMaxHealth());
            teleport(player, 0, 40, 0);
        }));
        waitUntil("bestowal: landed on stone", 200, mc -> mc.player.onGround() && !mc.player.isInWater()
                && Math.abs(mc.player.getY() - origin.getY()) < 0.5);
        step("bestowal: landed", 5, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            check("a 40 block fall onto stone was a close call in the air: Avex", data.has(Legacy.AVEX));
            check("and Avex saved you (" + player.getHealth() + " HP, alive " + player.isAlive() + ")",
                    player.isAlive() && player.getHealth() == player.getMaxHealth());
            fill(level, -2, -5, 10, 2, -1, 14, Blocks.AIR.defaultBlockState());
            fill(level, -6, -1, -8, 6, -1, 20, Blocks.STONE.defaultBlockState());
        }));

        // --- Ximic learns by watching
        step("bestowal: a charged creeper", 5, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            player.setGameMode(GameType.CREATIVE); // the blast must not kill the test
            teleport(player, 0, 0, 0);
            data.remove(Legacy.XIMIC);
            Watching.see(player, Legacy.STURMA);
            check("without Ximic nothing is learned by watching", data.sightings(Legacy.STURMA) == 0);
            data.add(Legacy.XIMIC);
            Creeper creeper = spawn(level, EntityType.CREEPER, 0, 0, 4);
            CompoundTag powered = new CompoundTag();
            powered.putBoolean("powered", true);
            creeper.readAdditionalSaveData(powered); // (this also resets NoAI and persistence)
            creeper.setNoAi(true);
            creeper.setPersistenceRequired();
            check("the creeper is charged", creeper.isPowered());
            creeper.ignite();
        }));
        waitUntil("bestowal: the creeper exploded", 100, mc -> SPAWNED.stream().noneMatch(Entity::isAlive));
        step("bestowal: after the blast", 3, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            teleport(player, 0, 0, 0); // the blast threw you
            check("a charged creeper exploding 4 blocks away: a sighting of Sturma (" + data.sightings(Legacy.STURMA) + ")",
                    data.sightings(Legacy.STURMA) == 1);
            check("not of Kinetic Detonation", data.sightings(Legacy.KINETIC_DETONATION) == 0);
            Watching.see(player, Legacy.STURMA);
            check("another within the minute does not count", data.sightings(Legacy.STURMA) == 1);
            long now = level.getGameTime();
            data.setLastSighting(Legacy.STURMA, now - Watching.SPACING_TICKS);
            Watching.see(player, Legacy.STURMA);
            check("a minute later it counts (2)", data.sightings(Legacy.STURMA) == 2 && !data.has(Legacy.STURMA));
            data.setLastSighting(Legacy.STURMA, now - Watching.SPACING_TICKS);
            Watching.see(player, Legacy.STURMA);
            check("the third sighting teaches Sturma", data.has(Legacy.STURMA) && data.sightings(Legacy.STURMA) == 0);
            clearSpawned();

            // an enderman fighting you teleports (struck by a snowball, it always tries to)
            EnderMan enderman = spawn(level, EntityType.ENDERMAN, 0, 0, 5);
            enderman.setNoAi(true);
            enderman.setTarget(player);
            enderman.hurt(level.damageSources().thrown(new Snowball(level, player), player), 1.0F);
            check("an enderman fighting you teleports: a sighting of Teletras (" + data.sightings(Legacy.TELETRAS) + ")",
                    data.sightings(Legacy.TELETRAS) == 1);

            // a blaze shoots a fireball at you
            data.remove(Legacy.LUMEN);
            Blaze blaze = spawn(level, EntityType.BLAZE, 0, 2, 6);
            blaze.setNoAi(true);
            blaze.setTarget(player);
            SmallFireball fireball = new SmallFireball(level, blaze, 0.0, 0.0, -1.0);
            level.addFreshEntity(fireball);
            SPAWNED.add(fireball);
            check("a blaze shoots a fireball at you: a sighting of Lumen (" + data.sightings(Legacy.LUMEN) + ")",
                    data.sightings(Legacy.LUMEN) == 1);
            clearSpawned();

            // a warden attacks you (counts even in creative, where the hit does nothing)
            player.hurt(level.damageSources().mobAttack(EntityType.WARDEN.create(level)), 5.0F);
            check("a warden attacks you: a sighting of Noxen", data.sightings(Legacy.NOXEN) == 1);

            // a witch fighting you drinks healing; a wandering trader drinks invisibility in sight
            data.remove(Legacy.REGENERAS);
            Witch witch = EntityType.WITCH.create(level);
            witch.moveTo(player.getX() + 3, player.getY(), player.getZ(), 0.0F, 0.0F);
            witch.setTarget(player);
            Watching.witchDrinks(witch, Potions.FIRE_RESISTANCE);
            check("a witch drinking fire resistance is no sighting", data.sightings(Legacy.REGENERAS) == 0);
            Watching.witchDrinks(witch, Potions.HEALING);
            check("a witch fighting you drinks healing: a sighting of Regeneras", data.sightings(Legacy.REGENERAS) == 1);
            WanderingTrader trader = EntityType.WANDERING_TRADER.create(level);
            trader.moveTo(player.getX() - 3, player.getY(), player.getZ(), 0.0F, 0.0F);
            Watching.usesItem(trader, new ItemStack(Items.MILK_BUCKET));
            check("a wandering trader drinking milk is no sighting", data.sightings(Legacy.NOVIS) == 0);
            Watching.usesItem(trader, PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.INVISIBILITY));
            check("a wandering trader drinks invisibility in sight: a sighting of Novis", data.sightings(Legacy.NOVIS) == 1);

            // an ocelot runs from you (its own fear of players, which ignores creative players)
            player.setGameMode(GameType.SURVIVAL);
            spawn(level, EntityType.OCELOT, 0, 0, 3);
        }));
        waitUntil("bestowal: the ocelot runs", 300, mc -> {
            var server = mc.getSingleplayerServer();
            ServerPlayer player = server.getPlayerList().getPlayer(mc.player.getUUID());
            return player != null && Legacies.data(player).sightings(Legacy.ACCELIX) >= 1;
        });
        step("bestowal: saved", 2, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            check("an ocelot ran from you: a sighting of Accelix", data.sightings(Legacy.ACCELIX) == 1);
            data.setCloseCallMisses(3);
            data.setLastTry(Legacy.LUMEN, level.getGameTime() - 50);
            data.setXimicRolls(3);
            LegacyData copy = new LegacyData();
            copy.load(data.save());
            check("saved and loaded: the misses, each legacy's last try, Ximic's rolls used and the sightings",
                    copy.closeCallMisses() == 3 && copy.lastTry(Legacy.LUMEN) == data.lastTry(Legacy.LUMEN) && copy.ximicRolls() == 3
                            && copy.sightings(Legacy.NOVIS) == 1 && copy.sightings(Legacy.NOXEN) == 1
                            && copy.lastSighting(Legacy.NOVIS) == data.lastSighting(Legacy.NOVIS));
            LegacyData fresh = new LegacyData();
            CompoundTag older = new CompoundTag();
            older.putLong("lastCloseCall", level.getGameTime() - 10); // piece 12's one shared wait
            fresh.load(older);
            check("an older save: no misses, no legacy waiting (the shared wait is dropped), no Ximic roll used yet", fresh.closeCallMisses() == 0 && fresh.ximicRolls() == 0
                    && fresh.lastTry(Legacy.LUMEN) == LegacyData.NEVER && fresh.lastTry(Legacy.REGENERAS) == LegacyData.NEVER
                    && fresh.sightings(Legacy.NOVIS) == 0);
            clearSpawned();
            Bestowal.dice = Bestowal.FAIR;
            player.setHealth(player.getMaxHealth());
        }));
    }
}
