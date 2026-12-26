package net.scarab.lorienlegacies.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.scarab.lorienlegacies.ability.Freezing;
import net.scarab.lorienlegacies.ability.Incineration;
import net.scarab.lorienlegacies.ability.BodyLegacies;
import net.scarab.lorienlegacies.ability.Pondus;
import net.scarab.lorienlegacies.ability.VanillaEffects;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Legacies that stand in for vanilla effects in movement and damage, the body legacies' own rules, a body Lumen's
 * fireball burned (Incineration), and Glacen's ice (Freezing): encased, shattered, impaled.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin implements Incineration.Target, Freezing.Target {
    /** How it died: Incineration.NONE, ASH or MOLTEN, Freezing.SHATTERED or IMPALED. Never saved: the body is gone within seconds. */
    @Unique
    private byte lorienlegacies$incineration;
    /** Ticks it stays encased in Glacen's ice (Freezing), 0 when it is not. Never saved. */
    @Unique
    private int lorienlegacies$encased;
    /** The death that a burned body's loot waits for (it drops when the body is gone). */
    @Unique
    @Nullable
    private DamageSource lorienlegacies$heldLoot;

    @Shadow
    protected abstract void dropAllDeathLoot(DamageSource source);

    @Override
    public byte lorienlegacies$incineration() {
        return lorienlegacies$incineration;
    }

    @Override
    public void lorienlegacies$setIncineration(byte kind) {
        lorienlegacies$incineration = kind;
    }

    @Override
    public int lorienlegacies$encased() {
        return lorienlegacies$encased;
    }

    @Override
    public void lorienlegacies$setEncased(int ticks) {
        lorienlegacies$encased = ticks;
    }

    @Override
    public void lorienlegacies$dropHeldLoot(boolean cooked) {
        DamageSource source = lorienlegacies$heldLoot;
        if (source == null) {
            return;
        }
        lorienlegacies$heldLoot = null;
        if (!cooked) {
            dropAllDeathLoot(source);
            return;
        }
        Entity self = (Entity) (Object) this;
        int fire = self.getRemainingFireTicks();
        self.setRemainingFireTicks(Math.max(fire, 1));         // burned: its loot comes out cooked
        dropAllDeathLoot(source);
        self.setRemainingFireTicks(fire);
    }

    /** A burned, shattered or impaled body keeps still and is removed at its own time. */
    @Inject(method = "tickDeath", at = @At("HEAD"), cancellable = true)
    private void lorienlegacies$ownDeath(CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (Incineration.tickDeath(self) || Freezing.tickDeath(self)) {
            ci.cancel();
        }
    }

    /** Glacen's ice holds what it encased, the cold hurts it, and it thaws (Freezing). */
    @Inject(method = "tick", at = @At("HEAD"))
    private void lorienlegacies$encasedTick(CallbackInfo ci) {
        if (lorienlegacies$encased > 0) {
            Freezing.tick((LivingEntity) (Object) this);
        }
    }

    /** A hit on what Glacen's ice encased breaks the ice (Freezing). */
    @Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
    private void lorienlegacies$breakIce(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (lorienlegacies$encased > 0 && Freezing.onHurt((LivingEntity) (Object) this, source, amount)) {
            cir.setReturnValue(true);
        }
    }

    /** A burned, shattered or impaled body's loot waits until the body is gone. */
    @WrapOperation(method = "die", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;dropAllDeathLoot(Lnet/minecraft/world/damagesource/DamageSource;)V"))
    private void lorienlegacies$holdLoot(LivingEntity self, DamageSource source, Operation<Void> original) {
        if (lorienlegacies$incineration != Incineration.NONE) {
            lorienlegacies$heldLoot = source;
        } else {
            original.call(self, source);
        }
    }

    /** Slow Falling (cut Avex flight), Dolphin's Grace (Accelix) and Fire Resistance (Lumen), without the effects. */
    @WrapOperation(method = {"travel", "aiStep", "hurt"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;hasEffect(Lnet/minecraft/world/effect/MobEffect;)Z"))
    private boolean lorienlegacies$legacyEffects(LivingEntity self, MobEffect effect, Operation<Boolean> original) {
        return original.call(self, effect) || VanillaEffects.emulates(self, effect);
    }

    @Inject(method = "canFreeze", at = @At("HEAD"), cancellable = true)
    private void lorienlegacies$glacen(CallbackInfoReturnable<Boolean> cir) {
        if (BodyLegacies.neverFreezes((LivingEntity) (Object) this)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "canBreatheUnderwater", at = @At("HEAD"), cancellable = true)
    private void lorienlegacies$submari(CallbackInfoReturnable<Boolean> cir) {
        if (BodyLegacies.breathesUnderwater((LivingEntity) (Object) this)) {
            cir.setReturnValue(true);
        }
    }

    /** An intangible player cannot be aimed at (crosshair, melee). */
    @Inject(method = "isPickable", at = @At("HEAD"), cancellable = true)
    private void lorienlegacies$intangible(CallbackInfoReturnable<Boolean> cir) {
        if (Pondus.intangible((LivingEntity) (Object) this)) {
            cir.setReturnValue(false);
        }
    }
}
