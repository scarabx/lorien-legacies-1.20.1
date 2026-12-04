package net.scarab.lorienlegacies.client.fire;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.content.LumenFireball;
import net.scarab.lorienlegacies.content.ModContent;
import net.scarab.lorienlegacies.data.Legacies;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * The fireball's two lasting sounds, made from scratch (tools/gen_sounds.py): its quiet roar while it
 * hovers over a hand, and its rushing roar in flight. Each follows what makes it and fades in and out.
 * The one-off sounds (the fire taking the hand, the pop, the throw, the blast) are played by the server.
 */
public final class FireSounds {
    private static final Map<Entity, Loop> PLAYING = new WeakHashMap<>();

    private FireSounds() {
    }

    /** Every client tick, for each player: the hover roar while a ball is on their hand. */
    public static void hover(Player player) {
        if (Legacies.data(player).fireball.holdsBall() && !PLAYING.containsKey(player)) {
            start(player, new Loop(ModContent.LUMEN_HOVER, 0.9F, () -> player.getEyePosition().add(player.getLookAngle().scale(0.6)).add(0.0, -0.3, 0.0),
                    () -> player.isAlive() && !player.isRemoved() && Legacies.data(player).fireball.holdsBall()));
        }
    }

    /** Every client tick of a fireball in flight: its roar. */
    public static void fly(LumenFireball ball) {
        if (!PLAYING.containsKey(ball)) {
            start(ball, new Loop(ModContent.LUMEN_FLY, 1.4F, ball::position, () -> !ball.isRemoved() && !ball.clientStopped));
        }
    }

    private static void start(Entity entity, Loop loop) {
        PLAYING.put(entity, loop);
        Minecraft.getInstance().getSoundManager().play(loop);
    }

    public static void clear() {
        PLAYING.clear();
    }

    private static final class Loop extends AbstractTickableSoundInstance {
        private final float full;
        private final Supplier<Vec3> where;
        private final BooleanSupplier on;
        private float fade = 0.25F;

        Loop(SoundEvent sound, float volume, Supplier<Vec3> where, BooleanSupplier on) {
            super(sound, SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
            this.full = volume;
            this.where = where;
            this.on = on;
            this.looping = true;
            this.delay = 0;
            this.pitch = 0.95F + random.nextFloat() * 0.1F;
            move();
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            fade = on.getAsBoolean() ? Math.min(1.0F, fade + 0.34F) : fade - 0.25F;
            if (fade <= 0.0F) {
                PLAYING.values().remove(this);
                stop();
                return;
            }
            move();
        }

        private void move() {
            Vec3 p = where.get();
            x = p.x;
            y = p.y;
            z = p.z;
            volume = full * Math.max(fade, 0.0F);
        }
    }
}
