package net.scarab.lorienlegacies.client.fire;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.ability.Incineration;
import net.scarab.lorienlegacies.client.body.HeldPose;
import net.scarab.lorienlegacies.content.LumenFireball;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Lumen's fire in the world (piece 5), all on the client: the fireball in flight and its wake, the blast,
 * the flames that wrap a burned mob, its ash cloud, a melting golem's drips and its puddle. The server only
 * says where a fireball ended and which mobs burned; everything seen is made here, from the mod's own sheet.
 * <p>
 * Particles ("sparks") live a few ticks to a few seconds, move with simple physics and age through a row
 * of the sheet; they are drawn back to front in one batch after the world's translucent pass.
 */
public final class FireFx {
    /** The fireball's radius in flight (blocks). */
    public static final float BALL_RADIUS = 0.3F;
    private static final int MAX_SPARKS = 8000;

    private static final List<Spark> SPARKS = new ArrayList<>();
    private static final List<Puddle> PUDDLES = new ArrayList<>();
    private static final Map<Integer, Body> BODIES = new HashMap<>();
    private static final List<Creep> CREEPS = new ArrayList<>();
    /**
     * Ticks the burning hand's fire takes to creep from the hand onto what it touched (piece 20; 6, from 4, in piece
     * 21 so it is seen going).
     */
    public static final int CREEP_TICKS = 6;

    /** Fire creeping from a burning hand onto what it touched: it spreads along the way, nothing flies. */
    private static final class Creep {
        final Vec3 from;
        final Vec3 to;
        int age;

        Creep(Vec3 from, Vec3 to) {
            this.from = from;
            this.to = to;
        }
    }
    private static final RandomSource RANDOM = RandomSource.create();
    private static final Vector3f WORLD_UP = new Vector3f(0.0F, 1.0F, 0.0F);
    /** How far a flying fireball's flame leans back from its flight (1 would be 45 degrees). */
    private static final float FLAME_LEAN = 0.6F;

    private FireFx() {
    }

    // ================================================================== state

    /** A particle: position and motion in the world, a size, an age, and how it is drawn. */
    static final class Spark {
        double x, y, z, xo, yo, zo, vx, vy, vz;
        /** Motion kept each tick; and what is added to the upward motion each tick (rising smoke, falling ash). */
        float drag = 0.9F, lift;
        float size0, size1, roll, spin;
        int age, life, delay;
        int row, col;
        /** Ages through its row (flames, puffs) instead of showing one cell. */
        boolean staged;
        /** A tongue of flame: stands along the world's up, its root at its position. */
        boolean tongue;
        /** Darkened by the world's light (smoke, ash), instead of glowing. */
        boolean lit;
        /** Comes to rest on the ground (ash, flakes). */
        boolean settles;
        boolean resting;
        float flutter;
        float r = 1.0F, g = 1.0F, b = 1.0F, a = 1.0F;
        float light = 1.0F;
        float fadeIn = 0.08F, fadeOut = 0.3F;
        double depth;

        Spark at(double px, double py, double pz) {
            x = xo = px;
            y = yo = py;
            z = zo = pz;
            return this;
        }

        Spark move(double mx, double my, double mz) {
            vx = mx;
            vy = my;
            vz = mz;
            return this;
        }

        Spark cell(int row, int col, boolean staged) {
            this.row = row;
            this.col = col;
            this.staged = staged;
            return this;
        }

        Spark size(float from, float to) {
            size0 = from;
            size1 = to;
            return this;
        }

        Spark life(int ticks) {
            life = Math.max(1, ticks);
            return this;
        }

        Spark tint(float r, float g, float b, float a) {
            this.r = r;
            this.g = g;
            this.b = b;
            this.a = a;
            return this;
        }

        Spark physics(float drag, float lift) {
            this.drag = drag;
            this.lift = lift;
            return this;
        }
    }

    /** A burned mob's body as the client sees it: its pose frozen at the moment it burned, and its surface. */
    public static final class Body extends HeldPose {
        public final LivingEntity entity;
        public final byte kind;
        /** Points on the drawn body, relative to the entity's position (world axes), from the last frame. */
        final List<Vector3f> surface = new ArrayList<>();
        /** The ash burst (or the golem has run into its puddle): the body is no longer drawn. */
        public boolean gone;
        Puddle puddle;
        /**
         * Where a burning hand touched it (Pyrokinesis, piece 13), from its position (world axes): the flames
         * spread from there. Null when a fireball's burst burned it all at once.
         */
        @Nullable
        public final Vector3f touched;
        /** How far from where it was touched its far side is (blocks). */
        private final float reach;

        Body(LivingEntity entity, byte kind, @Nullable Vector3f touched) {
            super(entity);
            this.entity = entity;
            this.kind = kind;
            this.touched = touched;
            float far = 0.0F;
            if (touched != null) {
                AABB box = entity.getBoundingBox().move(entity.position().reverse());
                for (int i = 0; i < 8; i++) {
                    float x = (float) ((i & 1) == 0 ? box.minX : box.maxX) - touched.x;
                    float y = (float) ((i & 2) == 0 ? box.minY : box.maxY) - touched.y;
                    float z = (float) ((i & 4) == 0 ? box.minZ : box.maxZ) - touched.z;
                    far = Math.max(far, Mth.sqrt(x * x + y * y + z * z));
                }
            }
            this.reach = far;
        }

        /** Ticks since it burned, smooth between ticks. */
        public float time(float partial) {
            return entity.deathTime + partial;
        }

        /** Hands the renderer's sampled surface points over (BodyRender). */
        void surface(List<Vector3f> points) {
            if (!points.isEmpty()) {
                surface.clear();
                surface.addAll(points);
            }
        }

        /**
         * Ticks after it burned at which the flames reach the point (x, y, z), from its position: at once where
         * the hand touched, the far side Incineration.SPREAD_TICKS later; 0 everywhere for a fireball's burst.
         */
        public float delay(float x, float y, float z) {
            if (touched == null) {
                return 0.0F;
            }
            float dx = x - touched.x, dy = y - touched.y, dz = z - touched.z;
            float d = Mth.sqrt(dx * dx + dy * dy + dz * dz);
            return Incineration.SPREAD_TICKS * Mth.clamp((d - 0.1F) / Math.max(0.2F, reach - 0.1F), 0.0F, 1.0F);
        }

        float delay(Vec3 point) {
            return delay((float) (point.x - entity.getX()), (float) (point.y - entity.getY()), (float) (point.z - entity.getZ()));
        }

