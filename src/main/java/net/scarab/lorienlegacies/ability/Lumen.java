package net.scarab.lorienlegacies.ability;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;
import net.scarab.lorienlegacies.stamina.Stamina;
import net.scarab.lorienlegacies.stamina.StaminaRules;

/**
 * Lumen, fire. Fireball (left click), Flaming Hands (on every hit), Human Fireball (you burn and so
 * does everything touching you). Passive: immune to fire (VanillaEffects), and while you burn your hits
 * burn too.
 */
public final class Lumen {
    /** Scoreboard tag on Lumen's fireballs, read by SmallFireballMixin. */
    public static final String FIREBALL_TAG = "lorienlegacies.lumen_fireball";
    private static final float FIREBALL_DAMAGE = 18.0F;
    private static final float HIT_DAMAGE = 18.0F;
    private static final int HIT_FIRE_SECONDS = 5;
    private static final float AURA_DAMAGE = 20.0F;
    private static final int AURA_FIRE_SECONDS = 20;

    private Lumen() {
    }

    public static void fireball(ServerPlayer player) {
        if (!Stamina.spend(player, StaminaRules.FIREBALL)) {
            return;
        }
        Vec3 look = player.getViewVector(1.0F);
        // out of the right hand: chest height, a little to the right, a little forward
        Vec3 hand = player.position().add(0.0, 1.2, 0.0).add(look.yRot((float) Math.toRadians(-30.0)).scale(0.4));
        Vec3 spawn = hand.add(look.scale(0.8));
        SmallFireball fireball = new SmallFireball(player.level(), player, look.x, look.y, look.z);
        fireball.setPos(spawn.x, spawn.y, spawn.z);
        fireball.addTag(FIREBALL_TAG);
        player.level().addFreshEntity(fireball);
    }

    /** SmallFireball.onHitEntity: a Lumen fireball sets the target alight and hits for 18. Returns true when it handled the hit. */
    public static boolean fireballHit(SmallFireball fireball, Entity target) {
        if (fireball.level().isClientSide() || !fireball.getTags().contains(FIREBALL_TAG) || !(target instanceof LivingEntity living)) {
            return false;
        }
        living.setSecondsOnFire(HIT_FIRE_SECONDS);
        living.hurt(fireball.damageSources().thrown(fireball, fireball.getOwner()), FIREBALL_DAMAGE);
        return true;
    }

    /** Every melee hit: Flaming Hands, or any hit while a Lumen player is on fire. */
    public static void onAttack(ServerPlayer player, LivingEntity target) {
        boolean flamingHands = Legacies.active(player, Ability.LUMEN_FLAMING_HANDS)
                && Stamina.spend(player, StaminaRules.FLAMING_HANDS_PER_HIT);
        boolean burning = Legacies.has(player, Legacy.LUMEN) && Legacies.canUse(player) && player.isOnFire();
        if (flamingHands || burning) {
            target.setSecondsOnFire(HIT_FIRE_SECONDS);
            target.hurt(player.damageSources().playerAttack(player), HIT_DAMAGE);
        }
    }

    /** Human Fireball: keeps you alight and sets fire to everything touching you. */
    public static void tick(ServerPlayer player, LegacyData data) {
        if (Legacies.active(player, Ability.LUMEN_HUMAN_FIREBALL) && Stamina.spend(player, StaminaRules.HUMAN_FIREBALL_PER_TICK)) {
            if (!player.isOnFire()) {
                player.setSecondsOnFire(100);
            }
            burnSurroundings(player);
            data.humanFireballBurning = true;
        } else if (data.humanFireballBurning) {
            player.clearFire();
            data.humanFireballBurning = false;
        }
    }

    private static void burnSurroundings(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        AABB touching = new AABB(player.position(), player.position()).inflate(1.0);
        for (Entity entity : level.getEntities(player, touching, entity -> entity instanceof Mob)) {
            entity.setSecondsOnFire(AURA_FIRE_SECONDS);
            entity.hurt(player.damageSources().playerAttack(player), AURA_DAMAGE);
        }
        BlockPos feet = player.blockPosition();
        if (level.isEmptyBlock(feet) && level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), Direction.UP)) {
            level.setBlockAndUpdate(feet, BaseFireBlock.getState(level, feet));
        }
    }
}
