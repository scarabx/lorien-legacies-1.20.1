package net.scarab.lorienlegacies.ability;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.function.Predicate;

/** What the player is looking at. */
public final class Targeting {
    private Targeting() {
    }

    /** The nearest entity matching {@code filter} on the player's line of sight, within {@code range} blocks. */
    @Nullable
    public static Entity lookedAtEntity(Player player, double range, Predicate<Entity> filter) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getViewVector(1.0F);
        Vec3 reach = eye.add(look.scale(range));
        AABB area = player.getBoundingBox().expandTowards(look.scale(range)).inflate(1.0);
        Entity best = null;
        double bestDistance = range * range;
        for (Entity entity : player.level().getEntities(player, area, filter)) {
            Optional<Vec3> hit = entity.getBoundingBox().inflate(0.3).clip(eye, reach);
            if (hit.isPresent()) {
                double distance = eye.distanceToSqr(hit.get());
                if (distance < bestDistance) {
                    best = entity;
                    bestDistance = distance;
                }
            }
        }
        return best;
    }

    /** The block the player looks at within {@code range} blocks, water included. */
    public static BlockHitResult lookedAtBlock(Player player, double range) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getViewVector(1.0F).scale(range));
        return player.level().clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, player));
    }

    /** How heavy an entity feels to Telekinesis: its volume in blocks. */
    public static float mass(Entity entity) {
        return entity.getBbWidth() * entity.getBbWidth() * entity.getBbHeight();
    }
}
