package net.scarab.lorienlegacies.bestowal;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.scarab.lorienlegacies.ability.Pondus;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.legacy.Legacy;
import net.scarab.lorienlegacies.network.Packets;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.DoubleSupplier;

/**
 * How a player gains legacies (REBORN_PLAN.md, piece 12): never from stress, only from a close call, and what
 * nearly killed you decides which legacy it may be. Server side only.
 *
 * <p>A close call is real damage that leaves you alive at 2 hearts or less, or a fall that would kill you. One that
 * fits a situation tries for that situation's legacy, if you have not tried for it in the last 30 seconds (each
 * legacy has its own wait, piece 16); any close call gets Regeneras' own small roll. The chance is shared and grows
 * with every try that gave nothing, and such a try makes the legacy stir on the player's screen, stronger each time.
 * At the cap (5 legacies, Telekinesis and Ximic not counted) only Ximic can come: a close call that fits a situation
 * rolls {@link #XIMIC_CHANCE}, at most once in {@link #XIMIC_WAIT}, {@link #XIMIC_ROLLS} times in a player's life, then
 * never again; with Ximic there is no cap.
 */
public final class Bestowal {
    /** Health at or below this after real damage is a close call: 2 hearts, as in the old mod. */
    public static final float CLOSE_CALL_HEALTH = 4.0F;
    /** A close call tries for a legacy only this long after the last try for it (each legacy its own): 30 seconds. */
    public static final long SAFE_TICKS = 20L * 30;
    /** The chance on the first try, and what each try that gave nothing adds: never more than 5 tries. */
    public static final double FIRST_CHANCE = 0.20;
    public static final double CHANCE_STEP = 0.20;
    /** Regeneras, "nearly dying from anything": its own roll on a close call that gave nothing else. */
    public static final double REGENERAS_CHANCE = 0.01;
    /**
     * Ximic, very rare but not hopeless (the user, 26-27 Dec 2026: "XIMIC is very overpowered and special ... It should
     * be very rare", then "not too rare but very rare ... it shouldn't be guaranteed"): 5 rolls in a player's life at 2%
     * each, so about 1 player in 10 gets it (9.6%), as 1 of the books' 9 Garde. A miss shows nothing.
     */
    public static final double XIMIC_CHANCE = 0.02;
    public static final int XIMIC_ROLLS = 5;
    /** After a Ximic roll, the next only after this long, so one fight rarely takes two (the user, 27 Dec 2026): 1 minute. */
    public static final long XIMIC_WAIT = 20L * 60;
    /**
     * Dark enough for Noxen: light 3 or less where your eyes are (the user, 27 Dec 2026, after a fight in a dark oak forest
     * at night fitted nothing; it was 0). Caves, unlit rooms and forests at night fit; an open field at night (4) does not.
     */
    public static final int DARK = 3;
    /** Legacies a player can have without Ximic (Telekinesis and Ximic do not count). */
    public static final int CAP = 5;
    /** A monster this close (or the one that hurt you) makes it a fight. */
    static final double FIGHT_RANGE = 10.0;
    /** Cornered: monsters this close on at least {@link #CORNERED_SIDES} of your 4 sides. */
    static final double CORNERED_RANGE = 8.0;
    static final int CORNERED_SIDES = 3;
    /** Trapped: in every one of the 8 directions a wall or a monster within this many blocks. */
    static final int TRAPPED_REACH = 3;
    /** Running for your life lasts this long after you stop sprinting (ticks). */
    static final int RUNNING_GRACE = 20;

    /** The dice, from 0 (lucky) to 1. Tests replace it; {@link #FAIR} puts it back. */
    public static final DoubleSupplier FAIR = () -> ThreadLocalRandom.current().nextDouble();
    public static DoubleSupplier dice = FAIR;

    private Bestowal() {
    }

    // ------------------------------------------------------------------ the two kinds of close call

    /** Player.hurt returned true (damage was taken), server side. */
    public static void onHurt(ServerPlayer player, DamageSource source) {
        if (player.isAlive() && player.getHealth() <= CLOSE_CALL_HEALTH) {
            closeCall(player, situations(player, source));
        }
    }

