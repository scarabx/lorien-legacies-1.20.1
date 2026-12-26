package net.scarab.lorienlegacies.ability;

import net.fabricmc.fabric.api.networking.v1.FabricPacket;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.content.LumenFireball;
import net.scarab.lorienlegacies.content.ModContent;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;
import net.scarab.lorienlegacies.network.Packets;
import net.scarab.lorienlegacies.stamina.Stamina;
import net.scarab.lorienlegacies.stamina.StaminaRules;

/**
 * Lumen, fire: one ability, Pyrokinesis. Chosen for the left click, the hand burns (piece 13): a hit on a mob in
 * reach burns it as a fireball's burst burns it, a hit on a block in reach sets that block burning (piece 20), and
 * any other click conjures a fireball on the hand, click again to throw it; Incineration does what it does where it
 * bursts. The burning hand's fire creeps from the hand onto what it touched (Packets.Creep). Left and right click
 * together is Human Fireball (piece 20, once its own ability): you burn all over, flames climbing from the feet, and
 * so does everything touching you; together again puts it out. Passive: immune to fire (VanillaEffects), and while
 * you burn your hits burn too.
 */
public final class Lumen {
    private static final float HIT_DAMAGE = 18.0F;
    private static final int HIT_FIRE_SECONDS = 5;

    // Where the ball leaves the hand at the end of the throw, from the eye: forward, to the throwing side, up.
    private static final double HAND_FORWARD = 0.9;
    private static final double HAND_SIDE = 0.32;
    private static final double HAND_UP = -0.12;
    /** A both-click takes back a fireball conjured this many ticks before it at most (its left click began it). */
    public static final int BOTH_CLICK_TICKS = 4;
    /** How far the burning hand reaches a block (blocks from the eye; the client asks only within its own reach). */
    private static final double BLOCK_REACH = 6.0;
    /** The touched block burns as a burst this big round its middle burns: that block alone. */
    private static final double BLOCK_BURN_RADIUS = 0.9;

    /** The ball flies at what the crosshair is on, this far at most (blocks). */
    private static final double AIM_REACH = 96.0;
    /** ...and at least this far, so it never swings across the view. */
    private static final double AIM_MIN = 4.0;

    private Lumen() {
    }

    /**
     * A left click with Pyrokinesis chosen: conjures a fireball, or throws the one on the hand (FireballCast). A
     * click on a mob in the hand's reach, the hand burning, is the burning hit and never comes here (ClientInput).
     */
    public static void click(ServerPlayer player, LegacyData data) {
        FireballCast cast = data.fireball;
        if (cast.click() == FireballCast.Event.CONJURE && !conjure(player, data)) {
            return;
        }
        sendCast(player, cast);
    }

    /**
     * A new fireball: it costs a fireball's stamina. The burning hand is already that far into the conjure, so it
     * carries on from there (no second ignite: the hand is alight already).
     */
    private static boolean conjure(ServerPlayer player, LegacyData data) {
        float before = data.stamina();
        if (!Stamina.spend(player, StaminaRules.FIREBALL)) {
            return false;
        }
        data.conjuredAt = player.tickCount;
        data.conjureCost = Math.max(0.0F, before - data.stamina());
        data.fireball.conjureFrom(data.burningHand ? data.burningHandAge : 0);
        if (!data.burningHand) {
            sound(player, ModContent.LUMEN_IGNITE, 1.0F);
        }
        return true;
    }

    /**
     * Every tick: the cast moves on; a ball on the hand stays, even when exhausted (it was paid for), and can
     * still be thrown (Abilities.click).
     */
    private static void tickCast(ServerPlayer player, LegacyData data) {
        FireballCast cast = data.fireball;
        if (!cast.active()) {
            return;
        }
        if (!player.isAlive() || player.isSpectator() || !data.has(Legacy.LUMEN) || !data.isOn(Ability.LUMEN_PYROKINESIS)) {
            cast.cancel();
            sendCast(player, cast);
            return;
        }
        // a ball growing on the hand pays for its growth as it grows; with nothing left to pay it stops
        if (cast.growing()) {
            float grows = FireballCast.growthFor(cast.charge() + 1) - FireballCast.growthFor(cast.charge());
            if (!Stamina.spend(player, StaminaRules.FIREBALL_FULL_GROWTH * grows)) {
                cast.stall();
                sendCast(player, cast);
            }
        }
        switch (cast.tick()) {
            case POPPED -> sound(player, ModContent.LUMEN_POP, 0.9F);
            case THROW -> sendCast(player, cast);
            case RELEASED -> release(player, cast.size(0.0F));
            case CONJURE_NEXT -> {
                conjure(player, data);
                sendCast(player, cast);
            }
            default -> {
            }
        }
    }