        /** A point on the body the flames have reached by {@code time} (world, absolute). */
        Vec3 reached(float time) {
            for (int i = 0; i < 8; i++) {
                Vec3 p = point();
                if (delay(p) <= time) {
                    return p;
                }
            }
            return touched == null ? point() : entity.position().add(touched.x, touched.y, touched.z);
        }

        /** A point on the body (world, absolute), or in its box when it was never drawn. */
        Vec3 point() {
            if (!surface.isEmpty()) {
                Vector3f p = surface.get(RANDOM.nextInt(surface.size()));
                return entity.position().add(p.x, p.y, p.z);
            }
            AABB box = entity.getBoundingBox();
            return new Vec3(Mth.lerp(RANDOM.nextDouble(), box.minX, box.maxX), Mth.lerp(RANDOM.nextDouble(), box.minY, box.maxY),
                    Mth.lerp(RANDOM.nextDouble(), box.minZ, box.maxZ));
        }
    }

    /** The molten iron an iron golem leaves: it spreads as the golem runs down, glows, hardens, then goes. */
    static final class Puddle {
        static final int GLOW_FROM = Incineration.MELT_TICKS + 8;
        static final int COOL_TICKS = 140;
        static final int STAYS = 600;
        static final int FADE = 40;
        final double x, y, z;
        final float radius, turn;
        int age;