    /** Every server tick for every player: running, and a fall that would kill you. */
    public static void tick(ServerPlayer player) {
        LegacyData data = Legacies.data(player);
        if (player.isSprinting()) {
            data.lastSprintTick = player.tickCount;
        }
        if (player.onGround() || player.isInWater() || player.isInLava() || player.isPassenger() || player.isFallFlying()
                || player.getAbilities().flying || player.getAbilities().invulnerable || player.isSpectator()) {
            data.fallRolled = false;
            return;
        }
        if (data.fallRolled || !player.isAlive() || player.fallDistance <= 3.0F || data.has(Legacy.AVEX)
                || Pondus.intangible(player) || Pondus.skin(player)) {
            return;
        }
        if (fallDamage(player) >= player.getHealth() + player.getAbsorptionAmount()) {
            data.fallRolled = true;
            closeCall(player, EnumSet.of(Legacy.AVEX));
        }
    }

    // ------------------------------------------------------------------ the roll

    static void closeCall(ServerPlayer player, Set<Legacy> situation) {
        LegacyData data = Legacies.data(player);
        if (atCap(data)) {
            // only Ximic can come now: one of its 5 rolls, at most one a minute
            long now = player.serverLevel().getGameTime();
            if (!situation.isEmpty() && data.ximicRolls() < XIMIC_ROLLS && ximicLeft(data, now) == 0) {
                data.setXimicRolls(data.ximicRolls() + 1);
                data.setLastTry(Legacy.XIMIC, now);
                if (dice.getAsDouble() < XIMIC_CHANCE) {
                    bestow(player, data, Legacy.XIMIC);
                } else {
                    // a miss: Ximic stirs, fainter each time, and the last says goodbye (the user, 27 Dec 2026)
                    ServerPlayNetworking.send(player, new Packets.Stir(Legacy.XIMIC.id, data.ximicRolls()));
                }
            }
            return;
        }
        long now = player.serverLevel().getGameTime();
        // what this close call tries for: each fitting legacy you do not have yet
        List<Legacy> tried = new ArrayList<>();
        for (Legacy legacy : situation) {
            if (!data.has(legacy)) {
                tried.add(legacy);
            }
        }
        // a legacy tried for in the last 30 seconds is still the same danger: no roll for it, and its wait starts again
        List<Legacy> ready = new ArrayList<>();
        for (Legacy legacy : tried) {
            if (now - data.lastTry(legacy) >= SAFE_TICKS) {
                ready.add(legacy);
            }
            data.setLastTry(legacy, now);
        }
        // Regeneras ("nearly dying from anything") waits after every close call, so being hit at two hearts again
        // and again cannot roll it every second
        boolean quiet = now - data.lastTry(Legacy.REGENERAS) >= SAFE_TICKS;
        data.setLastTry(Legacy.REGENERAS, now);

        Legacy gained = null;
        Legacy stirred = null;
        if (!ready.isEmpty()) {
            Legacy pick = ready.get(Math.min(ready.size() - 1, (int) (dice.getAsDouble() * ready.size())));
            if (dice.getAsDouble() < chance(data)) {
                gained = pick;
            } else {
                stirred = pick;
            }
        }
        if (gained == null && quiet && !data.has(Legacy.REGENERAS) && dice.getAsDouble() < REGENERAS_CHANCE) {
            gained = Legacy.REGENERAS;
        }
        if (gained != null) {
            bestow(player, data, gained);
        } else if (stirred != null) {
            // nothing yet, but the next try is likelier: the legacy stirs, stronger each time (piece 16)
            data.setCloseCallMisses(data.closeCallMisses() + 1);
            ServerPlayNetworking.send(player, new Packets.Stir(stirred.id, data.closeCallMisses()));
        }
        // a plain close call that gave nothing says nothing: the old "You felt a surge of power... but nothing
        // happened" message is gone (the user, 26 Dec 2026)
    }

    private static void bestow(ServerPlayer player, LegacyData data, Legacy legacy) {
        data.add(legacy);
        data.setCloseCallMisses(0);
        data.forgetSightings(legacy);
        player.sendSystemMessage(Component.translatable("bestowal.lorienlegacies.bestowed", legacy.displayName()));
    }

    /** The chance the next close call that fits a situation gives a legacy (hidden; the op command shows it). */
    public static double chance(LegacyData data) {
        return Math.min(1.0, FIRST_CHANCE + CHANCE_STEP * data.closeCallMisses());
    }