    /**
     * Left and right click together (piece 20): Human Fireball on, or out again. The left click of the pair already
     * reached the server as a click; a fireball it conjured is taken back, and its stamina given back.
     */
    public static void ignite(ServerPlayer player) {
        LegacyData data = Legacies.data(player);
        if (!data.has(Legacy.LUMEN) || !Legacies.active(player, Ability.LUMEN_PYROKINESIS)) {
            return;
        }
        FireballCast cast = data.fireball;
        // the hand's fire is most of the way into a conjure already, so the ball may be off the hand by now
        if (cast.active() && cast.phase() != FireballCast.Phase.THROW && player.tickCount - data.conjuredAt <= BOTH_CLICK_TICKS + 2) {
            cast.cancel();
            data.setStamina(data.stamina() + data.conjureCost);
            data.conjureCost = 0.0F;
            sendCast(player, cast);
        }
        data.humanFireball = !data.humanFireball;
        if (data.humanFireball) {
            sound(player, ModContent.LUMEN_IGNITE, 1.4F);
        }
    }

    /**
     * The burning hand hits a block in reach (piece 20): that block catches as a fireball's burst sets blocks burning
     * (Scorch), for a burning hit's price. An ore it smelts instead, for a heavier price (piece 25, OreSmelting). A
     * block that does not burn (stone and its kin, bedrock ...) it leaves alone, for nothing. Not while a fireball is
     * on the hand (the click is the fireball's then).
     */
    public static void burnBlock(ServerPlayer player, BlockPos pos, Direction face, Vec3 at) {
        LegacyData data = Legacies.data(player);
        ServerLevel level = player.serverLevel();
        BlockState state = level.getBlockState(pos);
        if (!data.burningHand || data.fireball.active() || !Legacies.active(player, Ability.LUMEN_PYROKINESIS)
                || player.getEyePosition().distanceToSqr(at) > BLOCK_REACH * BLOCK_REACH
                || Vec3.atCenterOf(pos).distanceToSqr(at) > 1.0 || state.isAir()) {
            return;
        }
        if (OreSmelting.ore(state)) {
            if (!player.mayBuild() || !level.mayInteract(player, pos) || state.getDestroySpeed(level, pos) < 0.0F
                    || !Stamina.spend(player, StaminaRules.SMELT_ORE)) {
                return;
            }
            creep(player, at);
            OreSmelting.smelt(level, pos, state, player);
            sound(player, ModContent.LUMEN_IGNITE, 0.8F);
            return;
        }
        if (Scorch.turn(level, state, pos) == null || !Stamina.spend(player, StaminaRules.BURNING_HIT)) {
            return;
        }
        creep(player, at);
        Scorch.around(player.serverLevel(), Vec3.atCenterOf(pos), BLOCK_BURN_RADIUS, player);
        sound(player, ModContent.LUMEN_IGNITE, 0.8F);
    }

    /** The burning hand's fire creeps from the hand onto {@code at}, for everyone who sees it. */
    private static void creep(ServerPlayer player, Vec3 at) {
        sendAround(player, new Packets.Creep(player.getId(), (float) at.x, (float) at.y, (float) at.z, false));
    }

