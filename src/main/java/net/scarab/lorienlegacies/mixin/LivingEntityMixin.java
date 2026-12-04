package net.scarab.lorienlegacies.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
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
 * Legacies that stand in for vanilla effects in movement and damage, the body legacies' own rules, and a
 * body Lumen's fireball burned (Incineration).
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin implements Incineration.Target {
    /** Incineration.NONE, ASH or MOLTEN. Never saved: the body is gone within two seconds. */
    @Unique
    private byte lorienlegacies$incineration;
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
    public void lorienlegacies$dropHeldLoot() {
        DamageSource source = lorienlegacies$heldLoot;
        if (source == null) {
            return;
        }
        lorienlegacies$heldLoot = null;
        Entity self = (Entity) (Object) this;
        int fire = self.getRemainingFireTicks();
        self.setRemainingFireTicks(Math.max(fire, 1));         // burned: its loot comes out cooked
        dropAllDeathLoot(source);
        self.setRemainingFireTicks(fire);
    }

    /** A burned body stands still and is removed at its own time (Incineration.tickDeath). */
    @Inject(method = "tickDeath", at = @At("HEAD"), cancellable = true)
    private void lorienlegacies$burnedBody(CallbackInfo ci) {
        if (Incineration.tickDeath((LivingEntity) (Object) this)) {
            ci.cancel();
        }
    }

    /** A burned body's loot waits until the body is gone. */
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