    /**
     * The waits still running at game time {@code now}, for the list: each legacy you do not have yet that a close call
     * tried for in the last 30 seconds, with the seconds left ("lumen 12 s"), soonest first. Regeneras's is in it too.
     */
    public static List<String> waits(LegacyData data, long now) {
        List<Legacy> waiting = new ArrayList<>();
        for (Legacy legacy : Legacy.values()) {
            if (legacy != Legacy.XIMIC && !data.has(legacy) && left(data, legacy, now) > 0) {
                waiting.add(legacy);
            }
        }
        waiting.sort(java.util.Comparator.comparingLong(legacy -> left(data, legacy, now)));
        List<String> waits = new ArrayList<>();
        for (Legacy legacy : waiting) {
            waits.add(legacy.id + " " + time(left(data, legacy, now)));
        }
        return waits;
    }

    /** Ticks left on Ximic's wait at {@code now} (1 minute after its last roll), 0 when the next close call can roll. */
    public static long ximicLeft(LegacyData data, long now) {
        long since = now - data.lastTry(Legacy.XIMIC);
        return since >= 0 && since < XIMIC_WAIT ? XIMIC_WAIT - since : 0;
    }

    /** A wait in ticks as the list writes it: "18 s", "3 min 12 s". */
    public static String time(long ticks) {
        long seconds = (ticks + 19) / 20;
        return seconds >= 60 ? seconds / 60 + " min " + seconds % 60 + " s" : seconds + " s";
    }

    /** Ticks left on {@code legacy}'s wait at {@code now}, 0 when it is not waiting. */
    private static long left(LegacyData data, Legacy legacy, long now) {
        long since = now - data.lastTry(legacy);
        return since >= 0 && since < SAFE_TICKS ? SAFE_TICKS - since : 0;
    }

    /** At the cap: no more normal legacies, only Ximic. */
    public static boolean atCap(LegacyData data) {
        if (data.has(Legacy.XIMIC)) {
            return false;
        }
        int count = 0;
        for (Legacy legacy : Legacy.values()) {
            if (legacy != Legacy.TELEKINESIS && legacy != Legacy.XIMIC && data.has(legacy)) {
                count++;
            }
        }
        return count >= CAP;
    }

    /** Every player has Telekinesis (given on joining, as in the old mod). */
    public static void giveTelekinesis(ServerPlayer player) {
        Legacies.data(player).add(Legacy.TELEKINESIS);
    }

    // ------------------------------------------------------------------ what nearly killed you

    /** The legacies a close call from this damage, here and now, could give (whether you have them or not). */
    public static Set<Legacy> situations(ServerPlayer player, DamageSource source) {
        Set<Legacy> found = EnumSet.noneOf(Legacy.class);
        if (source.is(DamageTypes.DROWN)) {
            found.add(Legacy.SUBMARI);
        }
        if (source.is(DamageTypeTags.IS_FIRE) || player.isOnFire()) {
            found.add(Legacy.LUMEN);
        }
        if (source.is(DamageTypes.FREEZE)) {
            found.add(Legacy.GLACEN);
        }
        if (source.is(DamageTypes.IN_WALL)) {
            found.add(Legacy.PONDUS);
        }
        if (source.is(DamageTypeTags.IS_FALL)) {
            found.add(Legacy.AVEX);
        }
        if (source.is(DamageTypeTags.IS_EXPLOSION)) {
            found.add(Legacy.KINETIC_DETONATION);
        }
        List<Mob> monsters = monsters(player, FIGHT_RANGE);
        if (source.getEntity() instanceof Enemy || !monsters.isEmpty()) {
            if (player.tickCount - Legacies.data(player).lastSprintTick <= RUNNING_GRACE) {
                found.add(Legacy.ACCELIX);
            }
            if (trapped(player)) {
                found.add(Legacy.NOVIS);
            }
            if (cornered(player)) {
                found.add(Legacy.TELETRAS);
            }
            if (inDarkness(player)) {
                found.add(Legacy.NOXEN);
            }
            if (inThunderstorm(player)) {
                found.add(Legacy.STURMA);
            }
        }
        return found;
    }

    private static List<Mob> monsters(ServerPlayer player, double range) {
        AABB box = player.getBoundingBox().inflate(range);
        return player.level().getEntitiesOfClass(Mob.class, box, mob -> mob instanceof Enemy && mob.isAlive()
                && mob.distanceTo(player) <= range);
    }

