package net.scarab.lorienlegacies.content;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Sympathetic detonation for the mod's explosives. A single vanilla explosion falls off steeply with
 * distance, so a blast in a pack of mobs killed only the one it was centred on. Here the blast also
 * sets off weaker secondary blasts centred on nearby victims, the way a real chain detonation spreads,
 * bounded so it can never cascade across a field:
 * <ul>
 * <li>each generation carries {@link #YIELD_FALLOFF} of the previous strength, so it dies out by itself;</li>
 * <li>a blast reaches {@link #REACH_PER_STRENGTH} blocks per point of strength, so weaker reaches less;</li>
 * <li>at most {@link #MAX_DEPTH} generations and {@link #MAX_VICTIMS_PER_BLAST} victims per blast;</li>
 * <li>walls stop it (line of sight), and only the first blast breaks terrain.</li>
 * </ul>
 */
public final class ExplosiveChain {
    private static final float YIELD_FALLOFF = 0.55F;
    private static final float MIN_STRENGTH = 1.0F;
    private static final double REACH_PER_STRENGTH = 2.0;
    private static final int MAX_DEPTH = 3;
    private static final int MAX_VICTIMS_PER_BLAST = 3;

    private ExplosiveChain() {
    }

    /** The first blast keeps the weapon's own interaction (what it breaks, who is blamed). */
    public static void detonate(Level level, Entity cause, Vec3 at, float strength, Level.ExplosionInteraction interaction) {
        level.explode(cause, at.x, at.y, at.z, strength, interaction);
        chain(level, cause, at, strength, 0, new HashSet<>());
    }

    private static void chain(Level level, Entity cause, Vec3 origin, float strength, int depth, Set<Integer> detonated) {
        float next = strength * YIELD_FALLOFF;
        if (depth >= MAX_DEPTH || next < MIN_STRENGTH) {
            return;
        }
        double reach = strength * REACH_PER_STRENGTH;
        List<LivingEntity> victims = new ArrayList<>(level.getEntitiesOfClass(LivingEntity.class, new AABB(origin, origin).inflate(reach),
                entity -> entity.isAlive() && entity != cause && !detonated.contains(entity.getId())
                        && centre(entity).distanceTo(origin) <= reach && inSight(level, origin, entity)));
        victims.sort(Comparator.comparingDouble(entity -> centre(entity).distanceToSqr(origin)));
        for (LivingEntity victim : victims.subList(0, Math.min(MAX_VICTIMS_PER_BLAST, victims.size()))) {
            detonated.add(victim.getId());
            // centred on the body, not the feet: a blast half in the ground often fails to kill its own victim
            Vec3 at = centre(victim);
            level.explode(cause, at.x, at.y, at.z, next, Level.ExplosionInteraction.NONE);
            chain(level, cause, at, next, depth + 1, detonated);
        }
    }

    private static Vec3 centre(Entity entity) {
        return entity.position().add(0.0, entity.getBbHeight() * 0.5, 0.0);
    }

    private static boolean inSight(Level level, Vec3 origin, Entity entity) {
        return level.clip(new ClipContext(origin, centre(entity), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity))
                .getType() == HitResult.Type.MISS;
    }
}
