package net.scarab.lorienlegacies.ability;

import net.fabricmc.fabric.api.networking.v1.FabricPacket;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.EnderDragonPart;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FrostedIceBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.content.GlacenIcicle;
import net.scarab.lorienlegacies.content.ModContent;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;
import net.scarab.lorienlegacies.network.Packets;
import net.scarab.lorienlegacies.stamina.Stamina;
import net.scarab.lorienlegacies.stamina.StaminaRules;
import org.jetbrains.annotations.Nullable;

/**
 * Glacen, ice: one click ability, Cryokinesis (piece 22, Iceball, Icicles and Ice Hands as one), and Freeze Water.
 * Chosen for the left click, frost covers the hand: a hit on a mob in reach encases it in ice (Freezing), any other
 * click forms an icicle over the hand, more forming beside it while you wait (up to 3), and the next click launches
 * them all in a fan. Left and right click together on a mob impales it on spikes of ice from the ground. Freeze Water
 * (while on): the water under your feet and the water you look at turn to ice. Passive: you never freeze
 * (LivingEntityMixin.canFreeze).
 */
public final class Glacen {
    /** What an icicle does to what it pierces: an iceball's hit (10 damage, held frozen 5 seconds). */
    private static final float ICICLE_DAMAGE = 10.0F;
    private static final int ICICLE_FREEZE_TICKS = 100;
    /** The fan the icicles fly in: degrees between neighbours (two: 5 either side of the crosshair; three: 10 apart). */
    private static final float[][] FAN = {{0.0F}, {-5.0F, 5.0F}, {-10.0F, 0.0F, 10.0F}};
    /** How far apart the icicles hover over the hand, sideways (blocks), as they leave it. */
    private static final double SPREAD = 0.14;

    // Where the icicles leave the hand at the end of the throw, from the eye: forward, to the throwing side, up.
    private static final double HAND_FORWARD = 0.9;
    private static final double HAND_SIDE = 0.32;
    private static final double HAND_UP = -0.08;
    /** The icicles fly at what the crosshair is on, this far at most (blocks), and at least this far. */
    private static final double AIM_REACH = 96.0;
    private static final double AIM_MIN = 4.0;
    /** Left and right click together impales a mob looked at this far off at most (blocks). */
    public static final double IMPALE_REACH = 48.0;
    private static final double FREEZE_WATER_RANGE = 5.0;

    private Glacen() {
    }

    // ================================================================== the icicles

    /**
     * A left click with Cryokinesis chosen: forms an icicle, or launches those on the hand (IcicleCast). A click on a
     * mob in the hand's reach, the hand covered in frost, is the frost hit and never comes here (ClientInput).
     */
    public static void click(ServerPlayer player, LegacyData data) {
        IcicleCast cast = data.icicles;
        if (cast.click() == HandCast.Event.CONJURE && !conjure(player, data)) {
            return;
        }
        sendCast(player, cast);
    }

    /** A new icicle: it costs an icicle's stamina, and grows from nothing in the frost over the hand. */
    private static boolean conjure(ServerPlayer player, LegacyData data) {
        float before = data.stamina();
        if (!Stamina.spend(player, StaminaRules.ICICLE)) {
            return false;
        }
        data.conjuredAt = player.tickCount;
        data.conjureCost = Math.max(0.0F, before - data.stamina());
        data.icicles.conjureFrom(0);
        sound(player, ModContent.GLACEN_FORM, 0.8F, 1.0F);
        return true;
    }

    /**
     * Every tick: the cast moves on; icicles on the hand stay, even when exhausted (they were paid for), and can still
     * be launched (Abilities.click). Each further icicle is paid for as it begins to form; with nothing left to pay, no
     * more form.
     */
    private static void tickCast(ServerPlayer player, LegacyData data) {
        IcicleCast cast = data.icicles;
        if (!cast.active()) {
            return;
        }
        if (!player.isAlive() || player.isSpectator() || !data.has(Legacy.GLACEN) || !data.isOn(Ability.GLACEN_CRYOKINESIS)) {
            cast.cancel();
            sendCast(player, cast);
            return;
        }
        if (cast.formsNext()) {
            if (Stamina.spend(player, StaminaRules.ICICLE)) {
                sound(player, ModContent.GLACEN_FORM, 0.7F, 1.15F);
            } else {
                cast.stall();
                sendCast(player, cast);
            }
        }
        int count = cast.count();
        switch (cast.tick()) {
            case THROW -> sendCast(player, cast);
            case RELEASED -> release(player, count);
            case CONJURE_NEXT -> {
                conjure(player, data);
                sendCast(player, cast);
            }
            default -> {
            }
        }
    }