    /** In all 8 directions a wall (at your feet or head) or a monster within {@link #TRAPPED_REACH} blocks. */
    static boolean trapped(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        BlockPos feet = player.blockPosition();
        List<Mob> near = monsters(player, TRAPPED_REACH + 2);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                boolean closed = false;
                for (int step = 1; step <= TRAPPED_REACH && !closed; step++) {
                    BlockPos at = feet.offset(dx * step, 0, dz * step);
                    closed = blocks(level, at) || blocks(level, at.above()) || occupied(near, at);
                }
                if (!closed) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean blocks(ServerLevel level, BlockPos pos) {
        return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    private static boolean occupied(List<Mob> monsters, BlockPos pos) {
        AABB column = new AABB(pos).expandTowards(0, 1, 0);
        return monsters.stream().anyMatch(mob -> mob.getBoundingBox().intersects(column));
    }

    /** Monsters on at least {@link #CORNERED_SIDES} of your 4 sides (north, east, south, west). */
    static boolean cornered(ServerPlayer player) {
        Set<Direction> sides = EnumSet.noneOf(Direction.class);
        for (Mob mob : monsters(player, CORNERED_RANGE)) {
            double dx = mob.getX() - player.getX();
            double dz = mob.getZ() - player.getZ();
            sides.add(Math.abs(dx) > Math.abs(dz) ? (dx > 0 ? Direction.EAST : Direction.WEST)
                    : (dz > 0 ? Direction.SOUTH : Direction.NORTH));
        }
        return sides.size() >= CORNERED_SIDES;
    }

    /** In the dark: light {@link #DARK} (3) or less where your eyes are. */
    static boolean inDarkness(ServerPlayer player) {
        return player.level().getMaxLocalRawBrightness(BlockPos.containing(player.getEyePosition())) <= DARK;
    }

    /** Outside (open sky above you) in a thunderstorm (the weather as set, not as it looks yet). */
    static boolean inThunderstorm(ServerPlayer player) {
        return player.level().getLevelData().isThundering()
                && player.level().canSeeSky(BlockPos.containing(player.getEyePosition()));
    }

    // ------------------------------------------------------------------ a fall that would kill you

    /**
     * The damage of this fall where it will land, straight down: water, lava, powder snow, cobwebs, ladders and
     * vines and a slime block take it all, hay, honey and beds soften it, the void is death.
     */
    static float fallDamage(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        BlockPos.MutableBlockPos pos = player.blockPosition().mutable();
        double multiplier = 1.0;
        double landing = Double.NaN;
        while (pos.getY() >= level.getMinBuildHeight()) {
            if (!level.getFluidState(pos).isEmpty()) {
                return 0.0F;
            }
            BlockState state = level.getBlockState(pos);
            if (state.is(Blocks.POWDER_SNOW) || state.is(BlockTags.FALL_DAMAGE_RESETTING)) {
                return 0.0F;
            }
            VoxelShape shape = state.getCollisionShape(level, pos);
            if (!shape.isEmpty()) {
                landing = pos.getY() + shape.max(Direction.Axis.Y);
                if (state.is(Blocks.SLIME_BLOCK) && !player.isSuppressingBounce()) {
                    return 0.0F;
                }
                if (state.is(Blocks.HAY_BLOCK) || state.is(Blocks.HONEY_BLOCK)) {
                    multiplier = 0.2;
                } else if (state.is(BlockTags.BEDS)) {
                    multiplier = 0.5;
                }
                break;
            }
            pos.move(Direction.DOWN);
        }
        if (Double.isNaN(landing)) {
            return Float.MAX_VALUE; // nothing below: the void
        }
        double distance = player.fallDistance + Math.max(0.0, player.getY() - landing);
        MobEffectInstance jump = player.getEffect(MobEffects.JUMP);
        float damage = Mth.ceil((distance - 3.0 - (jump == null ? 0 : jump.getAmplifier() + 1)) * multiplier);
        if (damage <= 0.0F) {
            return 0.0F;
        }
        DamageSource fall = player.damageSources().fall();
        damage = CombatRules.getDamageAfterMagicAbsorb(damage, EnchantmentHelper.getDamageProtection(player.getArmorSlots(), fall));
        MobEffectInstance resistance = player.getEffect(MobEffects.DAMAGE_RESISTANCE);
        if (resistance != null) {
            damage *= Math.max(0, 25 - (resistance.getAmplifier() + 1) * 5) / 25.0F;
        }
        return damage;
    }
}
