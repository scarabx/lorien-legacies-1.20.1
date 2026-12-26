package net.scarab.lorienlegacies.ability;

import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.fabricmc.fabric.api.networking.v1.FabricPacket;
import net.scarab.lorienlegacies.LorienLegacies;
import net.scarab.lorienlegacies.content.ModContent;
import net.scarab.lorienlegacies.network.Packets;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * What Glacen's Cryokinesis does to what it strikes (piece 22), as Incineration is what Lumen's fire does.
 * <ul>
 *   <li><b>Encased:</b> the frost hand's hit freezes a mob into a block of ice. It cannot move or act and the cold hurts
 *   it, {@link #COLD_DAMAGE} a second, until it dies: the ice never thaws on its own (the user, 26 Dec 2026). Dead, it
 *   stays as it is in the ice for {@link #FROZEN_HOLD_TICKS} while the ice cracks; then the ice breaks off and the body
 *   falls and goes as the game's dead go. A player is held for {@link #ENCASE_TICKS} and then thaws free.</li>
 *   <li><b>Shattered:</b> a hit on an encased mob breaks the ice, and the mob shatters with it: it dies on the spot and is
 *   gone, in shards of ice and frozen pieces of it; its loot drops. The frost hand's own hit cracks the ice and shatters
 *   it {@link #STRIKE_TICKS} later, so that spikes of the same left and right click impale it instead.</li>
 *   <li><b>Impaled:</b> left and right click together on a mob: spikes of ice burst from the ground through it. It dies
 *   at once (in ice, the ice breaks off it: it does not shatter) and hangs on the spike for {@link #IMPALE_HOLD_TICKS};
 *   then the spikes shatter and the body falls and goes as the game's dead go.</li>
 * </ul>
 * The Warden, the Wither and the Ender Dragon are never encased or held (as fire never burns them to ash): they take
 * {@link #DAMAGE}. Players are encased and held as mobs are; breaking the ice on one, or a spike through one, does
 * {@link #DAMAGE} and never kills outright. How a shattered or impaled body dies is kept in the same field as a burned
 * one's ({@link Incineration.Target}), with kinds of its own.
 */
public final class Freezing {
    /** Glacen's ice: the shatter and the spike (data/lorienlegacies/damage_type/glacen_ice.json). */
    public static final ResourceKey<DamageType> GLACEN_ICE = ResourceKey.create(Registries.DAMAGE_TYPE,
            new ResourceLocation(LorienLegacies.MOD_ID, "glacen_ice"));

    /** Kinds of death, beside Incineration's ASH and MOLTEN. */
    public static final byte SHATTERED = 3;
    public static final byte IMPALED = 4;
    /** Let go off the spikes or out of the ice: the game's own death from here (it tips over and goes), its loot dropped. */
    public static final byte FALLEN = 5;
    /** Frozen to death in the ice: it stays as it is while the ice cracks, then the ice breaks off it and it falls. */
    public static final byte FROZEN = 6;

    /** How long the ice holds a player; a mob it holds until it dies or the ice is broken ({@link #FOREVER}). */
    public static final int ENCASE_TICKS = 200;
    public static final int FOREVER = Integer.MAX_VALUE;
    /** Packets.Encase's ticks besides a time in ice: thawed free, broken free, died in it, or struck (cracking). */
    public static final int THAWED = 0;
    public static final int BROKEN = -1;
    public static final int DIED = -2;
    public static final int STRUCK = -3;
    /** A body frozen to death stays in its cracking ice this long before the ice breaks off it. */
    public static final int FROZEN_HOLD_TICKS = 24;
    /** The frost hand's hit on an encased mob shatters it this much later: time for the right click of a both-click. */
    public static final int STRIKE_TICKS = Lumen.BOTH_CLICK_TICKS + 2;
    /** The cold's damage, once a second, while encased (the game's own freezing damage: blazes take five times it). */
    public static final float COLD_DAMAGE = 1.0F;
    /** Ice grows over the mob from where the hand touched it, reaching its far side this much later (the client draws it). */
    public static final int SPREAD_TICKS = 6;
    /** Damage to what it never kills outright (the three bosses, players). */
    public static final float DAMAGE = Incineration.DAMAGE;

    /** The spikes burst up out of the ground in this long, reaching what they impale at its end. */
    public static final int ERUPT_TICKS = 4;
    /** An impaled body hangs on the spike this long after it is struck. */
    public static final int IMPALE_HOLD_TICKS = 60;
    /** A shattered body is gone at once. */
    private static final int SHATTER_END = 1;
    private static final int IMPALE_END = ERUPT_TICKS + IMPALE_HOLD_TICKS;
    /** The server removes a shattered body this long after its end, so every client has drawn the end first. */
    private static final int REMOVE_DELAY = 2;

    /** How far below a mob the ground may be for spikes to reach it. */
    public static final double IMPALE_GROUND = 10.0;

    /** Encased mobs the frost hand has struck, and when their ice shatters (server). */
    private static final Map<LivingEntity, Struck> STRUCK_ICE = new WeakHashMap<>();

    private record Struck(ServerPlayer by, long at) {
    }

    /** A living entity's ice (LivingEntityMixin): ticks it stays encased, 0 when it is not. Never saved. */
    public interface Target {
        int lorienlegacies$encased();

        void lorienlegacies$setEncased(int ticks);
    }

    /** Where on a body a spike goes through. */
    public enum Part {
        HEAD, BODY, LEG
    }

    /** One spike of ice: from its foot in the ground to its tip, {@code radius} thick at the foot, through {@code pierce}. */
    public record Spike(Vec3 base, Vec3 tip, float radius, Vec3 pierce, Part part) {
    }

    private Freezing() {
    }

    public static int encased(Entity entity) {
        return entity instanceof Target target ? target.lorienlegacies$encased() : 0;
    }

    private static boolean boss(Entity entity) {
        return entity instanceof Warden || entity instanceof WitherBoss || entity instanceof EnderDragon;
    }

    public static DamageSource source(ServerLevel level, @Nullable Entity owner) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(GLACEN_ICE), owner);
    }

    // ================================================================== encased

    /**
     * The frost hand hits {@code entity} at {@code at}: it is encased in ice from that spot outwards. False when
     * nothing happened (already encased: that hit breaks the ice instead; or dead).
     */
    public static boolean encase(ServerLevel level, LivingEntity entity, ServerPlayer owner, Vec3 at) {
        if (!entity.isAlive() || entity.isSpectator() || encased(entity) > 0 || entity.isInvulnerable()) {
            return false;                                       // (nothing can hurt an invulnerable one: it would stay in ice)
        }
        Vec3 centre = entity.getBoundingBox().getCenter();
        if (boss(entity)) {
            fx(level, Packets.IceFx.FROST_BURST, at, Vec3.ZERO, (entity.getBbWidth() + entity.getBbHeight()) / 2.0F, owner.getId());
            sound(level, centre, ModContent.GLACEN_ENCASE, 1.2F, 1.2F);
            entity.hurt(source(level, owner), DAMAGE);
            return true;
        }
        int ticks = entity instanceof Player ? ENCASE_TICKS : FOREVER;
        ((Target) entity).lorienlegacies$setEncased(ticks);
        hold(entity);
        if (entity instanceof Player player) {
            Afflictions.freeze(player, ENCASE_TICKS);
        }
        Vec3 from = at.subtract(entity.position());
        send(entity, new Packets.Encase(entity.getId(), ticks, (float) from.x, (float) from.y, (float) from.z, owner.getId()));
        sound(level, centre, ModContent.GLACEN_ENCASE, 1.4F, 1.0F);
        return true;
    }

    /**
     * Every tick of a living entity (LivingEntityMixin), on the server: the ice holds it and the cold hurts it until it
     * dies (a player thaws free after {@link #ENCASE_TICKS}); a struck mob's ice shatters when its time comes.
     */
    public static void tick(LivingEntity entity) {
        if (!(entity.level() instanceof ServerLevel level) || !(entity instanceof Target target)) {
            return;
        }
        int ticks = target.lorienlegacies$encased();
        if (ticks <= 0) {
            return;
        }
        if (!entity.isAlive()) {
            if (Incineration.kind(entity) != FROZEN) {          // dead of something else in the ice: it breaks off
                target.lorienlegacies$setEncased(0);
                STRUCK_ICE.remove(entity);
                send(entity, new Packets.Encase(entity.getId(), THAWED, 0.0F, 0.0F, 0.0F, -1));
            }
            return;
        }
        Struck struck = STRUCK_ICE.get(entity);
        if (struck != null && entity instanceof Mob mob && level.getGameTime() >= struck.at()) {
            STRUCK_ICE.remove(entity);
            shatter(level, mob, source(level, struck.by()));
            return;
        }
        int start = entity instanceof Player ? ENCASE_TICKS : FOREVER;
        ticks--;
        target.lorienlegacies$setEncased(ticks);
        hold(entity);
        if (entity.getRemainingFireTicks() > 0) {
            entity.clearFire();                                   // the ice puts out a burning body (a zombie in the sun)
        }
        if (ticks == 0) {
            if (entity instanceof Player player) {
                Afflictions.thaw(player);
            }
            send(entity, new Packets.Encase(entity.getId(), THAWED, 0.0F, 0.0F, 0.0F, -1));
            sound(level, entity.getBoundingBox().getCenter(), ModContent.GLACEN_THAW, 1.2F, 1.0F);
            return;
        }
        if ((start - ticks) % 20 == 0) {
            if (entity instanceof Mob mob && entity.getHealth() <= COLD_DAMAGE) {
                freezeToDeath(level, mob);                        // the cold has frozen it through
            } else {
                entity.hurt(level.damageSources().freeze(), COLD_DAMAGE);
            }
        }
    }

    /** The cold kills {@code mob} in its ice: it stays as it is, the ice cracks, then breaks off it (tickDeath). */
    private static void freezeToDeath(ServerLevel level, Mob mob) {
        Incineration.Target body = (Incineration.Target) mob;
        body.lorienlegacies$setIncineration(FROZEN);
        send(mob, new Packets.Encase(mob.getId(), DIED, 0.0F, 0.0F, 0.0F, -1));   // before the death: no falling over, no red flash
        boolean wasSilent = mob.isSilent();
        mob.setSilent(true);
        mob.hurt(level.damageSources().freeze(), Float.MAX_VALUE);
        if (mob.isDeadOrDying()) {
            mob.setDeltaMovement(Vec3.ZERO);
            sound(level, mob.getBoundingBox().getCenter(), ModContent.GLACEN_THAW, 0.8F, 1.5F);
        } else {                                                // it survived (a totem, another mod): it is out of the ice
            body.lorienlegacies$setIncineration(Incineration.NONE);
            mob.setSilent(wasSilent);
            ((Target) mob).lorienlegacies$setEncased(0);
            send(mob, new Packets.Encase(mob.getId(), BROKEN, 0.0F, 0.0F, 0.0F, -1));
        }
    }

    /**
     * The frost hand strikes an encased mob: its ice cracks and shatters with it {@link #STRIKE_TICKS} later, unless the
     * same left and right click impales it first.
     */
    public static void strike(ServerLevel level, Mob mob, ServerPlayer by) {
        if (encased(mob) <= 0 || !mob.isAlive() || STRUCK_ICE.containsKey(mob)) {
            return;
        }
        STRUCK_ICE.put(mob, new Struck(by, level.getGameTime() + STRIKE_TICKS));
        send(mob, new Packets.Encase(mob.getId(), STRUCK, 0.0F, 0.0F, 0.0F, -1));
        sound(level, mob.getBoundingBox().getCenter(), ModContent.GLACEN_THAW, 1.0F, 1.5F);
    }

    /** It cannot move: no steps, no jumps, no turning; it still falls, ice and all. */
    private static void hold(LivingEntity entity) {
        entity.setDeltaMovement(0.0, Math.min(0.0, entity.getDeltaMovement().y), 0.0);
        entity.xxa = 0.0F;
        entity.zza = 0.0F;
        entity.setJumping(false);
        if (entity instanceof Mob mob) {
            mob.getNavigation().stop();
        }
    }

    /** A mob's AI does nothing while it is encased (MobMixin). */
    public static boolean frozenStill(Mob mob) {
        return encased(mob) > 0;
    }

    /**
     * LivingEntity.hurt, on the server: a hit on an encased body breaks the ice, something that strikes it (a hand, a
     * weapon, an arrow, an icicle) or an explosion. A mob shatters with it; a player is freed and takes at least
     * {@link #DAMAGE}. True when that replaced the hit. What strikes nothing (fire, lava, a fall, drowning, the cold's own
     * damage) hurts it as it would, and the ice holds.
     */
    public static boolean onHurt(LivingEntity entity, DamageSource source, float amount) {
        if (!(entity.level() instanceof ServerLevel level) || encased(entity) <= 0 || !entity.isAlive() || source.is(DamageTypeTags.IS_FREEZING)
                || entity.isInvulnerableTo(source) || source.is(GLACEN_ICE)) {
            return false;
        }
        if (source.getEntity() == null && source.getDirectEntity() == null && !source.is(DamageTypeTags.IS_EXPLOSION)) {
            return false;
        }
        if (entity instanceof Mob mob) {
            STRUCK_ICE.remove(mob);
            shatter(level, mob, source(level, source.getEntity()));
            return true;
        }
        ((Target) entity).lorienlegacies$setEncased(0);
        if (entity instanceof Player player) {
            Afflictions.thaw(player);
        }
        Vec3 centre = entity.getBoundingBox().getCenter();
        send(entity, new Packets.Encase(entity.getId(), BROKEN, 0.0F, 0.0F, 0.0F, -1));
        sound(level, centre, ModContent.GLACEN_SHATTER, 1.4F, 1.1F);
        entity.hurt(source, Math.max(amount, DAMAGE));
        return true;
    }

    /** Breaks the ice round {@code mob} and the mob with it: it dies and is gone at once, in pieces. */
    private static void shatter(ServerLevel level, Mob mob, DamageSource source) {
        Incineration.Target body = (Incineration.Target) mob;
        ((Target) mob).lorienlegacies$setEncased(0);
        body.lorienlegacies$setIncineration(SHATTERED);
        send(mob, new Packets.Shatter(mob.getId()));        // before the death: no falling over, no red flash
        boolean wasSilent = mob.isSilent();
        mob.setSilent(true);
        mob.hurt(source, Float.MAX_VALUE);
        if (mob.isDeadOrDying()) {
            mob.setDeltaMovement(Vec3.ZERO);
            sound(level, mob.getBoundingBox().getCenter(), ModContent.GLACEN_SHATTER, 1.8F, 1.0F / (float) Math.sqrt(Math.max(0.5F, mob.getBbHeight())));
        } else {                                                // it survived (a totem, another mod): it is out of the ice
            body.lorienlegacies$setIncineration(Incineration.NONE);
            mob.setSilent(wasSilent);
            send(mob, new Packets.Encase(mob.getId(), BROKEN, 0.0F, 0.0F, 0.0F, -1));
        }
    }

    // ================================================================== impaled

    /**
     * Spikes of ice burst from the ground under {@code entity} and impale it (left and right click together). False
     * when there is no ground under it near enough, and nothing happens.
     */
    public static boolean impale(ServerLevel level, LivingEntity entity, ServerPlayer owner) {
        if (!entity.isAlive() || entity.isSpectator()) {
            return false;
        }
        List<Spike> spikes = spikes(level, entity, owner);
        if (spikes.isEmpty()) {
            return false;
        }
        boolean kills = entity instanceof Mob && !boss(entity);
        Spike first = spikes.get(0);
        sound(level, first.base(), ModContent.GLACEN_ERUPT, 2.0F, 1.0F);
        if (!kills) {
            sendImpale(level, entity, spikes, false);
            entity.hurt(source(level, owner), DAMAGE);
            return true;
        }
        Mob mob = (Mob) entity;
        Incineration.Target body = (Incineration.Target) mob;
        ((Target) mob).lorienlegacies$setEncased(0);           // in ice: the spikes break it off (IceFx), it does not shatter
        STRUCK_ICE.remove(mob);
        body.lorienlegacies$setIncineration(IMPALED);
        sendImpale(level, mob, spikes, true);                  // before the death: it never falls over or flashes red
        boolean wasSilent = mob.isSilent();
        mob.setSilent(true);
        mob.hurt(source(level, owner), Float.MAX_VALUE);
        if (mob.isDeadOrDying()) {
            mob.setDeltaMovement(Vec3.ZERO);
            mob.setNoGravity(true);                            // it hangs on the spike
            sound(level, first.pierce(), ModContent.GLACEN_IMPALE, 1.6F, 1.0F);
        } else {
            body.lorienlegacies$setIncineration(Incineration.NONE);
            mob.setSilent(wasSilent);
        }
        return true;
    }

    /**
     * How the spikes go through it, depending on where it is (the user: "sometimes it goes through the head, sometimes
     * through the body, sometimes through the leg"): in the air, one straight up from the ground below through its
     * body; a small one is skewered from below and lifted; a big one takes two or three, a leg, the body and often the
     * head; any other one, at random, through the head, the body or a leg. They come up on the far side of it and lean
     * towards the caster, so the tip bursts out of the side they see.
     */
    static List<Spike> spikes(ServerLevel level, LivingEntity entity, Player owner) {
        List<Spike> spikes = new ArrayList<>();
        Vec3 feet = entity.position();
        BlockHitResult ground = level.clip(new ClipContext(feet.add(0.0, 0.1, 0.0), feet.subtract(0.0, IMPALE_GROUND, 0.0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity));
        if (ground.getType() == HitResult.Type.MISS) {
            return spikes;
        }
        double groundY = ground.getLocation().y;
        float h = entity.getBbHeight();
        float w = entity.getBbWidth();
        Vec3 toward = new Vec3(owner.getX() - entity.getX(), 0.0, owner.getZ() - entity.getZ());
        float yaw = entity.yBodyRot * Mth.DEG_TO_RAD;
        Vec3 forward = new Vec3(-Mth.sin(yaw), 0.0, Mth.cos(yaw));
        toward = toward.lengthSqr() < 1.0E-4 ? forward : toward.normalize();
        Vec3 side = new Vec3(-forward.z, 0.0, forward.x);
        boolean upright = h > w * 1.3F;
        double above = feet.y - groundY;
        var random = entity.getRandom();

        if (above > 1.0) {
            spikes.add(spike(entity, groundY, toward, pierce(entity, Part.BODY, upright, forward, side, 0), Part.BODY, 3.0F, w));
        } else if (h < 0.9F) {
            spikes.add(spike(entity, groundY, toward, pierce(entity, Part.BODY, upright, forward, side, 0), Part.BODY, 6.0F, w));
        } else if (h >= 2.2F || w >= 1.4F) {
            spikes.add(spike(entity, groundY, toward, pierce(entity, Part.BODY, upright, forward, side, 0), Part.BODY, 24.0F, w));
            spikes.add(spike(entity, groundY, toward, pierce(entity, Part.LEG, upright, forward, side, random.nextBoolean() ? 1 : -1),
                    Part.LEG, 10.0F, w));
            if (random.nextFloat() < 0.6F) {
                spikes.add(spike(entity, groundY, toward, pierce(entity, Part.HEAD, upright, forward, side, 0), Part.HEAD, 16.0F, w));
            }
        } else {
            float roll = random.nextFloat();
            Part part = roll < 0.25F ? Part.HEAD : roll < 0.7F ? Part.BODY : Part.LEG;
            float lean = switch (part) {
                case HEAD -> 16.0F;
                case BODY -> 28.0F;
                case LEG -> 10.0F;
            };
            spikes.add(spike(entity, groundY, toward, pierce(entity, part, upright, forward, side, random.nextBoolean() ? 1 : -1),
                    part, lean, w));
        }
        return spikes;
    }

    /**
     * Where on the body a spike goes through ({@code leg}: which side, for a leg). An upright body (taller than it is
     * wide: a zombie, a skeleton, a villager) has its head on top; any other (a pig, a cow, a spider) has it in front.
     */
    private static Vec3 pierce(LivingEntity entity, Part part, boolean upright, Vec3 forward, Vec3 side, int leg) {
        float h = entity.getBbHeight();
        float w = entity.getBbWidth();
        Vec3 feet = entity.position();
        if (upright) {
            return switch (part) {
                case HEAD -> feet.add(0.0, h * 0.86, 0.0);
                case BODY -> feet.add(0.0, h * 0.6, 0.0);
                case LEG -> feet.add(side.scale(leg * w * 0.2)).add(0.0, h * 0.24, 0.0);
            };
        }
        return switch (part) {
            case HEAD -> feet.add(forward.scale(w * 0.5)).add(0.0, h * 0.72, 0.0);
            case BODY -> feet.add(0.0, h * 0.55, 0.0);
            case LEG -> feet.add(forward.scale(w * 0.3 * leg)).add(side.scale(w * 0.28)).add(0.0, h * 0.22, 0.0);
        };
    }

    /**
     * A spike through {@code pierce}: its foot on the ground on the far side from the caster ({@code toward} points at
     * them), leaning towards them by {@code lean} degrees, its tip coming out past the body on their side. A small body
     * is carried further up its spike (IceFx), so its tip reaches further.
     */
    private static Spike spike(LivingEntity entity, double groundY, Vec3 toward, Vec3 pierce, Part part, float lean, float width) {
        double rise = Math.max(0.2, pierce.y - groundY);
        Vec3 base = new Vec3(pierce.x, groundY - 0.15, pierce.z).subtract(toward.scale(rise * Math.tan(lean * Mth.DEG_TO_RAD)));
        Vec3 along = pierce.subtract(base).normalize();
        float exit = switch (part) {
            case HEAD -> 0.5F;
            case BODY -> 0.55F + 0.35F * width + (entity.getBbHeight() < 0.9F ? 0.45F : 0.0F);
            case LEG -> 0.4F;
        };
        float radius = switch (part) {
            case HEAD -> 0.15F;
            case BODY -> 0.2F + 0.1F * Math.min(width, 2.0F);
            case LEG -> 0.14F;
        };
        return new Spike(base, pierce.add(along.scale(exit)), radius, pierce, part);
    }

    private static void sendImpale(ServerLevel level, LivingEntity entity, List<Spike> spikes, boolean held) {
        List<Packets.Impale.Entry> entries = new ArrayList<>();
        for (Spike spike : spikes) {
            entries.add(new Packets.Impale.Entry(spike.base(), spike.tip(), spike.radius(), spike.pierce(), (byte) spike.part().ordinal()));
        }
        Packets.Impale packet = new Packets.Impale(entity.getId(), held, entries);
        for (ServerPlayer player : PlayerLookup.around(level, entity.position(), 160.0)) {
            ServerPlayNetworking.send(player, packet);
        }
    }

    // ================================================================== a body's own death

    /**
     * LivingEntity.tickDeath for a shattered, impaled or frozen body: a shattered one is gone at once; an impaled one
     * hangs where it died and a frozen one stays in its ice; at its end its loot drops and it is let go: the spikes
     * shatter, or the ice breaks off it, and it falls and goes as the game's dead go. True when it handled the tick.
     */
    public static boolean tickDeath(LivingEntity body) {
        byte kind = Incineration.kind(body);
        if (kind != SHATTERED && kind != IMPALED && kind != FROZEN) {
            return false;
        }
        body.deathTime++;
        if (!(body.level() instanceof ServerLevel level)) {
            return true;
        }
        if (kind == SHATTERED) {
            if (body.deathTime == SHATTER_END) {
                ((Incineration.Target) body).lorienlegacies$dropHeldLoot(false);
            }
            if (body.deathTime >= SHATTER_END + REMOVE_DELAY && !body.isRemoved()) {
                body.remove(Entity.RemovalReason.KILLED);
            }
            return true;
        }
        body.setDeltaMovement(Vec3.ZERO);
        if (kind == FROZEN) {
            if (body.deathTime >= FROZEN_HOLD_TICKS) {
                ((Incineration.Target) body).lorienlegacies$dropHeldLoot(false);
                ((Incineration.Target) body).lorienlegacies$setIncineration(FALLEN);
                ((Target) body).lorienlegacies$setEncased(0);
                body.deathTime = 0;                            // the game's own death from here: it tips over and goes
                send(body, new Packets.Encase(body.getId(), THAWED, 0.0F, 0.0F, 0.0F, -1));
                sound(level, body.getBoundingBox().getCenter(), ModContent.GLACEN_THAW, 1.2F, 1.0F);
            }
            return true;
        }
        if (body.deathTime >= IMPALE_END) {
            ((Incineration.Target) body).lorienlegacies$dropHeldLoot(false);
            ((Incineration.Target) body).lorienlegacies$setIncineration(FALLEN);   // a slime still does not split
            body.setNoGravity(false);
            body.deathTime = 0;                                // the game's own death from here: it tips over and goes
            send(body, new Packets.Shatter(body.getId()));
            sound(level, body.position().add(0.0, body.getBbHeight() / 2.0, 0.0), ModContent.GLACEN_SHATTER, 1.4F, 0.8F);
        }
        return true;
    }

    // ================================================================== the client hears

    /** Something of the ice to draw at {@code at}, {@code size} across, reached from player {@code from}'s hand (or -1). */
    static void fx(ServerLevel level, byte kind, Vec3 at, Vec3 motion, float size, int from) {
        Packets.IceFx packet = new Packets.IceFx(kind, at.x, at.y, at.z, (float) motion.x, (float) motion.y, (float) motion.z, size, from);
        for (ServerPlayer player : PlayerLookup.around(level, at, 160.0)) {
            ServerPlayNetworking.send(player, packet);
        }
    }

    /** To everyone who sees {@code entity}, and to it if it is a player. */
    private static void send(Entity entity, FabricPacket packet) {
        for (ServerPlayer player : PlayerLookup.tracking(entity)) {
            ServerPlayNetworking.send(player, packet);
        }
        if (entity instanceof ServerPlayer self) {
            ServerPlayNetworking.send(self, packet);
        }
    }

    static void sound(ServerLevel level, Vec3 at, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume, pitch * (0.94F + level.random.nextFloat() * 0.12F));
    }
}
