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
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.boss.EnderDragonPart;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.LorienLegacies;
import net.scarab.lorienlegacies.content.ModContent;
import net.scarab.lorienlegacies.network.Packets;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * What Lumen's fireball does where it bursts (piece 5): flames engulf every mob and player close by and it dies on
 * the spot, all but the Warden, the Wither and the Ender Dragon. A burning hand's hit does the same to what it hits
 * (Pyrokinesis, piece 13), the flames spreading from where it touched. Fire-resistant mobs burn too: the damage is the
 * mod's own kind, not fire, so vanilla's fire immunity never applies (the user, 4 Dec 2026). Players burn to ash as
 * mobs do (the user, 29 Dec 2026: "I want players to turn to ash"); creative players and spectators are left alone.
 * <p>
 * A burned mob keeps its shape: it chars black and turns to ash, then bursts into an ash cloud; an iron
 * golem melts from the top down into a puddle instead. The body is a dead mob standing still for that
 * long ({@link #tickDeath}); the client draws it (client.fire). Its loot comes out when it is gone, cooked
 * as fire would cook it, and as the old fireball (which set mobs alight) left it. A player's body is the dead
 * player, standing as it burns while the death screen is up; what they carried drops at their death, as on any
 * death (keepInventory keeps it), and the body goes when its ash bursts, or at once if they respawn before.
 */
public final class Incineration {
    /** The fireball's damage: {@code data/lorienlegacies/damage_type/lumen_fire.json}. */
    public static final ResourceKey<DamageType> LUMEN_FIRE = ResourceKey.create(Registries.DAMAGE_TYPE,
            new ResourceLocation(LorienLegacies.MOD_ID, "lumen_fire"));
    /**
     * A burning block's, when who set it burning is not about: the same, with a death message that names no one
     * ({@code lumen_burning.json}); lumen_fire's message needs someone to have done it.
     */
    public static final ResourceKey<DamageType> LUMEN_BURNING = ResourceKey.create(Registries.DAMAGE_TYPE,
            new ResourceLocation(LorienLegacies.MOD_ID, "lumen_burning"));

    public static final byte NONE = 0;
    public static final byte ASH = 1;
    public static final byte MOLTEN = 2;

    /** What the client draws where a fireball ends ({@link Packets.LumenFx}). */
    public static final byte FX_BLAST = 0;
    public static final byte FX_STEAM = 1;
    public static final byte FX_BURN_OUT = 2;
    /** Something touching a burning block burned to ash in a puff (an item, a boat, a painting: piece 14). */
    public static final byte FX_ASH = 3;

    /** Mobs whose body is this close to the burst burn with it (times the ball's size: piece 6). */
    public static final double RADIUS = 2.0;
    /** Damage to what it cannot kill outright (the three bosses, armour stands): the old fireball's. */
    public static final float DAMAGE = 18.0F;

    // The body's timeline, in ticks of its deathTime (counted on both sides).
    /** Ash: flames wrap the body. */
    public static final int ENGULF_TICKS = 16;
    /** A burning hand's touch: the flames (and the charring after them) reach the far side of the body this much later. */
    public static final int SPREAD_TICKS = 7;
    /** Ash: the body chars from its own colours to black ash. */
    public static final int CHAR_TICKS = 10;
    /** Ash: it bursts into an ash cloud and is gone. */
    public static final int BURST_TICK = 24;
    /** Iron golem: it glows hot before it runs. */
    public static final int MELT_START = 6;
    /** Iron golem: it melts from the top to the bottom. */
    public static final int MELT_TICKS = 34;
    /** Iron golem: the last of it has run into the puddle. */
    public static final int MELT_END = MELT_START + MELT_TICKS;
    /** The server removes the body this long after its end, so every client has drawn the end first. */
    private static final int REMOVE_DELAY = 2;

    /** A living entity's incineration state (LivingEntityMixin). */
    public interface Target {
        /** How it died: NONE, ASH, MOLTEN, or Glacen's Freezing.SHATTERED or IMPALED (piece 22). */
        byte lorienlegacies$incineration();

        void lorienlegacies$setIncineration(byte kind);

        /** Drops the loot that death held back, if any: {@code cooked}, as fire cooks it. */
        void lorienlegacies$dropHeldLoot(boolean cooked);
    }

    private Incineration() {
    }

    public static byte kind(Entity entity) {
        return entity instanceof Target target ? target.lorienlegacies$incineration() : NONE;
    }

    /** The death tick at which the body is gone: the ash bursts, or the golem has melted away. */
    public static int endTick(byte kind) {
        return kind == MOLTEN ? MELT_END : BURST_TICK;
    }

    /** The death tick at which the body is taken away (on the server, and your own on your client: LocalPlayerMixin). */
    public static int removeTick(byte kind) {
        return endTick(kind) + REMOVE_DELAY;
    }

    /** Burns to ash where a burst or a burning touch reaches it: every mob but the Warden, the Wither and the Ender Dragon, and players. */
    public static boolean burnsToAsh(Entity entity) {
        return entity instanceof Player
                || entity instanceof Mob mob && !(mob instanceof Warden || mob instanceof WitherBoss || mob instanceof EnderDragon);
    }

    public static DamageSource source(ServerLevel level, Entity fireball, @Nullable Entity owner) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(LUMEN_FIRE),
                fireball, owner);
    }

    /**
     * A fireball of {@code size} bursts at {@code at}, flying along {@code motion}; {@code direct} is what it
     * struck, if anything. A grown ball's blast reaches further; every ball chars the ground as far as its
     * blast reaches (Scorch; the user, 5 Dec 2026: small fireballs too).
     */
    public static void blast(ServerLevel level, Vec3 at, Vec3 motion, @Nullable Entity owner, Entity fireball, @Nullable Entity direct,
                             float size) {
        double radius = RADIUS * size;
        fx(level, FX_BLAST, at, motion, size);
        sound(level, at, ModContent.LUMEN_EXPLODE, 4.0F * size, 1.0F / (float) Math.pow(size, 0.3));
        DamageSource source = source(level, fireball, owner);
        Set<Entity> struck = new LinkedHashSet<>();
        if (direct != null) {
            struck.add(direct);
        }
        for (Entity entity : level.getEntities(fireball, new AABB(at, at).inflate(radius + 4.0))) {
            if ((entity instanceof LivingEntity || entity instanceof EnderDragonPart) && entity.isAlive()
                    && !entity.isSpectator() && distance(entity.getBoundingBox(), at) <= radius) {
                struck.add(entity);
            }
        }
        for (Entity entity : struck) {
            if (entity != owner) {
                strike(level, entity, source, null);
            }
        }
        Scorch.around(level, at, radius, owner);              // what it reaches burns, then turns (piece 14)
    }

    /**
     * Pyrokinesis (piece 13): the burning hand hits {@code entity} at {@code at}. It burns as a fireball's burst
     * burns what it strikes, but from that spot outwards, with no blast: nothing is thrown.
     */
    public static void touch(ServerLevel level, Entity entity, ServerPlayer owner, Vec3 at) {
        if (entity.isAlive() && !entity.isSpectator()) {
            strike(level, entity, source(level, owner, owner), at.subtract(entity.position()));
        }
    }

    /**
     * Piece 14: {@code entity} touches a block a fireball set burning, at {@code at}. It burns as a burning hand's
     * hit burns it, from that spot; {@code owner} is who threw the fireball, if they are still about.
     */
    public static void burnTouching(ServerLevel level, Entity entity, @Nullable UUID owner, Vec3 at) {
        Entity thrower = owner == null ? null : level.getEntity(owner);
        DamageSource source = new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(thrower == null ? LUMEN_BURNING : LUMEN_FIRE), thrower);
        strike(level, entity, source, at.subtract(entity.position()));
    }

    /** Piece 14: a thing (an item, a minecart, a boat, a painting, an armour stand) touching a burning block burns to ash. */
    public static void toAsh(ServerLevel level, Entity entity) {
        Vec3 at = entity.getBoundingBox().getCenter();
        fx(level, FX_ASH, at, Vec3.ZERO, Math.max(0.3F, (entity.getBbWidth() + entity.getBbHeight()) / 2.0F));
        sound(level, at, ModContent.LUMEN_BLOCK_CRUMBLE, 0.5F, 1.3F);
        entity.discard();
    }

    /** A fireball of {@code size} went out: in water (steam), or it flew its whole range and burned itself out. */
    public static void fizzle(ServerLevel level, Vec3 at, Vec3 motion, boolean water, float size) {
        fx(level, water ? FX_STEAM : FX_BURN_OUT, at, motion, size);
        sound(level, at, ModContent.LUMEN_FIZZLE, (water ? 1.5F : 1.0F) * size, 1.0F / (float) Math.pow(size, 0.3));
    }

    /** {@code from}: where a burning hand touched it (from its position), or null for a fireball's burst. */
    private static void strike(ServerLevel level, Entity entity, DamageSource source, @Nullable Vec3 from) {
        if (entity instanceof Player player && (player.isSpectator() || player.getAbilities().invulnerable)) {
            return;                                            // creative and spectators: nothing happens to them
        }
        if (burnsToAsh(entity)) {
            incinerate(level, (LivingEntity) entity, source, from);
            return;
        }
        entity.hurt(source, DAMAGE);
    }

    /**
     * Kills a mob or player on the spot and marks its body to burn to ash (or melt, an iron golem). A player dies as
     * from anything else (the death screen, the death message, what they carry dropping or kept), only their body
     * burns instead of falling over.
     */
    private static void incinerate(ServerLevel level, LivingEntity body, DamageSource source, @Nullable Vec3 from) {
        byte kind = body instanceof IronGolem ? MOLTEN : ASH;
        Target target = (Target) body;
        target.lorienlegacies$setIncineration(kind);
        // the clients hear of it before the death itself, so they never draw it falling over or flashing red
        sendKind(body, kind, from);
        boolean wasSilent = body.isSilent();
        body.setSilent(true);                                  // no hurt or death cry: it burns (a player's: PlayerMixin)
        body.hurt(source, Float.MAX_VALUE);
        if (body.isDeadOrDying()) {
            // no knockback: it stands (a player's own client is sent this motion at the end of the tick)
            body.setDeltaMovement(0.0, Math.min(0.0, body.getDeltaMovement().y), 0.0);
            sound(level, body.position().add(0.0, body.getBbHeight() / 2.0, 0.0),
                    kind == MOLTEN ? ModContent.LUMEN_MELT : ModContent.LUMEN_BURN, 1.6F);
        } else {                                               // it survived (a totem, another mod, Impenetrable Skin): undo
            target.lorienlegacies$setIncineration(NONE);
            body.setSilent(wasSilent);
            sendKind(body, NONE, null);
        }
    }

    /**
     * LivingEntity.tickDeath for a burned body: it stands where it died (never tipping over), and at its end
     * its loot drops and it is removed, without vanilla's puff of smoke. True when it handled the tick.
     */
    public static boolean tickDeath(LivingEntity body) {
        byte kind = kind(body);
        if (kind != ASH && kind != MOLTEN) {
            return false;
        }
        body.deathTime++;
        if (body.level() instanceof ServerLevel level) {
            int end = endTick(kind);
            if (body.deathTime == end) {
                ((Target) body).lorienlegacies$dropHeldLoot(true);
                sound(level, body.position().add(0.0, body.getBbHeight() / 2.0, 0.0),
                        kind == MOLTEN ? ModContent.LUMEN_COOL : ModContent.LUMEN_CRUMBLE, 1.4F);
            }
            if (body.deathTime >= removeTick(kind) && !body.isRemoved()) {
                body.remove(Entity.RemovalReason.KILLED);
            }
        }
        return true;
    }

    private static double distance(AABB box, Vec3 point) {
        double dx = Math.max(Math.max(box.minX - point.x, point.x - box.maxX), 0.0);
        double dy = Math.max(Math.max(box.minY - point.y, point.y - box.maxY), 0.0);
        double dz = Math.max(Math.max(box.minZ - point.z, point.z - box.maxZ), 0.0);
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static void sound(ServerLevel level, Vec3 at, SoundEvent sound, float volume) {
        sound(level, at, sound, volume, 1.0F);
    }

    /** {@code pitch} below 1 for a deeper sound (a bigger fireball). */
    private static void sound(ServerLevel level, Vec3 at, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume, pitch * (0.94F + level.random.nextFloat() * 0.12F));
    }

    private static void fx(ServerLevel level, byte kind, Vec3 at, Vec3 motion, float size) {
        Packets.LumenFx packet = new Packets.LumenFx(kind, at.x, at.y, at.z, (float) motion.x, (float) motion.y, (float) motion.z, size);
        for (ServerPlayer player : PlayerLookup.around(level, at, 160.0)) {
            ServerPlayNetworking.send(player, packet);
        }
    }

    /** To everyone who sees {@code body}, and to it if it is a player (its own client draws its body and death too). */
    private static void sendKind(LivingEntity body, byte kind, @Nullable Vec3 from) {
        Packets.Incinerate packet = from == null ? new Packets.Incinerate(body.getId(), kind, false, 0.0F, 0.0F, 0.0F)
                : new Packets.Incinerate(body.getId(), kind, true, (float) from.x, (float) from.y, (float) from.z);
        for (ServerPlayer player : PlayerLookup.tracking(body)) {
            ServerPlayNetworking.send(player, packet);
        }
        if (body instanceof ServerPlayer self) {
            ServerPlayNetworking.send(self, packet);
        }
    }
}
