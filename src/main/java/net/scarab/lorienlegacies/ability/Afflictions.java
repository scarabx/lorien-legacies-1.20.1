package net.scarab.lorienlegacies.ability;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * What legacies do to the things they hit, without status effects: frozen in place. The slow is the
 * same as the old Slowness VII (-15% a level, seven levels), as a temporary speed modifier that is
 * never saved with the entity and is taken off again when it runs out.
 */
public final class Afflictions {
    private static final UUID FROZEN = UUID.fromString("4c5f0d7e-7a3b-4c42-9d55-2f8f3d1d6a01");
    private static final double FROZEN_SLOW = -1.05;
    /** Entity to the server tick its freeze ends; weak, so unloaded entities are simply forgotten. */
    private static final Map<LivingEntity, Long> FROZEN_UNTIL = new WeakHashMap<>();

    private Afflictions() {
    }

    /** Freezes the entity in place for {@code ticks} (longer freezes win over shorter ones). */
    public static void freeze(LivingEntity entity, int ticks) {
        AttributeInstance speed = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null || entity.getServer() == null) {
            return;
        }
        if (speed.getModifier(FROZEN) == null) {
            speed.addTransientModifier(new AttributeModifier(FROZEN, "Lorien Legacies frozen", FROZEN_SLOW, AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
        long until = entity.getServer().getTickCount() + (long) ticks;
        FROZEN_UNTIL.merge(entity, until, Math::max);
    }

    /** Thaws it now (Cryokinesis's ice broken or melted on a player, piece 22). */
    public static void thaw(LivingEntity entity) {
        AttributeInstance speed = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(FROZEN);
        }
        FROZEN_UNTIL.remove(entity);
    }

    /** Once a server tick: thaws whatever has run out. */
    public static void tick(MinecraftServer server) {
        Iterator<Map.Entry<LivingEntity, Long>> it = FROZEN_UNTIL.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<LivingEntity, Long> entry = it.next();
            LivingEntity entity = entry.getKey();
            if (entity.isRemoved() || server.getTickCount() >= entry.getValue()) {
                AttributeInstance speed = entity.getAttribute(Attributes.MOVEMENT_SPEED);
                if (speed != null) {
                    speed.removeModifier(FROZEN);
                }
                it.remove();
            }
        }
    }
}
