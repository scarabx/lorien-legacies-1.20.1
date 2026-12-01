package net.scarab.lorienlegacies.content;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Glacen's icicles: ice spikes burst out of the ground under the target, like evoker fangs (same
 * timing and animation, drawn with the icicles texture), and hurt what stands on them.
 */
public class Icicles extends Entity {
    private static final byte BURST = 4;
    private static final int LIFETIME = 22;
    private static final float DAMAGE = 6.0F;

    private int ticksLeft = LIFETIME;
    private boolean burstStarted;
    private boolean animating;
    @Nullable
    private UUID ownerId;
    @Nullable
    private LivingEntity owner;

    public Icicles(EntityType<? extends Icicles> type, Level level) {
        super(type, level);
    }

    public Icicles(Level level, double x, double y, double z, LivingEntity owner) {
        this(ModContent.ICICLES, level);
        this.owner = owner;
        this.ownerId = owner.getUUID();
        setPos(x, y, z);
    }

    @Nullable
    private LivingEntity owner() {
        if (owner == null && ownerId != null && level() instanceof ServerLevel server && server.getEntity(ownerId) instanceof LivingEntity found) {
            owner = found;
        }
        return owner;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            if (animating && --ticksLeft == 14) {
                spray();
            }
            return;
        }
        if (!burstStarted) {
            level().broadcastEntityEvent(this, BURST);
            burstStarted = true;
        }
        if (ticksLeft == LIFETIME - 7) { // the 8th tick, as evoker fangs
            for (LivingEntity target : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(0.2, 0.0, 0.2))) {
                hurt(target);
            }
        }
        if (--ticksLeft < 0) {
            discard();
        }
    }

    private void hurt(LivingEntity target) {
        LivingEntity source = owner();
        if (!target.isAlive() || target.isInvulnerable() || target == source || (source != null && source.isAlliedTo(target))) {
            return;
        }
        target.hurt(source == null ? damageSources().magic() : damageSources().indirectMagic(this, source), DAMAGE);
    }

    private void spray() {
        for (int i = 0; i < 12; i++) {
            double x = getX() + (random.nextDouble() * 2.0 - 1.0) * getBbWidth() * 0.5;
            double y = getY() + 1.05 + random.nextDouble();
            double z = getZ() + (random.nextDouble() * 2.0 - 1.0) * getBbWidth() * 0.5;
            level().addParticle(ParticleTypes.CRIT, x, y, z,
                    (random.nextDouble() * 2.0 - 1.0) * 0.3, 0.3 + random.nextDouble() * 0.3, (random.nextDouble() * 2.0 - 1.0) * 0.3);
        }
    }

    @Override
    public void handleEntityEvent(byte id) {
        super.handleEntityEvent(id);
        if (id == BURST) {
            animating = true;
            if (!isSilent()) {
                level().playLocalSound(getX(), getY(), getZ(), SoundEvents.EVOKER_FANGS_ATTACK, getSoundSource(), 1.0F, random.nextFloat() * 0.2F + 0.85F, false);
            }
        }
    }

    /** 0 before the burst, rising to 1 as the spikes come up and go down again (IciclesRenderer). */
    public float animationProgress(float partialTick) {
        if (!animating) {
            return 0.0F;
        }
        int left = ticksLeft - 2;
        return left <= 0 ? 1.0F : 1.0F - (left - partialTick) / 20.0F;
    }

    @Override
    protected void defineSynchedData() {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("Owner")) {
            ownerId = tag.getUUID("Owner");
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (ownerId != null) {
            tag.putUUID("Owner", ownerId);
        }
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return new ClientboundAddEntityPacket(this);
    }
}