    /** The ball leaves the hand, flying at whatever the crosshair is on; {@code size} is what it grew to there. */
    private static void release(ServerPlayer player, float size) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getViewVector(1.0F);
        Vec3 right = look.cross(new Vec3(0.0, 1.0, 0.0));
        if (right.lengthSqr() < 1.0E-6) {
            float yaw = (float) Math.toRadians(player.getYRot());
            right = new Vec3(-Math.cos(yaw), 0.0, -Math.sin(yaw));
        }
        right = right.normalize();
        Vec3 up = right.cross(look).normalize();
        double side = player.getMainArm() == HumanoidArm.RIGHT ? 1.0 : -1.0;
        Vec3 from = eye.add(look.scale(HAND_FORWARD)).add(right.scale(side * HAND_SIDE)).add(up.scale(HAND_UP));
        // a hand pressed against a wall throws from this side of it, never from inside it (the ball would
        // burst inside the block, out of sight)
        BlockHitResult wall = player.level().clip(new ClipContext(eye, from, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (wall.getType() != HitResult.Type.MISS) {
            from = wall.getLocation().add(eye.subtract(wall.getLocation()).normalize().scale(0.1));
        }
        Vec3 direction = aim(player, eye, look).subtract(from).normalize();
        player.level().addFreshEntity(LumenFireball.thrown(player, from, direction.scale(LumenFireball.SPEED), size));
        sound(player, ModContent.LUMEN_THROW, 1.2F * (float) Math.sqrt(size));
    }

    private static Vec3 aim(ServerPlayer player, Vec3 eye, Vec3 look) {
        Vec3 end = eye.add(look.scale(AIM_REACH));
        BlockHitResult block = player.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        Vec3 point = block.getType() == HitResult.Type.MISS ? end : block.getLocation();
        AABB along = player.getBoundingBox().expandTowards(point.subtract(eye)).inflate(1.0);
        EntityHitResult entity = ProjectileUtil.getEntityHitResult(player, eye, point, along,
                e -> e.isPickable() && !e.isSpectator(), eye.distanceToSqr(point));
        if (entity != null) {
            point = entity.getLocation();
        }
        return eye.distanceTo(point) < AIM_MIN ? eye.add(look.scale(AIM_MIN)) : point;
    }

    /** Tells the player and everyone who can see them where the cast stands. */
    private static void sendCast(ServerPlayer player, FireballCast cast) {
        sendAround(player, new Packets.Cast(player.getId(), Packets.Cast.FIREBALL, (byte) cast.phase().ordinal(), (byte) cast.age(),
                cast.throwQueued(), cast.conjureQueued(), (byte) cast.charge(), cast.stalled()));
    }

    /** To the player and everyone who can see them. */
    private static void sendAround(ServerPlayer player, FabricPacket packet) {
        ServerPlayNetworking.send(player, packet);
        for (ServerPlayer other : PlayerLookup.tracking(player)) {
            if (other != player) {
                ServerPlayNetworking.send(other, packet);
            }
        }
    }

    /**
     * Pyrokinesis's burning hand (piece 13): the hand burns while Pyrokinesis is chosen and legacies can be used;
     * it costs nothing while it simply burns (a hit and a fireball pay). When the stamina is emptied it goes out
     * and Pyrokinesis is put away (other abilities stay chosen and work again once stamina is back), once a ball
     * already on the hand is thrown; so choosing it while exhausted puts it straight away again. Others hear of
     * it every second while it burns, so whoever comes into view sees it.
     */
    private static void tickHand(ServerPlayer player, LegacyData data) {
        if (data.isOn(Ability.LUMEN_PYROKINESIS) && data.exhausted() && !data.fireball.active()) {
            data.setOn(Ability.LUMEN_PYROKINESIS, false);
        }
        boolean lit = data.has(Legacy.LUMEN) && Legacies.active(player, Ability.LUMEN_PYROKINESIS);
        // its fire grows over the hand as a conjure's does, and grows again after a fireball had the hand
        data.burningHandAge = lit && !data.fireball.active() ? Math.min(data.burningHandAge + 1, FireballCast.HANDS_HOLD_TICKS) : 0;
        if (lit != data.burningHand) {
            data.burningHand = lit;
            if (lit) {
                sound(player, ModContent.LUMEN_IGNITE, 1.0F);
            } else {
                // going out, the flames run back down the hand with the same rush of fire, a little lower (piece 21)
                sound(player, ModContent.LUMEN_IGNITE, 0.9F, 0.8F);
            }
            sendAround(player, new Packets.Hands(player.getId(), lit));
        } else if (lit && player.tickCount % 20 == 0) {
            sendAround(player, new Packets.Hands(player.getId(), true));
        }
    }

    private static void sound(ServerPlayer player, SoundEvent sound, float volume) {
        sound(player, sound, volume, 1.0F);
    }

    private static void sound(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
        player.level().playSound(null, player.getX(), player.getEyeY() - 0.3, player.getZ(), sound, SoundSource.PLAYERS,
                volume, pitch * (0.95F + player.getRandom().nextFloat() * 0.1F));
    }

    /**
     * Every melee hit. The burning hand (Pyrokinesis) burns what it hits as a fireball's burst would, from where
     * it touched, for a fireball's price; not while a fireball is on the hand (the hand is not covered in flames
     * then). Otherwise, while a Lumen player is on fire, the hit sets the target on fire.
     */
    public static void onAttack(ServerPlayer player, LivingEntity target) {
        LegacyData data = Legacies.data(player);
        if (data.burningHand && !data.fireball.active() && Legacies.active(player, Ability.LUMEN_PYROKINESIS)
                && Stamina.spend(player, StaminaRules.BURNING_HIT)) {
            Vec3 at = touchPoint(player, target);
            creep(player, at);
            Incineration.touch(player.serverLevel(), target, player, at);
            return;
        }
        if (Legacies.has(player, Legacy.LUMEN) && Legacies.canUse(player) && player.isOnFire()) {
            target.setSecondsOnFire(HIT_FIRE_SECONDS);
            target.hurt(player.damageSources().playerAttack(player), HIT_DAMAGE);
        }
    }

    /** Where the hand meets {@code target}: where the crosshair's line enters its box, or the box's nearest point to the eye. */
    static Vec3 touchPoint(Player player, Entity target) {
        Vec3 eye = player.getEyePosition();
        AABB box = target.getBoundingBox();
        return box.clip(eye, eye.add(player.getViewVector(1.0F).scale(8.0))).orElseGet(() ->
                new Vec3(Mth.clamp(eye.x, box.minX, box.maxX), Mth.clamp(eye.y, box.minY, box.maxY), Mth.clamp(eye.z, box.minZ, box.maxZ)));
    }

    /**
     * Every tick: Pyrokinesis's burning hand and fireball, and Human Fireball (it keeps you alight and sets fire to
     * everything touching you). Human Fireball goes out with Pyrokinesis (put away, exhausted, legacies unusable) and
     * when its drain finds nothing left to pay.
     */
    public static void tick(ServerPlayer player, LegacyData data) {
        tickHand(player, data);
        tickCast(player, data);
        if (data.humanFireball && !(data.has(Legacy.LUMEN) && Legacies.active(player, Ability.LUMEN_PYROKINESIS))) {
            data.humanFireball = false;
        }
        boolean burning = data.humanFireball && Stamina.drain(player, StaminaRules.HUMAN_FIREBALL_PER_TICK);
        if (!burning) {
            data.humanFireball = false;
            data.humanFireballFeet = null;
        }
        if (burning) {
            if (!player.isOnFire()) {
                player.setSecondsOnFire(100);
            }
            burnSurroundings(player, data);
        } else if (data.humanFireballBurning) {
            player.clearFire();
        }
        if (burning != data.humanFireballBurning) {
            data.humanFireballBurning = burning;
            if (!burning) {
                // going out (put out, Pyrokinesis put away, or no stamina left): the flames run back down the body
                // with a rush of fire, as lighting it has one, a little lower (piece 21)
                sound(player, ModContent.LUMEN_IGNITE, 1.2F, 0.8F);
            }
            sendAround(player, new Packets.BodyFire(player.getId(), burning));
        } else if (burning && player.tickCount % 20 == 0) {
            sendAround(player, new Packets.BodyFire(player.getId(), true));
        }
    }

    private static Vec3 nearest(AABB box, Vec3 to) {
        return new Vec3(Mth.clamp(to.x, box.minX, box.maxX), Mth.clamp(to.y, box.minY, box.maxY), Mth.clamp(to.z, box.minZ, box.maxZ));
    }

    /** Your trail burns as a burst this big round the ground of each block you leave: that ground and what grows on it. */
    private static final double TRAIL_RADIUS = 0.9;

    /**
     * Mobs touching you burn to ash with Lumen's fire, and your path burns where you walked: the block you just left, never the one you stand
     * in (piece 20: standing in fire filled the first-person view, which now shows your burning body). It burns with
     * Lumen's own block fire (Scorch, as a fireball's burst and the burning hand burn blocks; the user, 25 Dec 2026):
     * the ground catches and chars, what grows there burns to ash; no vanilla fire, so nothing spreads beyond it.
     */
    private static void burnSurroundings(ServerPlayer player, LegacyData data) {
        ServerLevel level = player.serverLevel();
        AABB touching = new AABB(player.position(), player.position()).inflate(1.0);
        Vec3 chest = player.position().add(0.0, player.getBbHeight() * 0.6, 0.0);
        for (Entity entity : level.getEntities(player, touching, entity -> entity instanceof Mob mob && mob.isAlive()
                && Incineration.kind(mob) == Incineration.NONE)) {
            // Lumen's fire reaches out from the body onto it, and it burns as a burning hand's hit burns it (to ash,
            // fire-resistant mobs too; the Warden, the Wither and the Dragon only hurt; the user, 25 Dec 2026)
            Vec3 at = nearest(entity.getBoundingBox(), chest);
            sendAround(player, new Packets.Creep(player.getId(), (float) at.x, (float) at.y, (float) at.z, true));
            Incineration.touch(level, entity, player, at);
        }
        BlockPos feet = player.blockPosition();
        BlockPos left = data.humanFireballFeet;
        data.humanFireballFeet = feet;
        if (left == null || left.equals(feet)) {
            return;
        }
        Scorch.around(level, Vec3.atBottomCenterOf(left), TRAIL_RADIUS, player);
    }
}
