package net.scarab.lorienlegacies.content;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * A charged block thrown by Kinetic Detonation. It explodes where it hits (strength 3, chaining into
 * nearby victims, ExplosiveChain). Hitting a block, the blast is centred on a living thing within 5
 * blocks if there is one, so near misses still land.
 */
public class KineticProjectile extends ThrowableItemProjectile {
    private static final float STRENGTH = 3.0F;
    private static final double NEAR_MISS_RANGE = 5.0;

    public KineticProjectile(EntityType<? extends KineticProjectile> type, Level level) {
        super(type, level);
    }

    public KineticProjectile(Level level, LivingEntity owner) {
        super(ModContent.THROWN_KINETIC_PROJECTILE, owner, level);
    }

    @Override
    protected Item getDefaultItem() {
        return ModContent.KINETIC_PROJECTILE;
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        explode(position());
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        List<LivingEntity> near = level().getEntitiesOfClass(LivingEntity.class, new AABB(position(), position()).inflate(NEAR_MISS_RANGE), LivingEntity::isAlive);
        explode(near.isEmpty() ? position() : near.get(0).position());
        super.onHitBlock(result);
    }

    private void explode(Vec3 at) {
        if (!level().isClientSide() && !isRemoved()) {
            ExplosiveChain.detonate(level(), this, at, STRENGTH, Level.ExplosionInteraction.MOB);
            discard();
        }
    }
}