        Puddle(double x, double y, double z, float radius) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.radius = radius;
            this.turn = RANDOM.nextFloat() * Mth.TWO_PI;
        }
    }

    // ================================================================== from the server

    /** A mob burned (or, kind NONE, lived after all); {@code touched}: where a burning hand touched it, from its position. */
    public static void burned(LivingEntity entity, byte kind, @Nullable Vector3f touched) {
        if (entity instanceof Incineration.Target target) {
            target.lorienlegacies$setIncineration(kind);
        }
        if (kind == Incineration.NONE) {
            BODIES.remove(entity.getId());
        } else {
            BODIES.put(entity.getId(), new Body(entity, kind, touched));
        }
    }

    public static Body body(Entity entity) {
        return BODIES.get(entity.getId());
    }

    /** A fireball of {@code size} (1 normal) ended at {@code at}, flying along {@code motion}. */
    public static void ended(byte kind, Vec3 at, Vec3 motion, float size) {
        switch (kind) {
            case Incineration.FX_BLAST -> {
                blast(at, motion, size);                                // what it reaches burns: BlockFlames (piece 14)
                LumenLight.blast(at, size);
            }
            case Incineration.FX_STEAM -> steam(at, size);
            case Incineration.FX_ASH -> ashPuff(at, size);
            default -> burnOut(at, motion, size);
        }
    }

    /**
     * Every client tick (LumenLight): the light of the fire creeping from a hand, of each burning body (alight as its
     * flames spread over it, until it bursts into ash or has melted), and of molten iron while it glows.
     */
    static void lights() {
        for (Creep creep : CREEPS) {
            float front = Math.min(1.0F, (creep.age + 1) / (float) CREEP_TICKS);
            LumenLight.CREEP.at(creep.from.lerp(creep.to, front), 1.0F);
        }
        for (Body body : BODIES.values()) {
            int time = body.entity.deathTime;
            Vec3 middle = body.entity.getBoundingBox().getCenter();
            if (body.gone) {
                continue;
            }
            if (body.kind == Incineration.ASH && time < Incineration.BURST_TICK) {
                LumenLight.BODY_BURNING.at(middle, Mth.clamp((time + 1) / (float) Incineration.SPREAD_TICKS, 0.3F, 1.0F));
            } else if (body.kind == Incineration.MOLTEN && time < Incineration.MELT_END) {
                LumenLight.BODY_BURNING.at(middle, 1.0F);
            }
        }
        for (Puddle puddle : PUDDLES) {
            float cool = Mth.clamp((puddle.age - Puddle.GLOW_FROM) / (float) Puddle.COOL_TICKS, 0.0F, 1.0F);
            if (cool < 1.0F) {
                LumenLight.MOLTEN_IRON.at(new Vec3(puddle.x, puddle.y + 0.1, puddle.z), 1.0F - cool);
            }
        }
    }

    public static void clear() {
        SPARKS.clear();
        PUDDLES.clear();
        BODIES.clear();
        CREEPS.clear();
    }

    /**
     * A burning hand touched something at {@code to} (piece 20): its fire creeps from the hand onto it, as fire runs
     * along something it can burn, over CREEP_TICKS; there the touched thing's own fire takes over. Not a beam and
     * not a shot: tongues catch along the way and rise and die where they are. Piece 21 (the user: "more clearly
     * visible/eye-catching/dramatic"): a bright, big front leads it, throwing embers, the way behind it stays alight
     * until it arrives, and it flares up where it catches.
     */
    public static void creep(Player player, Vec3 to, boolean fromBody) {
        CREEPS.add(new Creep(fromBody ? nearestOnBody(player, to) : BodyFire.handPosition(player, 1.0F), to));
    }

    /** Human Fireball's fire reaches out from the burning body: from the spot on it nearest {@code to}. */
    private static Vec3 nearestOnBody(Player player, Vec3 to) {
        net.minecraft.world.phys.AABB body = player.getBoundingBox();
        return new Vec3(Math.max(body.minX, Math.min(body.maxX, to.x)), Math.max(body.minY, Math.min(body.maxY, to.y)),
                Math.max(body.minZ, Math.min(body.maxZ, to.z)));
    }

    private static void tickCreeps() {
        Iterator<Creep> creeps = CREEPS.iterator();
        while (creeps.hasNext()) {
            Creep creep = creeps.next();
            float front = (creep.age + 1) / (float) CREEP_TICKS;
            float behind = creep.age / (float) CREEP_TICKS;
            double length = creep.from.distanceTo(creep.to);
            int alive = CREEP_TICKS - creep.age + 3;           // what catches now burns until the front arrives, and a little after
            int count = 4 + (int) Math.ceil(length * 6.0);
            for (int i = 0; i < count; i++) {
                // most of them where the fire is creeping to now, the rest along the way it came
                float k = RANDOM.nextFloat() < 0.6F ? Mth.lerp(RANDOM.nextFloat(), behind, front) : RANDOM.nextFloat() * front;
                Vec3 p = creep.from.lerp(creep.to, k);
                float size = (0.18F + 0.16F * RANDOM.nextFloat()) * (0.7F + 0.6F * k);
                add(tongue(p.x + jitter(0.06), p.y + jitter(0.06), p.z + jitter(0.06), size, alive + RANDOM.nextInt(3)));
            }
            // the front: a big bright tongue in a glow, throwing embers
            Vec3 head = creep.from.lerp(creep.to, front);
            add(tongue(head.x, head.y, head.z, 0.42F + 0.1F * RANDOM.nextFloat(), 4));
            glowAt(head, 0.9F, 3);
            for (int i = 0; i < 2; i++) {
                ember(head.x, head.y, head.z, jitter(0.08), 0.04 + RANDOM.nextDouble() * 0.06, jitter(0.08), 10 + RANDOM.nextInt(10));
            }
            if (++creep.age >= CREEP_TICKS) {
                // it catches: a flare where it arrived
                Vec3 at = creep.to;
                glowAt(at, 1.6F, 6);
                for (int i = 0; i < 10; i++) {
                    add(tongue(at.x + jitter(0.25), at.y + jitter(0.2), at.z + jitter(0.25), 0.3F + 0.2F * RANDOM.nextFloat(),
                            6 + RANDOM.nextInt(5)));
                }
                for (int i = 0; i < 6; i++) {
                    ember(at.x, at.y, at.z, jitter(0.15), 0.05 + RANDOM.nextDouble() * 0.1, jitter(0.15), 14 + RANDOM.nextInt(12));
                }
                creeps.remove();
            }
        }
    }

    /** A warm glow, as the blast's flash but small. */
    private static void glowAt(Vec3 at, float size, int life) {
        Spark glow = new Spark().at(at.x, at.y, at.z).cell(Flames.BITS, Flames.GLOW, false).size(size, size * 1.2F).life(life)
                .tint(1.0F, 0.7F, 0.35F, 0.0F);
        glow.fadeIn = 0.0F;
        glow.fadeOut = 0.7F;
        add(glow);
    }

    // ================================================================== effects

    /** Every client tick of a fireball in flight: its wake of flame, smoke and embers along this tick's path. */
    public static void trail(LumenFireball ball) {
        // from where it is drawn now to where it is drawn next tick (it may still be easing off the hand)
        Vec3 from = ball.position().add(ball.handOffset(ball.tickCount));
        Vec3 move = ball.position().add(ball.getDeltaMovement()).add(ball.handOffset(ball.tickCount + 1)).subtract(from);
        Vec3 back = move.normalize().scale(-0.05);
        float k = ball.size();                                  // a grown ball leaves a wider, smokier wake
        int steps = 5;
        for (int i = 0; i < steps; i++) {
            double t = i / (double) steps;
            double px = from.x + move.x * t, py = from.y + move.y * t, pz = from.z + move.z * t;
            // flames shed from the ball: short licks that shrink behind it
            add(new Spark().at(px + jitter(0.08 * k), py + jitter(0.08 * k), pz + jitter(0.08 * k))
                    .move(back.x + jitter(0.02), back.y + 0.03 + jitter(0.02), back.z + jitter(0.02))
                    .cell(Flames.BILLOW, 0, true).size(0.5F * k, 0.22F * k).life(5 + RANDOM.nextInt(3)).physics(0.8F, 0.01F)
                    .tint(1.0F, 1.0F, 1.0F, 0.8F));
            if (i % 2 == 0) {
                add(new Spark().at(px + jitter(0.1 * k), py + jitter(0.1 * k), pz + jitter(0.1 * k))
                        .move(jitter(0.03), 0.02, jitter(0.03))
                        .cell(Flames.WISP, RANDOM.nextInt(8), false).size(0.38F * k, 0.12F * k).life(6 + RANDOM.nextInt(4))
                        .physics(0.85F, 0.012F).tint(1.0F, 1.0F, 1.0F, 0.6F));
            }
            if (i == 2) {
                // only a little wider for a grown ball: seen from behind, the wake lines up in front of
                // the burst, and a wide one would hide it behind a smudge of smoke
                float wide = Mth.sqrt(k);
                Spark smoke = new Spark().at(px + jitter(0.1 * k), py + jitter(0.1 * k), pz + jitter(0.1 * k))
                        .move(jitter(0.02), 0.025, jitter(0.02))
                        .cell(Flames.SMOKE, 0, true).size(0.32F * wide, 1.3F * wide).life(28 + RANDOM.nextInt(18)).physics(0.9F, 0.003F)
                        .tint(1.0F, 1.0F, 1.0F, 0.75F);
                smoke.lit = true;
                smoke.delay = 2;
                smoke.roll = RANDOM.nextFloat() * Mth.TWO_PI;
                smoke.spin = jitter(0.06F);
                add(smoke);
            }
        }
        if (RANDOM.nextInt(2) == 0) {
            ember(from.x, from.y, from.z, back.x * 2 + jitter(0.06), 0.04 + jitter(0.04), back.z * 2 + jitter(0.06), 14 + RANDOM.nextInt(14));
        }
    }

    /**
     * A fireball of {@code size} bursts: a ball of flame that blooms out and rolls upward, tongues, embers,
     * then smoke. A grown one's blast is that much wider, fuller and longer.
     */
    private static void blast(Vec3 at, Vec3 motion, float size) {
        Vec3 dir = motion.lengthSqr() > 1.0E-6 ? motion.normalize() : Vec3.ZERO;
        float k = size;
        float more = k * Mth.sqrt(k);                           // how many more pieces: the blast fills its volume
        // the flash
        Spark flash = new Spark().at(at.x, at.y, at.z).cell(Flames.BITS, Flames.GLOW, false).size(4.5F * k, 6.5F * k).life(6)
                .tint(1.0F, 0.75F, 0.4F, 0.0F);
        flash.fadeIn = 0.0F;
        flash.fadeOut = 0.8F;
        add(flash);
        // the fireball itself
        for (int i = 0; i < Math.round(26 * more); i++) {
            Vec3 out = randomDirection().add(dir.scale(-0.35)).normalize();
            double speed = (0.12 + RANDOM.nextDouble() * 0.2) * k;
            Spark billow = new Spark().at(at.x + out.x * 0.2 * k, at.y + out.y * 0.2 * k, at.z + out.z * 0.2 * k)
                    .move(out.x * speed, out.y * speed * 0.7 + 0.04, out.z * speed)
                    .cell(Flames.BILLOW, 0, true).size((0.7F + RANDOM.nextFloat() * 0.4F) * k, (1.9F + RANDOM.nextFloat() * 0.9F) * k)
                    .life(Math.round((13 + RANDOM.nextInt(10)) * Mth.sqrt(k))).physics(0.8F, 0.012F);
            billow.roll = RANDOM.nextFloat() * Mth.TWO_PI;
            billow.spin = jitter(0.15F);
            billow.fadeIn = 0.0F;
            billow.fadeOut = 0.25F;
            add(billow);
        }
        // tongues licking up out of it
        for (int i = 0; i < Math.round(18 * more); i++) {
            Vec3 p = at.add(randomDirection().scale(0.7 * k * RANDOM.nextDouble()));
            add(tongue(p.x, p.y - 0.3 * k, p.z, (0.9F + RANDOM.nextFloat() * 0.8F) * k, 8 + RANDOM.nextInt(6) + Math.round(4 * (k - 1)))
                    .move(jitter(0.05), 0.05, jitter(0.05)));
        }
        // embers thrown out
        for (int i = 0; i < Math.round(34 * more); i++) {
            Vec3 out = randomDirection();
            double speed = (0.25 + RANDOM.nextDouble() * 0.35) * Mth.sqrt(k);
            ember(at.x, at.y, at.z, out.x * speed, out.y * speed + 0.15, out.z * speed, 18 + RANDOM.nextInt(24));
        }
        // the smoke left behind, rising
        float spread = 1.0F + 0.6F * (k - 1.0F);                // the smoke widens less than the fire
        for (int i = 0; i < Math.round(16 * k); i++) {
            Vec3 p = at.add(randomDirection().scale(0.9 * k * RANDOM.nextDouble()));
            Spark smoke = new Spark().at(p.x, p.y, p.z).move(jitter(0.05), 0.04 + RANDOM.nextDouble() * 0.04, jitter(0.05))
                    .cell(Flames.SMOKE, 0, true).size(1.0F * spread, (3.2F + RANDOM.nextFloat()) * spread).life(45 + RANDOM.nextInt(35))
                    .physics(0.93F, 0.002F).tint(1.0F, 1.0F, 1.0F, 0.85F);
            smoke.lit = true;
            smoke.delay = 6 + RANDOM.nextInt(8);
            smoke.roll = RANDOM.nextFloat() * Mth.TWO_PI;
            smoke.spin = jitter(0.04F);
            add(smoke);
        }
    }

    /** It went out in water: a hiss of steam (more, from a grown one). */
    private static void steam(Vec3 at, float size) {
        for (int i = 0; i < Math.round(14 * size * size); i++) {
            Spark steam = new Spark().at(at.x + jitter(0.3 * size), at.y + 0.1, at.z + jitter(0.3 * size))
                    .move(jitter(0.04), 0.06 + RANDOM.nextDouble() * 0.05, jitter(0.04))
                    .cell(Flames.STEAM, 0, true).size(0.5F * size, (2.0F + RANDOM.nextFloat()) * size).life(25 + RANDOM.nextInt(20)).physics(0.9F, 0.004F)
                    .tint(1.0F, 1.0F, 1.0F, 0.8F);
            steam.lit = true;
            steam.roll = RANDOM.nextFloat() * Mth.TWO_PI;
            steam.spin = jitter(0.05F);
            add(steam);
        }
    }

    /** It flew its whole range and burned itself out, wherever it was: the flame shrinks away into smoke. */
    private static void burnOut(Vec3 at, Vec3 motion, float size) {
        for (int i = 0; i < Math.round(8 * size); i++) {
            add(new Spark().at(at.x + jitter(0.15 * size), at.y + jitter(0.15 * size), at.z + jitter(0.15 * size))
                    .move(motion.x * 0.1 + jitter(0.03), 0.03, motion.z * 0.1 + jitter(0.03))
                    .cell(Flames.BILLOW, 0, true).size(0.45F * size, 0.15F * size).life(7 + RANDOM.nextInt(5)).physics(0.85F, 0.01F));
        }
        for (int i = 0; i < Math.round(6 * size); i++) {
            Spark smoke = new Spark().at(at.x + jitter(0.2 * size), at.y + jitter(0.2 * size), at.z + jitter(0.2 * size)).move(jitter(0.02), 0.03, jitter(0.02))
                    .cell(Flames.SMOKE, 0, true).size(0.4F * size, 1.4F * size).life(30 + RANDOM.nextInt(20)).physics(0.92F, 0.002F).tint(1.0F, 1.0F, 1.0F, 0.6F);
            smoke.lit = true;
            smoke.delay = 3;
            add(smoke);
        }
    }

    /** One tick of a burned body: flames wrapping it, then its end (ash cloud, or the last of it in the puddle). */
    private static void tickBody(Body body) {
        LivingEntity entity = body.entity;
        int time = entity.deathTime;
        float scale = Mth.clamp((entity.getBbWidth() + entity.getBbHeight()) / 2.6F, 0.35F, 2.5F);
        if (body.touched != null) {
            // a burning hand's touch: the flames catch where it touched and spread from there
            if (body.kind == Incineration.ASH) {
                spreadingFlames(body, time, scale, Incineration.ENGULF_TICKS);
            } else if (time < Incineration.SPREAD_TICKS + Incineration.MELT_START) {
                spreadingFlames(body, time, scale, Incineration.MELT_START + 2);   // an iron golem, before it runs
            }
        }
        if (body.kind == Incineration.ASH) {
            if (body.touched != null) {
                if (time >= Incineration.ENGULF_TICKS && RANDOM.nextFloat() < 0.5F) {   // where it touched has burned out
                    smoulder(body, scale);
                }
            } else if (time < Incineration.ENGULF_TICKS) {
                float strength = 1.0F - time / (float) Incineration.ENGULF_TICKS;
                int count = Math.round((5 + 9 * scale) * (0.35F + 0.65F * strength));
                for (int i = 0; i < count; i++) {
                    Vec3 p = body.point();
                    add(tongue(p.x, p.y, p.z, (0.35F + 0.4F * RANDOM.nextFloat()) * Mth.sqrt(scale) * (0.6F + 0.6F * strength), 6 + RANDOM.nextInt(5)));
                }
                if (RANDOM.nextFloat() < 0.6F * strength) {
                    Vec3 p = body.point();
                    add(new Spark().at(p.x, p.y, p.z).move(jitter(0.03), 0.06, jitter(0.03)).cell(Flames.BILLOW, 0, true)
                            .size(0.5F * scale, 1.0F * scale).life(9 + RANDOM.nextInt(5)).physics(0.85F, 0.01F));
                }
            } else if (RANDOM.nextFloat() < 0.5F) {               // the ash smoulders
                smoulder(body, scale);
            }
            if (RANDOM.nextFloat() < 0.5F) {
                Vec3 p = body.reached(time);
                ember(p.x, p.y, p.z, jitter(0.04), 0.05 + RANDOM.nextDouble() * 0.05, jitter(0.04), 10 + RANDOM.nextInt(15));
            }
            if (time >= Incineration.BURST_TICK && !body.gone) {
                body.gone = true;
                ashCloud(body, scale);
            }
        } else {
            meltTick(body, time, scale);
        }
    }

    /** A wisp of smoke off the ash. */
    private static void smoulder(Body body, float scale) {
        Vec3 p = body.point();
        Spark wisp = new Spark().at(p.x, p.y, p.z).move(jitter(0.01), 0.03, jitter(0.01)).cell(Flames.SMOKE, 0, true)
                .size(0.2F * scale, 0.9F * scale).life(20 + RANDOM.nextInt(15)).physics(0.92F, 0.002F).tint(1.0F, 1.0F, 1.0F, 0.5F);
        wisp.lit = true;
        add(wisp);
    }

    /**
     * Flames on a body a burning hand touched (piece 13): they catch where it touched and spread over the body,
     * each part then burning as a burst's flames burn (strong at first, dying down over {@code length} ticks).
     * Nothing flies at it: they rise where they are.
     */
    private static void spreadingFlames(Body body, int time, float scale, int length) {
        int tries = Math.round((5 + 9 * scale) * 1.5F);
        for (int i = 0; i < tries; i++) {
            Vec3 p = body.point();
            float since = time - body.delay(p);
            if (since < 0.0F || since >= length) {
                continue;
            }
            float strength = 1.0F - since / length;
            if (RANDOM.nextFloat() * 1.5F > 0.35F + 0.65F * strength) {
                continue;
            }
            add(tongue(p.x, p.y, p.z, (0.35F + 0.4F * RANDOM.nextFloat()) * Mth.sqrt(scale) * (0.6F + 0.6F * strength), 6 + RANDOM.nextInt(5)));
        }
        Vec3 at = body.entity.position().add(body.touched.x, body.touched.y, body.touched.z);
        if (time < 4) {                                        // where the hand touched it catches first, and most
            for (int i = 0; i < 3; i++) {
                add(tongue(at.x + jitter(0.12), at.y + jitter(0.12), at.z + jitter(0.12), (0.4F + 0.3F * RANDOM.nextFloat()) * Mth.sqrt(scale),
                        6 + RANDOM.nextInt(4)));
            }
        }
        float left = 1.0F - time / (float) (length + Incineration.SPREAD_TICKS);
        if (left > 0.0F && RANDOM.nextFloat() < 0.6F * left) {
            Vec3 p = body.reached(time);
            add(new Spark().at(p.x, p.y, p.z).move(jitter(0.03), 0.06, jitter(0.03)).cell(Flames.BILLOW, 0, true)
                    .size(0.5F * scale, 1.0F * scale).life(9 + RANDOM.nextInt(5)).physics(0.85F, 0.01F));
        }
    }

    /** The ash body bursts apart: a cloud of ash and flakes that sinks to the ground. */
    private static void ashCloud(Body body, float scale) {
        LivingEntity entity = body.entity;
        Vec3 centre = entity.getBoundingBox().getCenter();
        int puffs = Math.round(Mth.clamp(10 * scale * scale, 6, 46));
        for (int i = 0; i < puffs; i++) {
            Vec3 p = body.point();
            Vec3 out = p.subtract(centre).normalize().scale(0.03 + RANDOM.nextDouble() * 0.05);
            Spark ash = new Spark().at(p.x, p.y, p.z).move(out.x, out.y * 0.5 + 0.02, out.z).cell(Flames.ASH, 0, true)
                    .size((0.55F + RANDOM.nextFloat() * 0.35F) * Mth.sqrt(scale), (1.4F + RANDOM.nextFloat() * 0.6F) * Mth.sqrt(scale))
                    .life(45 + RANDOM.nextInt(35)).physics(0.9F, -0.0045F).tint(1.0F, 1.0F, 1.0F, 0.95F);
            ash.lit = true;
            ash.roll = RANDOM.nextFloat() * Mth.TWO_PI;
            ash.spin = jitter(0.03F);
            ash.fadeIn = 0.0F;
            ash.fadeOut = 0.5F;
            add(ash);
        }
        int flakes = Math.round(Mth.clamp(45 * scale * scale, 25, 170));
        for (int i = 0; i < flakes; i++) {
            Vec3 p = body.point();
            Vec3 out = p.subtract(centre).normalize().scale(0.04 + RANDOM.nextDouble() * 0.1);
            Spark flake = new Spark().at(p.x, p.y, p.z).move(out.x + jitter(0.03), out.y * 0.4 + 0.04 + RANDOM.nextDouble() * 0.04, out.z + jitter(0.03))
                    .cell(Flames.BITS, Flames.FLAKE + RANDOM.nextInt(Flames.FLAKES), false).size(0.07F + RANDOM.nextFloat() * 0.08F, 0.07F)
                    .life(60 + RANDOM.nextInt(60)).physics(0.93F, -0.009F);
            flake.lit = true;
            flake.settles = true;
            flake.flutter = 0.015F + RANDOM.nextFloat() * 0.02F;
            flake.roll = RANDOM.nextFloat() * Mth.TWO_PI;
            flake.spin = jitter(0.2F);
            flake.fadeIn = 0.0F;
            flake.fadeOut = 0.25F;
            add(flake);
        }
        for (int i = 0; i < 12; i++) {
            Vec3 p = body.point();
            ember(p.x, p.y, p.z, jitter(0.06), 0.03 + RANDOM.nextDouble() * 0.06, jitter(0.06), 12 + RANDOM.nextInt(16));
        }
    }

    /** An iron golem melting: glowing drips running down, little flames and steam where it runs. */
    private static void meltTick(Body body, int time, float scale) {
        LivingEntity entity = body.entity;
        float melt = meltProgress(time);
        double front = entity.getY() + entity.getBbHeight() * (1.0F - melt);
        if (time >= Incineration.MELT_START - 2 && body.puddle == null) {
            body.puddle = new Puddle(entity.getX(), ground(entity), entity.getZ(), entity.getBbWidth() * 0.95F + 0.35F);
            PUDDLES.add(body.puddle);
        }
        if (time < Incineration.MELT_END) {
            for (int i = 0; i < 3; i++) {
                Vec3 p = body.point();
                if (p.y < front - 0.2) {
                    continue;
                }
                Spark drop = new Spark().at(p.x, Math.min(p.y, front + 0.1), p.z).move(jitter(0.01), -0.05, jitter(0.01))
                        .cell(Flames.BITS, Flames.DROP, false).size(0.12F, 0.09F).life(10 + RANDOM.nextInt(8)).physics(0.96F, -0.03F)
                        .tint(1.0F, 1.0F, 1.0F, 0.6F);
                drop.settles = true;
                add(drop);
            }
            if (RANDOM.nextFloat() < 0.8F) {
                Vec3 p = body.point();
                add(tongue(p.x, Math.min(p.y, front), p.z, 0.3F + 0.3F * RANDOM.nextFloat(), 5 + RANDOM.nextInt(4)));
            }
            if (RANDOM.nextFloat() < 0.6F) {
                Vec3 p = body.point();
                Spark steam = new Spark().at(p.x, Math.min(p.y, front) + 0.1, p.z).move(jitter(0.02), 0.05, jitter(0.02))
                        .cell(Flames.STEAM, 0, true).size(0.3F, 1.3F).life(20 + RANDOM.nextInt(15)).physics(0.9F, 0.003F)
                        .tint(1.0F, 1.0F, 1.0F, 0.45F);
                steam.lit = true;
                add(steam);
            }
        } else {
            body.gone = true;
        }
    }

    /** 0 to 1: how far down an iron golem has melted at death tick {@code time}. */
    public static float meltProgress(float time) {
        return Mth.clamp((time - Incineration.MELT_START) / Incineration.MELT_TICKS, 0.0F, 1.0F);
    }

    private static double ground(Entity entity) {
        Vec3 from = entity.position().add(0.0, 0.5, 0.0);
        BlockHitResult hit = entity.level().clip(new ClipContext(from, from.add(0.0, -4.0, 0.0), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, entity));
        return hit.getType() == HitResult.Type.MISS ? entity.getY() : hit.getLocation().y;
    }

    /**
     * Ground a fireball charred (ability.Scorch) smoulders for a while: little flames dying down at
     * first, then embers and threads of smoke rising off the black.
     */
    // ================================================================== burning blocks (piece 14, BlockFlames)

    /** A tongue of flame rising from a burning block's face, its root at (x, y, z). */
    static void blockFlame(double x, double y, double z, float size) {
        add(tongue(x, y, z, size, 7 + RANDOM.nextInt(6)));
    }

    /** An ember drifting up off a burning block. */
    static void blockEmber(double x, double y, double z) {
        ember(x, y, z, jitter(0.03), 0.04 + RANDOM.nextDouble() * 0.05, jitter(0.03), 14 + RANDOM.nextInt(16));
    }

    /** Smoke rising off a burning or smouldering block, {@code dense} 0 to 1. */
    static void blockSmoke(double x, double y, double z, float dense) {
        Spark smoke = new Spark().at(x, y, z).move(jitter(0.01), 0.025 + RANDOM.nextDouble() * 0.02, jitter(0.01))
                .cell(Flames.SMOKE, 0, true).size(0.3F, 1.0F + RANDOM.nextFloat() * 0.6F).life(26 + RANDOM.nextInt(20))
                .physics(0.94F, 0.002F).tint(1.0F, 1.0F, 1.0F, 0.35F + 0.4F * dense);
        smoke.lit = true;
        smoke.roll = RANDOM.nextFloat() * Mth.TWO_PI;
        smoke.spin = jitter(0.05F);
        add(smoke);
    }

    /** A burned block crumbles: ash puffs and flakes from all of it that sink and settle, a few last embers. */
    static void blockAsh(AABB box) {
        float scale = (float) Mth.clamp(Math.cbrt(box.getXsize() * box.getYsize() * box.getZsize()), 0.35, 1.0);
        for (int i = 0; i < Math.round(4 * scale) + 1; i++) {
            Vec3 p = inside(box);
            Spark ash = new Spark().at(p.x, p.y, p.z).move(jitter(0.03), 0.01 + RANDOM.nextDouble() * 0.02, jitter(0.03))
                    .cell(Flames.ASH, 0, true).size((0.6F + RANDOM.nextFloat() * 0.3F) * scale, (1.3F + RANDOM.nextFloat() * 0.5F) * scale)
                    .life(40 + RANDOM.nextInt(30)).physics(0.9F, -0.004F).tint(1.0F, 1.0F, 1.0F, 0.9F);
            ash.lit = true;
            ash.roll = RANDOM.nextFloat() * Mth.TWO_PI;
            ash.spin = jitter(0.03F);
            ash.fadeIn = 0.0F;
            ash.fadeOut = 0.5F;
            add(ash);
        }
        for (int i = 0; i < Math.round(22 * scale) + 3; i++) {
            Vec3 p = inside(box);
            Spark flake = new Spark().at(p.x, p.y, p.z).move(jitter(0.04), 0.02 + RANDOM.nextDouble() * 0.04, jitter(0.04))
                    .cell(Flames.BITS, Flames.FLAKE + RANDOM.nextInt(Flames.FLAKES), false).size(0.07F + RANDOM.nextFloat() * 0.08F, 0.07F)
                    .life(60 + RANDOM.nextInt(60)).physics(0.93F, -0.009F);
            flake.lit = true;
            flake.settles = true;
            flake.flutter = 0.015F + RANDOM.nextFloat() * 0.02F;
            flake.roll = RANDOM.nextFloat() * Mth.TWO_PI;
            flake.spin = jitter(0.2F);
            flake.fadeIn = 0.0F;
            flake.fadeOut = 0.25F;
            add(flake);
        }
        for (int i = 0; i < 3; i++) {
            Vec3 p = inside(box);
            ember(p.x, p.y, p.z, jitter(0.05), 0.03 + RANDOM.nextDouble() * 0.05, jitter(0.05), 12 + RANDOM.nextInt(14));
        }
    }

    /** Something touching a burning block burned to ash in a puff (an item, a boat, a painting: FX_ASH). */
    private static void ashPuff(Vec3 at, float size) {
        double half = size * 0.5;
        blockAsh(new AABB(at.x - half, at.y - half, at.z - half, at.x + half, at.y + half, at.z + half));
        add(tongue(at.x, at.y - half, at.z, 0.5F * size + 0.2F, 7));
    }

    private static Vec3 inside(AABB box) {
        return new Vec3(box.minX + RANDOM.nextDouble() * box.getXsize(), box.minY + RANDOM.nextDouble() * box.getYsize(),
                box.minZ + RANDOM.nextDouble() * box.getZsize());
    }

    private static Spark tongue(double x, double y, double z, float size, int life) {
        Spark tongue = new Spark().at(x, y, z).move(jitter(0.01), 0.015, jitter(0.01)).cell(Flames.TONGUE, 0, true)
                .size(size, size * 1.15F).life(life).physics(0.85F, 0.004F);
        tongue.tongue = true;
        tongue.fadeIn = 0.0F;
        tongue.fadeOut = 0.15F;
        return tongue;
    }

    private static void ember(double x, double y, double z, double vx, double vy, double vz, int life) {
        Spark ember = new Spark().at(x, y, z).move(vx, vy, vz).cell(Flames.BITS, Flames.EMBER, false)
                .size(0.09F + RANDOM.nextFloat() * 0.05F, 0.03F).life(life).physics(0.95F, -0.012F).tint(1.0F, 1.0F, 1.0F, 0.0F);
        ember.flutter = 0.01F;
        ember.fadeIn = 0.0F;
        ember.fadeOut = 0.5F;
        add(ember);
    }

    private static void add(Spark spark) {
        if (SPARKS.size() < MAX_SPARKS) {
            SPARKS.add(spark);
        }
    }

    private static double jitter(double amount) {
        return (RANDOM.nextDouble() * 2.0 - 1.0) * amount;
    }

    private static float jitter(float amount) {
        return (RANDOM.nextFloat() * 2.0F - 1.0F) * amount;
    }

    private static Vec3 randomDirection() {
        double y = RANDOM.nextDouble() * 2.0 - 1.0;
        double a = RANDOM.nextDouble() * Math.PI * 2.0;
        double r = Math.sqrt(1.0 - y * y);
        return new Vec3(Math.cos(a) * r, y, Math.sin(a) * r);
    }

    // ================================================================== tick

    public static void tick(ClientLevel level) {
        tickCreeps();
        Iterator<Body> bodies = BODIES.values().iterator();
        while (bodies.hasNext()) {
            Body body = bodies.next();
            if (body.entity.isRemoved() && body.entity.level() != level) {
                bodies.remove();
                continue;
            }
            if (!body.entity.isRemoved()) {
                tickBody(body);
            } else {
                if (!body.gone && body.kind == Incineration.ASH) {     // removed before its burst came round here
                    body.gone = true;
                    ashCloud(body, Mth.clamp((body.entity.getBbWidth() + body.entity.getBbHeight()) / 2.6F, 0.35F, 2.5F));
                }
                bodies.remove();
            }
        }
        PUDDLES.removeIf(puddle -> ++puddle.age > Puddle.STAYS + Puddle.FADE + Incineration.MELT_TICKS);

        float sky = level.getSkyDarken(1.0F);
        Iterator<Spark> it = SPARKS.iterator();
        while (it.hasNext()) {
            Spark s = it.next();
            if (s.delay > 0) {
                s.delay--;
                continue;
            }
            s.xo = s.x;
            s.yo = s.y;
            s.zo = s.z;
            if (++s.age >= s.life) {
                it.remove();
                continue;
            }
            if (s.resting && s.settles && s.age % 4 == 0 && !solid(level, s.x, s.y - 0.05, s.z)) {
                s.resting = false;                             // what it lay on is gone (burned away): it falls on
            }
            if (!s.resting) {
                s.vy += s.lift;
                if (s.flutter > 0.0F) {
                    s.vx += (RANDOM.nextFloat() - 0.5F) * s.flutter;
                    s.vz += (RANDOM.nextFloat() - 0.5F) * s.flutter;
                }
                double nx = s.x + s.vx, ny = s.y + s.vy, nz = s.z + s.vz;
                if (s.settles && s.vy < 0.0 && solid(level, nx, ny, nz)) {
                    ny = Math.floor(ny) + 1.0 + 0.02;
                    if (!solid(level, nx, ny - 0.05, nz)) {
                        ny = s.y;
                    }
                    s.resting = true;
                    s.vx = s.vy = s.vz = 0.0;
                    s.spin = 0.0F;
                }
                s.x = nx;
                s.y = ny;
                s.z = nz;
                s.vx *= s.drag;
                s.vy *= s.drag;
                s.vz *= s.drag;
                s.roll += s.spin;
            }
            if (s.lit) {
                s.light = brightness(level, s.x, s.y, s.z, sky);
            }
        }
    }

    private static boolean solid(ClientLevel level, double x, double y, double z) {
        BlockPos pos = BlockPos.containing(x, y, z);
        return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    /** How bright the world's light is at a spot (0 to 1), the way the game lights a block. */
    static float brightness(ClientLevel level, double x, double y, double z, float sky) {
        int packed = LevelRenderer.getLightColor(level, BlockPos.containing(x, y, z));
        float block = LightTexture.block(packed) / 15.0F;
        float skyLight = LightTexture.sky(packed) / 15.0F * sky;
        float v = Math.max(block, skyLight);
        return 0.06F + 0.94F * (v / (4.0F - 3.0F * v));
    }

    // ================================================================== draw

    /** After the world's translucent pass: puddles, fireballs in flight, then every particle back to front. */
    public static void render(WorldRenderContext context) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        Camera camera = context.camera();
        Vec3 cam = camera.getPosition();
        float partial = context.tickDelta();
        Matrix4f pose = context.matrixStack().last().pose();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        if (!PUDDLES.isEmpty()) {
            drawPuddles(buffers, pose, cam, partial, level);
        }

        RenderType type = FireRender.fx(FireRender.SHEET);
        VertexConsumer out = buffers.getBuffer(type);
        Vector3f p = new Vector3f();
        Vector3f lean = new Vector3f();
        for (Entity entity : level.entitiesForRendering()) {
            if (entity instanceof LumenFireball ball && !ball.clientStopped) {
                Vec3 at = ball.drawPosition(partial);
                p.set((float) (at.x - cam.x), (float) (at.y - cam.y), (float) (at.z - cam.z));
                // it leaves the hand the size it was there, and swells as it flies
                float grow = Mth.clamp((ball.tickCount + partial) / 3.0F, 0.5F, 1.0F);
                // its flame rises, leaning back from the way it flies
                Vec3 motion = ball.getDeltaMovement();
                lean.set((float) motion.x, (float) motion.y, (float) motion.z);
                if (lean.lengthSquared() > 1.0E-6F) {
                    lean.normalize(-FLAME_LEAN);
                }
                lean.add(WORLD_UP).normalize();
                Flames.ball(out, pose, p, BALL_RADIUS * grow * ball.size(), ball.tickCount + partial + ball.getId() * 13, lean, 1.0F);
            }
        }

        // the burning blocks' blazes (piece 28), before the loose sparks that lick off them
        BlockFlames.render(out, pose, cam, partial, level.getGameTime());

        for (Spark s : SPARKS) {
            double dx = Mth.lerp(partial, s.xo, s.x) - cam.x;
            double dy = Mth.lerp(partial, s.yo, s.y) - cam.y;
            double dz = Mth.lerp(partial, s.zo, s.z) - cam.z;
            s.depth = dx * dx + dy * dy + dz * dz;
        }
        SPARKS.sort((a, b) -> Double.compare(b.depth, a.depth));
        for (Spark s : SPARKS) {
            if (s.delay > 0) {
                continue;
            }
            float t = Mth.clamp((s.age + partial) / s.life, 0.0F, 1.0F);
            float fade = s.fadeIn > 0.0F && t < s.fadeIn ? t / s.fadeIn : 1.0F;
            if (s.fadeOut > 0.0F && t > 1.0F - s.fadeOut) {
                fade *= (1.0F - t) / s.fadeOut;
            }
            if (fade <= 0.0F) {
                continue;
            }
            p.set((float) (Mth.lerp(partial, s.xo, s.x) - cam.x), (float) (Mth.lerp(partial, s.yo, s.y) - cam.y),
                    (float) (Mth.lerp(partial, s.zo, s.z) - cam.z));
            float size = Mth.lerp(1.0F - (1.0F - t) * (1.0F - t), s.size0, s.size1);
            float light = s.lit ? s.light : 1.0F;
            float r = s.r * fade * light, g = s.g * fade * light, b = s.b * fade * light, a = s.a * fade;
            if (s.tongue) {
                Flames.tongue(out, pose, p, WORLD_UP, size * 0.75F, size * 1.3F, t * 8.0F, r, g, b, a);
            } else if (s.staged) {
                Flames.staged(out, pose, p, WORLD_UP, s.roll, size, size, s.row, t * 8.0F, false, r, g, b, a);
            } else {
                Flames.sprite(out, pose, p, WORLD_UP, s.roll, size, s.col, s.row, r, g, b, a);
            }
        }
        buffers.endBatch(type);
    }

    private static void drawPuddles(MultiBufferSource.BufferSource buffers, Matrix4f pose, Vec3 cam, float partial, ClientLevel level) {
        float sky = level.getSkyDarken(partial);
        RenderType surfaceType = FireRender.fx(FireRender.PUDDLE);
        VertexConsumer surface = buffers.getBuffer(surfaceType);
        Vector3f c = new Vector3f();
        Vector3f side = new Vector3f();
        Vector3f across = new Vector3f();
        for (Puddle puddle : PUDDLES) {
            float age = puddle.age + partial;
            float spread = Mth.clamp(age / (Incineration.MELT_TICKS + 4.0F), 0.0F, 1.0F);
            float radius = puddle.radius * (0.25F + 0.75F * (1.0F - (1.0F - spread) * (1.0F - spread)));
            float fade = 1.0F - Mth.clamp((age - Incineration.MELT_TICKS - Puddle.STAYS) / Puddle.FADE, 0.0F, 1.0F);
            float cool = Mth.clamp((age - Puddle.GLOW_FROM) / Puddle.COOL_TICKS, 0.0F, 1.0F);
            float light = brightness(level, puddle.x, puddle.y + 0.1, puddle.z, sky);
            set(puddle, cam, radius, c, side, across);
            // hot iron is dark under its glow; cold iron is grey
            float r = Mth.lerp(cool, 0.30F, 0.58F) * light * fade;
            float g = Mth.lerp(cool, 0.10F, 0.58F) * light * fade;
            float b = Mth.lerp(cool, 0.06F, 0.62F) * light * fade;
            FireRender.quad(surface, pose, c, side, across, 0.0F, 0.0F, 1.0F, 1.0F, r, g, b, fade);
        }
        buffers.endBatch(surfaceType);

        RenderType glowType = FireRender.fx(FireRender.PUDDLE_GLOW);
        VertexConsumer glow = buffers.getBuffer(glowType);
        for (Puddle puddle : PUDDLES) {
            float age = puddle.age + partial;
            float spread = Mth.clamp(age / (Incineration.MELT_TICKS + 4.0F), 0.0F, 1.0F);
            float radius = puddle.radius * (0.25F + 0.75F * (1.0F - (1.0F - spread) * (1.0F - spread)));
            float cool = Mth.clamp((age - Puddle.GLOW_FROM) / Puddle.COOL_TICKS, 0.0F, 1.0F);
            float heat = (1.0F - cool) * (1.0F - cool) * Mth.clamp(age / 6.0F, 0.0F, 1.0F);
            if (heat <= 0.01F) {
                continue;
            }
            float flicker = 0.92F + 0.08F * Flames.wobble(age * 0.15F, puddle.turn);
            set(puddle, cam, radius, c, side, across);
            c.y += 0.004F;
            FireRender.quad(glow, pose, c, side, across, 0.0F, 0.0F, 1.0F, 1.0F, heat * flicker, heat * flicker, heat * flicker, 0.0F);
        }
        buffers.endBatch(glowType);
    }

    private static void set(Puddle puddle, Vec3 cam, float radius, Vector3f c, Vector3f side, Vector3f across) {
        c.set((float) (puddle.x - cam.x), (float) (puddle.y + 0.015 - cam.y), (float) (puddle.z - cam.z));
        float cos = Mth.cos(puddle.turn) * radius;
        float sin = Mth.sin(puddle.turn) * radius;
        side.set(cos, 0.0F, sin);
        across.set(-sin, 0.0F, cos);
    }
}
