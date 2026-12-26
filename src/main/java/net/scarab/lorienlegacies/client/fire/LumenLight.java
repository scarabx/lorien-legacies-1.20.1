package net.scarab.lorienlegacies.client.fire;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.ability.FireballCast;
import net.scarab.lorienlegacies.client.light.FireLight;
import net.scarab.lorienlegacies.content.LumenFireball;

/**
 * How much light each of Lumen's fires gives (piece 24; the user: "the more dramatic, the more light. For example, human
 * fireball gives much more light than flaming hands. But it shouldn't be in a very wide area, just around you"): its
 * light at the fire (a torch is 14) and how far it reaches before it is gone. Each fire says its own every tick
 * ({@link #fires}), as strong as it burns then (0 to 1).
 */
public final class LumenLight {
    /** A fire's light at it (0 to 15) and its reach (blocks). */
    public record Glow(float level, float reach) {
        /** This fire at {@code at}, burning at {@code share} (0 to 1) of its full strength. */
        public void at(Vec3 at, float share) {
            FireLight.add(at, level * share, reach);
        }
    }

    public static final Glow HUMAN_FIREBALL = new Glow(15.0F, 6.5F);
    /** A blast flashes, dying away over BLAST_TICKS; a grown ball's reaches further, up to 10. */
    public static final Glow BLAST = new Glow(15.0F, 7.0F);
    public static final int BLAST_TICKS = 16;
    public static final Glow BLOCK_BURNING = new Glow(12.0F, 3.5F);
    /** A grown one reaches up to 6. */
    public static final Glow FIREBALL_FLYING = new Glow(12.0F, 5.0F);
    public static final Glow FIREBALL_ON_HAND = new Glow(11.0F, 5.0F);
    public static final Glow BODY_BURNING = new Glow(11.0F, 4.5F);
    public static final Glow CREEP = new Glow(10.0F, 4.0F);
    public static final Glow BURNING_HAND = new Glow(9.0F, 4.0F);
    public static final Glow MOLTEN_IRON = new Glow(8.0F, 3.0F);
    public static final Glow SMOULDER = new Glow(5.0F, 2.0F);

    private LumenLight() {
    }

    /** Every client tick (FireLight.tick): every fire of Lumen's in the world says its light. */
    public static void fires(ClientLevel level) {
        for (Player player : level.players()) {
            float body = BodyFire.progress(player, 1.0F);
            if (body > 0.0F) {
                HUMAN_FIREBALL.at(player.getBoundingBox().getCenter(), body);
            }
            if (HandFire.ballOnHand(player)) {
                FIREBALL_ON_HAND.at(BodyFire.handPosition(player, 1.0F), 1.0F);
            } else {
                float hand = HandFire.handLit(player);
                if (hand > 0.0F) {
                    BURNING_HAND.at(BodyFire.handPosition(player, 1.0F), hand);
                }
            }
        }
        for (Entity entity : level.entitiesForRendering()) {
            if (entity instanceof LumenFireball ball && !ball.isRemoved()) {
                FireLight.add(ball.position(), FIREBALL_FLYING.level(), Math.min(6.0F, FIREBALL_FLYING.reach() * Mth.sqrt(ball.size())));
            }
        }
        FireFx.lights();
        BlockFlames.lights();
    }

    /** A fireball of {@code size} burst at {@code at}: a flash, the bigger the further. */
    static void blast(Vec3 at, float size) {
        FireLight.flash(at, BLAST.level(), Math.min(10.0F, BLAST.reach() * Mth.sqrt(Math.min(size, FireballCast.MAX_SIZE))), BLAST_TICKS);
    }
}
