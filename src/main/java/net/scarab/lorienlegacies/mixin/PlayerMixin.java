package net.scarab.lorienlegacies.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.ability.Abilities;
import net.scarab.lorienlegacies.ability.Incineration;
import net.scarab.lorienlegacies.ability.Pondus;
import net.scarab.lorienlegacies.ability.Telekinesis;
import net.scarab.lorienlegacies.bestowal.Bestowal;
import net.scarab.lorienlegacies.bestowal.Watching;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.data.LegacyHolder;
import net.scarab.lorienlegacies.flight.LegacyFlight;
import net.scarab.lorienlegacies.legacy.Legacy;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Every player carries its LegacyData, saves it, and lets the legacies act in its tick, movement and damage. */
@Mixin(Player.class)
public abstract class PlayerMixin extends LivingEntity implements LegacyHolder {
    @Unique
    private final LegacyData lorienlegacies$data = new LegacyData();

    protected PlayerMixin(EntityType<? extends LivingEntity> type, Level level) {
        super(type, level);
    }

    @Override
    public LegacyData lorienlegacies$data() {
        return lorienlegacies$data;
    }

    @Unique
    private Player lorienlegacies$self() {
        return (Player) (Object) this;
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void lorienlegacies$save(CompoundTag tag, CallbackInfo ci) {
        tag.put(LegacyData.KEY, lorienlegacies$data.save());
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void lorienlegacies$load(CompoundTag tag, CallbackInfo ci) {
        if (tag.contains(LegacyData.KEY, Tag.TAG_COMPOUND)) {
            lorienlegacies$data.load(tag.getCompound(LegacyData.KEY));
        }
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void lorienlegacies$tick(CallbackInfo ci) {
        Abilities.tick(lorienlegacies$self());
    }

    /** Right after vanilla sets noPhysics for the tick (true only for spectators). */
    @Inject(method = "tick", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/player/Player;noPhysics:Z",
            opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER))
    private void lorienlegacies$intangibility(CallbackInfo ci) {
        Pondus.applyIntangibility(lorienlegacies$self());
    }

    /** Superman flight moves the player itself this tick (no gravity, no elytra glide). */
    @Inject(method = "travel", at = @At("HEAD"), cancellable = true)
    private void lorienlegacies$superman(Vec3 input, CallbackInfo ci) {
        if (isControlledByLocalInstance() && LegacyFlight.isSuperman(lorienlegacies$self())) {
            LegacyFlight.travelSuperman(lorienlegacies$self(), jumping);
            ci.cancel();
        }
    }

    /** Avex flight mines at ground speed: vanilla's off-the-ground penalty (5x slower) is skipped. */
    @ModifyExpressionValue(method = "getDestroySpeed", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;onGround()Z"))
    private boolean lorienlegacies$avexMining(boolean onGround) {
        return onGround || LegacyFlight.minesAsOnGround(lorienlegacies$self());
    }

    /** Ximic sees the attack (even one Skin stops), then Telekinesis's Deflect or Pondus may stop it. */
    @Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
    private void lorienlegacies$hurt(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (lorienlegacies$self() instanceof ServerPlayer player) {
            Watching.attacked(player, source);
            if (Telekinesis.deflects(player, source) || Pondus.blocksDamage(player, source, amount)) {
                cir.setReturnValue(false);
            }
        }
    }

    /** Damage was taken: a close call if it left you at 2 hearts or less (bestowal). */
    @Inject(method = "hurt", at = @At("RETURN"))
    private void lorienlegacies$closeCall(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && lorienlegacies$self() instanceof ServerPlayer player) {
            Bestowal.onHurt(player, source);
        }
    }

    /** No fall damage while you have Avex. */
    @Inject(method = "causeFallDamage", at = @At("HEAD"), cancellable = true)
    private void lorienlegacies$avex(float distance, float multiplier, DamageSource source, CallbackInfoReturnable<Boolean> cir) {
        if (Legacies.has(lorienlegacies$self(), Legacy.AVEX)) {
            cir.setReturnValue(false);
        }
    }

    /**
     * A player burning to ash makes no hurt or death cry, as a burning mob makes none (Incineration). Setting a player
     * silent is not enough: a player's own sounds (Player and LocalPlayer playSound) never ask whether it is silent.
     */
    @Inject(method = {"getHurtSound", "getDeathSound"}, at = @At("HEAD"), cancellable = true)
    private void lorienlegacies$burnsSilently(CallbackInfoReturnable<SoundEvent> cir) {
        if (Incineration.kind(this) != Incineration.NONE) {
            cir.setReturnValue(null);
        }
    }

    @Inject(method = "canBeHitByProjectile", at = @At("HEAD"), cancellable = true)
    private void lorienlegacies$intangibleProjectiles(CallbackInfoReturnable<Boolean> cir) {
        if (Pondus.projectilesPassThrough(lorienlegacies$self())) {
            cir.setReturnValue(false);
        }
    }
}