    /** The icicles leave the hand, a fan of {@code count} round the crosshair's line. */
    private static void release(ServerPlayer player, int count) {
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
        Vec3 hand = eye.add(look.scale(HAND_FORWARD)).add(right.scale(side * HAND_SIDE)).add(up.scale(HAND_UP));
        Vec3 aim = aim(player, eye, look).subtract(hand).normalize();
        float[] fan = FAN[Mth.clamp(count, 1, IcicleCast.MAX) - 1];
        for (int i = 0; i < fan.length; i++) {
            Vec3 from = hand.add(right.scale(SPREAD * (i - (fan.length - 1) / 2.0)));
            // a hand pressed against a wall throws from this side of it
            BlockHitResult wall = player.level().clip(new ClipContext(eye, from, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            if (wall.getType() != HitResult.Type.MISS) {
                from = wall.getLocation().add(eye.subtract(wall.getLocation()).normalize().scale(0.1));
            }
            Vec3 direction = turn(aim, up, fan[i] * Mth.DEG_TO_RAD);
            player.level().addFreshEntity(GlacenIcicle.thrown(player, from, direction.scale(GlacenIcicle.SPEED)));
        }
        sound(player, ModContent.GLACEN_LAUNCH, 1.0F + 0.15F * count, 1.0F);
    }

    /** {@code v} turned by {@code angle} radians about {@code axis} (a unit vector). */
    private static Vec3 turn(Vec3 v, Vec3 axis, float angle) {
        double c = Math.cos(angle), s = Math.sin(angle);
        return v.scale(c).add(axis.cross(v).scale(s)).add(axis.scale(axis.dot(v) * (1.0 - c)));
    }

    private static Vec3 aim(ServerPlayer player, Vec3 eye, Vec3 look) {
        Vec3 end = eye.add(look.scale(AIM_REACH));
        BlockHitResult block = player.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        Vec3 point = block.getType() == HitResult.Type.MISS ? end : block.getLocation();
        Entity entity = Targeting.lookedAtEntity(player, eye.distanceTo(point), e -> e.isPickable() && !e.isSpectator());
        if (entity != null) {
            point = entity.getBoundingBox().getCenter();
        }
        return eye.distanceTo(point) < AIM_MIN ? eye.add(look.scale(AIM_MIN)) : point;
    }

    /**
     * An icicle ends at {@code at}, flying along {@code motion}: it pierces {@code struck} (an iceball's hit, which
     * also breaks the ice round an encased mob), or shatters on a block, or breaks up at the end of its range.
     */
    public static void icicleBreaks(ServerLevel level, GlacenIcicle icicle, Vec3 at, Vec3 motion, @Nullable Entity struck) {
        if (struck != null) {
            Freezing.fx(level, Packets.IceFx.ICICLE_PIERCE, at, motion, 1.0F, -1);
            Freezing.sound(level, at, ModContent.GLACEN_PIERCE, 1.2F, 1.0F);
            Entity target = struck instanceof EnderDragonPart part ? part.parentMob : struck;
            target.hurt(level.damageSources().thrown(icicle, icicle.getOwner()), ICICLE_DAMAGE);
            if (target instanceof LivingEntity living && living.isAlive() && Freezing.encased(living) == 0) {
                Afflictions.freeze(living, ICICLE_FREEZE_TICKS);
            }
            return;
        }
        Freezing.fx(level, Packets.IceFx.ICICLE_SHATTER, at, motion, 1.0F, -1);
        Freezing.sound(level, at, ModContent.GLACEN_ICICLE_BREAK, 1.0F, 1.0F);
    }

    // ================================================================== the frost hand

    /**
     * Every melee hit: the frost hand (Cryokinesis, the hand covered, no icicle on it) encases what it hits in ice, the
     * cold reaching out from the hand to where it touched, for a frost hit's price; the hit itself then does none of
     * the game's damage, which would break the ice at once. A hit on a mob encased already cracks its ice, which shatters
     * with it a moment later (Freezing.strike), for nothing: the right click of a both-click impales it instead. A hit on
     * a player in ice is the game's own and breaks it (Freezing.onHurt). True when the frost replaced the hit.
     */
    public static boolean onAttack(ServerPlayer player, LivingEntity target) {
        LegacyData data = Legacies.data(player);
        if (!data.frostHand || data.icicles.active() || !Legacies.active(player, Ability.GLACEN_CRYOKINESIS) || !target.isAlive()) {
            return false;
        }
        if (Freezing.encased(target) > 0) {
            if (target instanceof Mob mob) {
                Freezing.strike(player.serverLevel(), mob, player);
                return true;
            }
            return false;
        }
        float before = data.stamina();
        if (!Stamina.spend(player, StaminaRules.FROST_HIT)) {
            return false;
        }
        if (!Freezing.encase(player.serverLevel(), target, player, Lumen.touchPoint(player, target))) {
            data.setStamina(data.stamina() + StaminaRules.FROST_HIT);
            return false;
        }
        // what this left click cost, and when: the left click of a both-click is given back (impale)
        data.conjuredAt = player.tickCount;
        data.conjureCost = Math.max(0.0F, before - data.stamina());
        return true;
    }

    /**
     * Cryokinesis's frost hand: on while Cryokinesis is chosen and legacies can be used; it costs nothing while it is
     * simply on. When the stamina is emptied it goes and Cryokinesis is put away, once icicles already on the hand are
     * launched. Others hear of it every second while it is on, so whoever comes into view sees it.
     */
    private static void tickHand(ServerPlayer player, LegacyData data) {
        if (data.isOn(Ability.GLACEN_CRYOKINESIS) && data.exhausted() && !data.icicles.active()) {
            data.setOn(Ability.GLACEN_CRYOKINESIS, false);
        }
        boolean on = data.has(Legacy.GLACEN) && Legacies.active(player, Ability.GLACEN_CRYOKINESIS);
        if (on != data.frostHand) {
            data.frostHand = on;
            sound(player, ModContent.GLACEN_FROST, on ? 0.9F : 0.7F, on ? 1.0F : 0.85F);
            sendAround(player, new Packets.Frost(player.getId(), on));
        } else if (on && player.tickCount % 20 == 0) {
            sendAround(player, new Packets.Frost(player.getId(), true));
        }
    }

    // ================================================================== impaled

    /**
     * Left and right click together with Cryokinesis chosen: spikes of ice burst from the ground under the mob looked
     * at and impale it (Freezing.impale), for an impale's price. The left click of the pair already reached the server:
     * an icicle it began is taken back and its stamina given back, as is a frost hit it made on that mob a moment
     * before (the spikes break the ice). Not looking at a mob, or with no ground under it near enough: nothing.
     */
    public static void impale(ServerPlayer player) {
        LegacyData data = Legacies.data(player);
        if (!data.has(Legacy.GLACEN) || !Legacies.active(player, Ability.GLACEN_CRYOKINESIS)) {
            return;
        }
        IcicleCast cast = data.icicles;
        if (player.tickCount - data.conjuredAt <= Lumen.BOTH_CLICK_TICKS + 2 && (cast.phase() != HandCast.Phase.THROW)) {
            if (cast.active()) {
                cast.cancel();
                sendCast(player, cast);
            }
            data.setStamina(data.stamina() + data.conjureCost);
            data.conjureCost = 0.0F;
        }
        Entity looked = Targeting.lookedAtEntity(player, IMPALE_REACH, e -> e instanceof LivingEntity living && living.isAlive()
                && !e.isSpectator() && e.isPickable() && e != player && player.hasLineOfSight(e));
        if (!(looked instanceof LivingEntity target)) {
            return;
        }
        if (!Stamina.spend(player, StaminaRules.IMPALE)) {
            return;
        }
        if (!Freezing.impale(player.serverLevel(), target, player)) {
            data.setStamina(data.stamina() + StaminaRules.IMPALE);
        }
    }

    // ================================================================== every tick

    /** Every tick: Cryokinesis's frost hand and icicles, and Freeze Water. */
    public static void tick(ServerPlayer player, LegacyData data) {
        tickHand(player, data);
        tickCast(player, data);
        if (!Legacies.active(player, Ability.GLACEN_FREEZE_WATER) || !Stamina.drain(player, StaminaRules.FREEZE_WATER_PER_TICK)) {
            return;
        }
        freeze(player, player.blockPosition().below());
        BlockHitResult look = Targeting.lookedAtBlock(player, FREEZE_WATER_RANGE);
        if (look.getType() == HitResult.Type.BLOCK) {
            freeze(player, look.getBlockPos());
        }
    }

    /**
     * Freeze Water, as Frost Walker does (the user, 26 Dec 2026: "make it melt, just like frost walker ice"): still water
     * turns to the game's frosted ice, which cracks and melts back to water in a few seconds (slower in the dark).
     */
    private static void freeze(ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.serverLevel();
        if (level.getBlockState(pos) == FrostedIceBlock.meltsInto() && Stamina.spend(player, StaminaRules.FREEZE_WATER_PER_BLOCK)) {
            level.setBlockAndUpdate(pos, Blocks.FROSTED_ICE.defaultBlockState());
            level.scheduleTick(pos, Blocks.FROSTED_ICE, Mth.nextInt(player.getRandom(), 60, 120));
        }
    }

    // ================================================================== telling the clients

    /** Tells the player and everyone who can see them where the icicles stand. */
    private static void sendCast(ServerPlayer player, IcicleCast cast) {
        sendAround(player, new Packets.Cast(player.getId(), Packets.Cast.ICICLES, (byte) cast.phase().ordinal(), (byte) cast.age(),
                cast.throwQueued(), cast.conjureQueued(), (byte) cast.charge(), cast.stalled()));
    }

    private static void sendAround(ServerPlayer player, FabricPacket packet) {
        ServerPlayNetworking.send(player, packet);
        for (ServerPlayer other : PlayerLookup.tracking(player)) {
            if (other != player) {
                ServerPlayNetworking.send(other, packet);
            }
        }
    }

    private static void sound(ServerPlayer player, SoundEvent sound, float volume, float pitch) {
        player.level().playSound(null, player.getX(), player.getEyeY() - 0.3, player.getZ(), sound, SoundSource.PLAYERS,
                volume, pitch * (0.95F + player.getRandom().nextFloat() * 0.1F));
    }
}
