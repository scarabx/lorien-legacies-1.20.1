package net.scarab.lorienlegacies.content;

import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.scarab.lorienlegacies.ability.Afflictions;

/** Glacen's iceball: 10 damage and frozen in place for 5 seconds. */
public class IceballProjectile extends ThrowableItemProjectile {
    private static final float DAMAGE = 10.0F;
    private static final int FREEZE_TICKS = 100;
    private static final byte SHATTER = 3;

    public IceballProjectile(EntityType<? extends IceballProjectile> type, Level level) {
        super(type, level);
    }

    public IceballProjectile(Level level, LivingEntity owner) {
        super(ModContent.ICEBALL_PROJECTILE, owner, level);
    }

    @Override
    protected Item getDefaultItem() {
        return ModContent.ICEBALL;
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        if (!level().isClientSide() && result.getEntity() instanceof LivingEntity target) {
            target.hurt(damageSources().thrown(this, getOwner()), DAMAGE);
            Afflictions.freeze(target, FREEZE_TICKS);
        }
    }

    /** Shatters on whatever it hits, like a snowball. */
    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (!level().isClientSide()) {
            level().broadcastEntityEvent(this, SHATTER);
            discard();
        }
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == SHATTER) {
            ItemParticleOption shards = new ItemParticleOption(ParticleTypes.ITEM, getItem());
            for (int i = 0; i < 8; i++) {
                level().addParticle(shards, getX(), getY(), getZ(), 0.0, 0.0, 0.0);
            }
        } else {
            super.handleEntityEvent(id);
        }
    }
}
