package net.scarab.lorienlegacies.client.ice;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.ability.Freezing;
import net.scarab.lorienlegacies.ability.Incineration;
import net.scarab.lorienlegacies.client.body.HeldPose;
import net.scarab.lorienlegacies.client.fire.BodyFire;
import net.scarab.lorienlegacies.client.fire.FireRender;
import net.scarab.lorienlegacies.content.GlacenIcicle;
import net.scarab.lorienlegacies.network.Packets;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Glacen's ice in the world (Cryokinesis, piece 22), for everyone who sees it:
 * <ul>
 *   <li>the cold reaching out from a frost hand to what it touched, a stream of icy air;</li>
 *   <li>a mob encased: ice grows over it from where the hand touched, clear enough to see it inside, pale with cold,
 *   held in its pose (no streaks or glints over it: the user); struck, or dead of the cold, it cracks, then breaks
 *   up and falls away;</li>
 *   <li>a mob shattered: the block bursts into chunks of ice and frozen pieces of the mob in its own colours, which
 *   bounce, settle and melt away;</li>
 *   <li>a mob impaled: the ground cracks and frosts over, many jagged spears of ice burst up out of it, some through
 *   the mob, which is carried a little up the spike and tips; blood sprays and drips from the wound into pools, the
 *   tips that came through it bloodied (the rest of the ice clear); at the end the spears shatter and the body falls;</li>
 *   <li>icicles in flight, with a trail of cold air; where they shatter or pierce, chunks and powder (and blood).</li>
 * </ul>
 * Everything is drawn after the world, as Lumen's fire is (FireFx), with the frost textures (Frost).
 */
public final class IceFx {
    private static final RandomSource RANDOM = RandomSource.create();
    private static final Vector3f WORLD_UP = new Vector3f(0.0F, 1.0F, 0.0F);
    /** Where the light on ice comes from: the sky, a little to one side. */
    private static final Vector3f LIGHT = new Vector3f(0.3F, 1.0F, 0.2F).normalize();
    private static final int MAX_MOTES = 6000;
    private static final int MAX_CHUNKS = 900;

    private static final List<Mote> MOTES = new ArrayList<>();
    private static final List<Chunk> CHUNKS = new ArrayList<>();
    private static final List<Mark> MARKS = new ArrayList<>();
    private static final List<Reach> REACHES = new ArrayList<>();
    private static final Map<Integer, Encased> ENCASED = new HashMap<>();
    private static final List<Impale> IMPALES = new ArrayList<>();
    private static final Map<ResourceLocation, int[]> COLOURS = new HashMap<>();
    /** For each living entity being drawn now (they can nest), whether it was lifted onto its spike. */
    private static final java.util.ArrayDeque<Boolean> RENDERS = new java.util.ArrayDeque<>();

    /** Ticks the frost hand's cold takes to reach what it touched. */
    public static final int REACH_TICKS = 4;
    /** Ticks a spike that holds nothing stands before it shatters. */
    private static final int UNHELD_TICKS = 24;

    private IceFx() {
    }

    private static long now() {
        ClientLevel level = Minecraft.getInstance().level;
        return level == null ? 0 : level.getGameTime();
    }

    // ================================================================== things

    /** A particle: cold air, powder, a drop of blood. */
    static final class Mote {
        double x, y, z, xo, yo, zo, vx, vy, vz;
        float drag = 0.92F, gravity;
        float size0, size1, roll, spin;
        int age, life, delay;
        int row, col;
        float r = 1.0F, g = 1.0F, b = 1.0F, a = 1.0F;
        float fadeIn = 0.15F, fadeOut = 0.5F;
        /** Drawn stretched along its fall (a drip). */
        boolean stretched;
        /** Blood: where it lands it leaves a splash. */
        boolean bleeds;
        /** Darkened by the world's light (powder, blood), instead of carrying light of its own. */
        boolean lit;
        float light = 1.0F;
        double depth;

        Mote at(double px, double py, double pz) {
            x = xo = px;
            y = yo = py;
            z = zo = pz;
            return this;
        }

        Mote move(double mx, double my, double mz) {
            vx = mx;
            vy = my;
            vz = mz;
            return this;
        }

        Mote cell(int row, int col) {
            this.row = row;
            this.col = col;
            return this;
        }

        Mote size(float from, float to) {
            size0 = from;
            size1 = to;
            return this;
        }

        Mote life(int ticks) {
            life = Math.max(1, ticks);
            return this;
        }

        Mote tint(float r, float g, float b, float a) {
            this.r = r;
            this.g = g;
            this.b = b;
            this.a = a;
            return this;
        }
    }

    /** A chunk of ice, of frozen body or of the ground: it tumbles, bounces, comes to rest and melts away. */
    static final class Chunk {
        final Vector3f p = new Vector3f(), po = new Vector3f(), v = new Vector3f();
        final Vector3f half = new Vector3f();
        final Quaternionf turn = new Quaternionf(), turnO = new Quaternionf();
        final Vector3f spinAxis = new Vector3f();
        float spin;
        int age, life;
        int col;
        float r, g, b;
        boolean resting;
        float light = 1.0F;
        double depth;
    }

    /** Something on the ground: blood, frost, cracks. */
    static final class Mark {
        double x, y, z;
        float size, turn;
        int col;
        float r, g, b, a;
        int age, life, grow;
        boolean lit;
        float light = 1.0F;
    }

    /** The cold reaching from a frost hand to where it touched. */
    static final class Reach {
        final Vec3 from, to;
        int age;

        Reach(Vec3 from, Vec3 to) {
            this.from = from;
            this.to = to;
        }
    }

    /** A body in ice: its pose held, the ice grown from where it was touched. */
    static final class Encased extends HeldPose {
        final LivingEntity entity;
        final long start;
        final int ticks;
        final Vector3f from;
        final int seed;
        /** When its ice began to crack (struck, or the body in it died), and over how long; -1: not yet. */
        long crackStart = -1;
        int crackTicks;

        Encased(LivingEntity entity, int ticks, Vector3f from) {
            super(entity);
            this.entity = entity;
            this.start = now();
            this.ticks = ticks;
            this.from = from;
            this.seed = entity.getId() * 7919;
        }

        float time(float partial) {
            return now() - start + partial;
        }
    }

    /** One spike, as drawn: thrust up out of the ground {@code delay} ticks after the eruption began. */
    record Spike(Vector3f base, Vector3f tip, float radius, @Nullable Vector3f pierce, int delay, int seed, boolean main) {
        Vector3f axis() {
            return new Vector3f(tip).sub(base).normalize();
        }

        float length() {
            return tip.distance(base);
        }
    }

    /** Spikes burst through something; {@code held}: it died and hangs on them. */
    static final class Impale {
        @Nullable
        final LivingEntity entity;
        final HeldPose pose;
        final List<Spike> spikes = new ArrayList<>();
        final boolean held;
        final long start;
        long released = -1;
        float lift, tilt;
        final Vector3f tiltAxis = new Vector3f(1.0F, 0.0F, 0.0F);
        boolean struck;

        Impale(LivingEntity entity, boolean held) {
            this.entity = entity;
            this.pose = new HeldPose(entity);
            this.held = held;
            this.start = now();
        }

        float time(float partial) {
            return now() - start + partial;
        }
    }

    // ================================================================== from the server

    /**
     * Packets.Encase: in ice for {@code ticks} (grown from {@code from}, by player {@code by}'s hand); or its ice cracks
     * (struck, or the body in it died); or it breaks off (thawed, or a body frozen to death let go), or is broken free.
     */
    public static void encase(LivingEntity entity, int ticks, Vector3f from, int by) {
        if (ticks == Freezing.DIED || ticks == Freezing.STRUCK) {
            Encased e = ENCASED.get(entity.getId());
            if (e != null && e.entity == entity) {
                e.crackStart = now();
                e.crackTicks = ticks == Freezing.DIED ? Freezing.FROZEN_HOLD_TICKS : Freezing.STRIKE_TICKS;
            }
            if (ticks == Freezing.DIED && entity instanceof Incineration.Target target) {
                target.lorienlegacies$setIncineration(Freezing.FROZEN);   // dead in the ice: it does not fall over or flash red
            }
            return;
        }
        if (ticks > 0) {
            ENCASED.put(entity.getId(), new Encased(entity, ticks, from));
            Vec3 touch = entity.position().add(from.x, from.y, from.z);
            if (entity.level().getEntity(by) instanceof Player player) {
                REACHES.add(new Reach(BodyFire.handPosition(player, 1.0F), touch));
                HandFrost.touched(player);
            }
            return;
        }
        Encased gone = ENCASED.remove(entity.getId());
        if (gone != null) {
            breakIce(iceBox(entity), ticks < 0 ? 0.16F : 0.05F, ticks < 0);
        }
        if (Incineration.kind(entity) == Freezing.FROZEN && entity instanceof Incineration.Target target) {
            target.lorienlegacies$setIncineration(Freezing.FALLEN);
            entity.deathTime = 0;                               // the game's own death from here: it tips over (Freezing.tickDeath)
        }
    }

    /**
     * Packets.Shatter: an encased mob shatters with its ice, in chunks of ice and of it; or an impaled one's spikes
     * shatter and its body falls.
     */
    public static void shatter(LivingEntity entity) {
        for (Impale impale : IMPALES) {
            if (impale.entity == entity && impale.released < 0) {
                impale.released = now();
                if (entity instanceof Incineration.Target target) {
                    target.lorienlegacies$setIncineration(Freezing.FALLEN);
                }
                entity.deathTime = 0;                           // the game's own death from here: it tips over (Freezing.tickDeath)
                shatterSpikes(impale);
                return;
            }
        }
        ENCASED.remove(entity.getId());
        if (entity instanceof Incineration.Target target) {
            target.lorienlegacies$setIncineration(Freezing.SHATTERED);
        }
        AABB box = entity.getBoundingBox();
        breakIce(iceBox(entity), 0.22F, true);
        int[] colours = colours(entity);
        Vec3 centre = box.getCenter();
        float volume = (float) (box.getXsize() * box.getYsize() * box.getZsize());
        int pieces = Mth.clamp((int) (volume * 110), 20, 130);
        for (int i = 0; i < pieces; i++) {
            Vec3 at = inside(box);
            Vec3 out = at.subtract(centre).normalize().scale(0.12 + RANDOM.nextDouble() * 0.2).add(0.0, 0.1 + RANDOM.nextDouble() * 0.16, 0.0);
            int c = colours[RANDOM.nextInt(colours.length)];
            float size = (0.025F + RANDOM.nextFloat() * RANDOM.nextFloat() * 0.08F) * Mth.clamp((float) Math.cbrt(volume) * 1.2F, 0.6F, 1.8F);
            // frozen through: its colours, paled by the cold
            float r = ((c >> 16) & 255) / 255.0F, g = ((c >> 8) & 255) / 255.0F, b = (c & 255) / 255.0F;
            chunk(at, out, size, Frost.SOLID, Mth.lerp(0.2F, r, 0.75F), Mth.lerp(0.2F, g, 0.85F), Mth.lerp(0.2F, b, 1.0F), 60 + RANDOM.nextInt(40));
        }
        for (int i = 0; i < 12; i++) {
            Vec3 at = inside(box);
            powder(at, at.subtract(centre).normalize().scale(0.05), 0.5F + RANDOM.nextFloat() * 0.5F);
        }
    }

    /** Packets.Impale: spikes burst from the ground through {@code entity}. */
    public static void impale(LivingEntity entity, boolean held, List<Packets.Impale.Entry> entries) {
        if (ENCASED.remove(entity.getId()) != null) {
            breakIce(iceBox(entity), 0.05F, false);             // in ice: the spikes break it off, it does not shatter
        }
        if (held && entity instanceof Incineration.Target target) {
            target.lorienlegacies$setIncineration(Freezing.IMPALED);
        }
        Impale impale = new Impale(entity, held);
        int seed = entity.getId() * 1013;
        for (int i = 0; i < entries.size(); i++) {
            Packets.Impale.Entry e = entries.get(i);
            Vector3f base = vec(e.base()), tip = vec(e.tip());
            impale.spikes.add(new Spike(base, tip, e.radius(), vec(e.pierce()), i, seed + i * 17, true));
            spears(impale, entity, e, i, seed + 1000 + i * 101, entries.size());
            // the ground breaks where it comes up
            Vector3f ground = new Vector3f(base).add(0.0F, 0.17F, 0.0F);
            mark(ground, 1.2F + e.radius() * 3.0F, Frost.CRACK + RANDOM.nextInt(2), 0.0F, 0.0F, 0.0F, 1.0F, 400, 2, false);
            mark(ground, 1.8F + e.radius() * 4.0F, Frost.FROST + RANDOM.nextInt(2), 1.0F, 1.0F, 1.0F, 1.0F, 360, 4, false);
        }
        if (held && !impale.spikes.isEmpty()) {
            Spike first = impale.spikes.get(0);
            boolean many = entries.size() > 1;
            float h = entity.getBbHeight();
            Freezing.Part part = Freezing.Part.values()[Mth.clamp(entries.get(0).part(), 0, 2)];
            impale.lift = many ? 0.0F : h < 0.9F ? 0.45F : switch (part) {
                case HEAD -> 0.18F;
                case BODY -> 0.32F;
                case LEG -> 0.1F;
            };
            impale.tilt = many ? 0.0F : switch (part) {
                case HEAD -> 9.0F;
                case BODY -> 16.0F;
                case LEG -> 7.0F;
            };
            Vector3f axis = first.axis();
            impale.tiltAxis.set(axis).cross(WORLD_UP);
            if (impale.tiltAxis.lengthSquared() < 1.0E-4F) {
                impale.tiltAxis.set(1.0F, 0.0F, 0.0F);
            }
            impale.tiltAxis.normalize().negate();
        }
        IMPALES.add(impale);
        // the eruption: a burst of powder and pieces of the ground where each spike comes up
        BlockState ground = entity.level().getBlockState(BlockPos.containing(entries.get(0).base().x, entries.get(0).base().y, entries.get(0).base().z));
        int groundColour = ground.getMapColor(entity.level(), BlockPos.containing(entries.get(0).base())).col;
        for (Packets.Impale.Entry e : entries) {
            Vec3 foot = e.base().add(0.0, 0.2, 0.0);
            for (int i = 0; i < 10; i++) {
                powder(foot.add(jitter(0.3), 0.0, jitter(0.3)), new Vec3(jitter(0.12), 0.06 + RANDOM.nextDouble() * 0.12, jitter(0.12)),
                        0.5F + RANDOM.nextFloat() * 0.6F);
            }
            for (int i = 0; i < 9; i++) {
                float r = ((groundColour >> 16) & 255) / 255.0F, g = ((groundColour >> 8) & 255) / 255.0F, b = (groundColour & 255) / 255.0F;
                chunk(foot, new Vec3(jitter(0.2), 0.15 + RANDOM.nextDouble() * 0.2, jitter(0.2)), 0.03F + RANDOM.nextFloat() * 0.05F,
                        Frost.SOLID, r * 0.8F, g * 0.8F, b * 0.8F, 30 + RANDOM.nextInt(30));
                chunk(foot, new Vec3(jitter(0.25), 0.18 + RANDOM.nextDouble() * 0.22, jitter(0.25)), 0.03F + RANDOM.nextFloat() * 0.05F,
                        Frost.FACET, 1.0F, 1.0F, 1.0F, 30 + RANDOM.nextInt(30));
            }
        }
    }

    /** Packets.IceFx. */
    public static void fx(byte kind, Vec3 at, Vec3 motion, float size, int from) {
        ClientLevel level = Minecraft.getInstance().level;
        switch (kind) {
            case Packets.IceFx.FROST_BURST -> {
                if (level != null && level.getEntity(from) instanceof Player player) {
                    REACHES.add(new Reach(BodyFire.handPosition(player, 1.0F), at));
                }
                for (int i = 0; i < 18; i++) {
                    Vec3 dir = randomDirection().scale(0.08 + RANDOM.nextDouble() * 0.1);
                    mist(at, dir, 0.4F + 0.4F * RANDOM.nextFloat() * size, 16 + RANDOM.nextInt(10));
                }
                for (int i = 0; i < 6; i++) {
                    powder(at.add(randomDirection().scale(0.3 * size)), randomDirection().scale(0.03), 0.4F);
                }
            }
            case Packets.IceFx.ICICLE_PIERCE -> {
                Vec3 on = motion.lengthSqr() > 1.0E-6 ? motion.normalize() : new Vec3(0.0, 0.0, 1.0);
                for (int i = 0; i < 9; i++) {
                    chunk(at, on.scale(0.08 + RANDOM.nextDouble() * 0.1).add(jitter(0.1), 0.05 + RANDOM.nextDouble() * 0.1, jitter(0.1)),
                            0.02F + RANDOM.nextFloat() * 0.035F, Frost.FACET, 1.0F, 1.0F, 1.0F, 26 + RANDOM.nextInt(20));
                }
                for (int i = 0; i < 6; i++) {
                    blood(at, on.scale(0.06 + RANDOM.nextDouble() * 0.08).add(jitter(0.07), 0.04 + RANDOM.nextDouble() * 0.08, jitter(0.07)), 0.06F);
                }
                for (int i = 0; i < 4; i++) {
                    mist(at, on.scale(0.04).add(jitter(0.03), 0.0, jitter(0.03)), 0.3F, 12);
                }
            }
            default -> {                                        // an icicle shattering on a block, or breaking up in the air
                Vec3 back = motion.lengthSqr() > 1.0E-6 ? motion.normalize().scale(-1.0) : new Vec3(0.0, 1.0, 0.0);
                for (int i = 0; i < 14; i++) {
                    chunk(at, back.scale(0.05 + RANDOM.nextDouble() * 0.1).add(jitter(0.14), 0.06 + RANDOM.nextDouble() * 0.12, jitter(0.14)),
                            0.015F + RANDOM.nextFloat() * 0.04F, Frost.FACET, 1.0F, 1.0F, 1.0F, 30 + RANDOM.nextInt(25));
                }
                for (int i = 0; i < 4; i++) {
                    powder(at, back.scale(0.03).add(jitter(0.04), 0.02, jitter(0.04)), 0.35F);
                }
            }
        }
    }

    /** Every client tick of an icicle in flight: a thin trail of cold air behind it. */
    public static void trail(GlacenIcicle icicle) {
        Vec3 at = icicle.drawPosition(0.0F);
        Vec3 motion = icicle.getDeltaMovement();
        for (int i = 0; i < 2; i++) {
            Vec3 p = at.subtract(motion.scale(RANDOM.nextDouble() * 0.6));
            Mote m = new Mote().at(p.x + jitter(0.03), p.y + jitter(0.03), p.z + jitter(0.03)).move(jitter(0.01), -0.004, jitter(0.01))
                    .cell(Frost.MIST, RANDOM.nextInt(8)).size(0.12F, 0.42F).life(10 + RANDOM.nextInt(6)).tint(0.8F, 0.8F, 0.8F, 0.6F);
            m.roll = RANDOM.nextFloat() * Mth.TWO_PI;
            m.spin = jitter(0.06F);
            add(m);
        }
    }

    public static void clear() {
        MOTES.clear();
        CHUNKS.clear();
        MARKS.clear();
        REACHES.clear();
        ENCASED.clear();
        IMPALES.clear();
    }

    // ================================================================== for the renderer (LivingEntityRendererMixin)

    /** It shattered: nothing of it is drawn. */
    public static boolean hidden(LivingEntity entity) {
        return Incineration.kind(entity) == Freezing.SHATTERED;
    }

    /** The pose it is held in: encased, or hanging on a spike. */
    @Nullable
    public static HeldPose pose(LivingEntity entity) {
        Encased encased = ENCASED.get(entity.getId());
        if (encased != null && encased.entity == entity) {
            return encased;
        }
        for (Impale impale : IMPALES) {
            if (impale.entity == entity && impale.held && impale.released < 0) {
                return impale.pose;
            }
        }
        return null;
    }

    /** How pale with cold it is drawn (0 to 1): frozen as the ice reaches over it. */
    public static float cold(LivingEntity entity) {
        Encased encased = ENCASED.get(entity.getId());
        if (encased == null || encased.entity != entity) {
            return 0.0F;
        }
        return Mth.clamp(encased.time(0.0F) / Freezing.SPREAD_TICKS, 0.0F, 1.0F);
    }

    /**
     * An impaled body is carried up the spike and tipped about where it goes through ({@code poseStack} at the body's
     * feet, the world's axes); every render that begins here ends in {@link #endRender}, which takes the pose back off.
     */
    public static void beginRender(LivingEntity entity, float partial, PoseStack poseStack) {
        boolean pushed = lift(entity, partial, poseStack);
        RENDERS.push(pushed);
    }

    public static void endRender(PoseStack poseStack) {
        if (!RENDERS.isEmpty() && RENDERS.pop()) {
            poseStack.popPose();
        }
    }

    private static boolean lift(LivingEntity entity, float partial, PoseStack poseStack) {
        for (Impale impale : IMPALES) {
            if (impale.entity != entity || !impale.held || impale.spikes.isEmpty()) {
                continue;
            }
            Spike first = impale.spikes.get(0);
            float t = impale.time(partial);
            float carried = Frost.smooth(Freezing.ERUPT_TICKS - 1.0F, Freezing.ERUPT_TICKS + 3.0F, t);
            if (impale.released >= 0) {
                carried *= 1.0F - Frost.smooth(0.0F, 4.0F, now() - impale.released + partial);
            }
            if (carried <= 0.0F || first.pierce() == null) {
                return false;
            }
            Vector3f axis = first.axis();
            Vec3 feet = entity.getPosition(partial);
            Vector3f at = new Vector3f((float) (first.pierce().x - feet.x), (float) (first.pierce().y - feet.y), (float) (first.pierce().z - feet.z));
            poseStack.pushPose();
            poseStack.translate(axis.x * impale.lift * carried, axis.y * impale.lift * carried, axis.z * impale.lift * carried);
            poseStack.translate(at.x, at.y, at.z);
            poseStack.mulPose(new Quaternionf().rotateAxis(impale.tilt * carried * Mth.DEG_TO_RAD, impale.tiltAxis));
            poseStack.translate(-at.x, -at.y, -at.z);
            return true;
        }
        return false;
    }

    // ================================================================== every tick

    public static void tick(ClientLevel level) {
        long now = level.getGameTime();
        tickReaches();
        Iterator<Encased> encased = ENCASED.values().iterator();
        while (encased.hasNext()) {
            Encased e = encased.next();
            if (e.entity.isRemoved() || e.entity.level() != level) {
                encased.remove();
                continue;
            }
            float t = e.time(0.0F);
            AABB box = iceBox(e.entity);
            if (t <= Freezing.SPREAD_TICKS + 1) {
                // the ice spreading: cold air boiling off where it reaches
                for (int i = 0; i < 4; i++) {
                    Vec3 p = onBox(box);
                    mist(p, new Vec3(jitter(0.02), 0.01, jitter(0.02)), 0.3F + RANDOM.nextFloat() * 0.3F, 12 + RANDOM.nextInt(8));
                }
            }
        }

        Iterator<Impale> impales = IMPALES.iterator();
        while (impales.hasNext()) {
            Impale impale = impales.next();
            float t = impale.time(0.0F);
            if (!impale.struck && t >= Freezing.ERUPT_TICKS - 1) {
                impale.struck = true;
                struck(impale);
            }
            if (impale.held && impale.entity != null && impale.released < 0 && impale.struck && RANDOM.nextFloat() < 0.45F) {
                drip(impale);
            }
            if (!impale.held && impale.released < 0 && t >= UNHELD_TICKS) {
                impale.released = now;
                shatterSpikes(impale);
            }
            boolean gone = impale.released >= 0 && now - impale.released > 6;
            if (gone || (impale.entity != null && impale.entity.level() != level && impale.released >= 0)) {
                impales.remove();
            } else if (impale.held && impale.released < 0 && impale.entity != null && impale.entity.isRemoved()) {
                impale.released = now;                          // removed before the server let go of it
                shatterSpikes(impale);
            }
        }

        MARKS.removeIf(mark -> ++mark.age >= mark.life);
        float sky = level.getSkyDarken(1.0F);
        for (Mark mark : MARKS) {
            if (mark.lit && mark.age % 10 == 0) {
                mark.light = brightness(level, mark.x, mark.y + 0.1, mark.z, sky);
            }
        }

        Iterator<Chunk> chunks = CHUNKS.iterator();
        while (chunks.hasNext()) {
            Chunk c = chunks.next();
            c.po.set(c.p);
            c.turnO.set(c.turn);
            if (++c.age >= c.life) {
                chunks.remove();
                continue;
            }
            if (!c.resting) {
                c.v.y -= 0.04F;
                float nx = c.p.x + c.v.x, ny = c.p.y + c.v.y, nz = c.p.z + c.v.z;
                if (solid(level, nx, ny - c.half.y, nz)) {
                    if (Math.abs(c.v.y) < 0.08F) {
                        c.resting = true;
                        ny = (float) Math.floor(ny - c.half.y) + 1.0F + c.half.y * 0.6F;
                        if (solid(level, nx, ny, nz)) {
                            ny = c.p.y;
                        }
                        c.v.set(0.0F);
                    } else {
                        c.v.y = -c.v.y * 0.35F;
                        c.v.x *= 0.6F;
                        c.v.z *= 0.6F;
                        c.spin *= 0.6F;
                        ny = c.p.y;
                    }
                }
                c.p.set(nx, ny, nz);
                c.v.mul(0.98F);
                c.turn.rotateAxis(c.spin, c.spinAxis);
            }
            if (c.age % 5 == 0) {
                c.light = c.col == Frost.SOLID ? brightness(level, c.p.x, c.p.y, c.p.z, sky) : 1.0F;
            }
        }

        Iterator<Mote> it = MOTES.iterator();
        while (it.hasNext()) {
            Mote m = it.next();
            if (m.delay > 0) {
                m.delay--;
                continue;
            }
            m.xo = m.x;
            m.yo = m.y;
            m.zo = m.z;
            if (++m.age >= m.life) {
                it.remove();
                continue;
            }
            m.vy -= m.gravity;
            double nx = m.x + m.vx, ny = m.y + m.vy, nz = m.z + m.vz;
            if (m.bleeds && m.vy < 0.0 && solid(level, nx, ny, nz)) {
                double top = Math.floor(ny) + 1.0;
                splat(new Vector3f((float) nx, (float) top + 0.012F, (float) nz), m.size0 * 2.6F);
                it.remove();
                continue;
            }
            m.x = nx;
            m.y = ny;
            m.z = nz;
            m.vx *= m.drag;
            m.vy *= m.drag;
            m.vz *= m.drag;
            m.roll += m.spin;
            if (m.lit && m.age % 4 == 1) {
                m.light = brightness(level, m.x, m.y, m.z, sky);
            }
        }
    }

    private static void tickReaches() {
        Iterator<Reach> reaches = REACHES.iterator();
        while (reaches.hasNext()) {
            Reach reach = reaches.next();
            float front = (reach.age + 1) / (float) REACH_TICKS;
            float behind = reach.age / (float) REACH_TICKS;
            double length = reach.from.distanceTo(reach.to);
            int count = 3 + (int) Math.ceil(length * 5.0);
            Vec3 along = reach.to.subtract(reach.from).normalize();
            for (int i = 0; i < count; i++) {
                float k = RANDOM.nextFloat() < 0.65F ? Mth.lerp(RANDOM.nextFloat(), behind, front) : RANDOM.nextFloat() * front;
                Vec3 p = reach.from.lerp(reach.to, k);
                mist(p.add(jitter(0.05), jitter(0.05), jitter(0.05)), along.scale(0.03).add(jitter(0.01), -0.004, jitter(0.01)),
                        (0.18F + 0.18F * RANDOM.nextFloat()) * (0.8F + 0.5F * k), 8 + RANDOM.nextInt(6));
            }
            Vec3 head = reach.from.lerp(reach.to, front);
            mist(head, along.scale(0.05), 0.5F, 6);
            if (++reach.age >= REACH_TICKS) {
                for (int i = 0; i < 10; i++) {
                    mist(reach.to, randomDirection().scale(0.04 + RANDOM.nextDouble() * 0.05), 0.35F + 0.3F * RANDOM.nextFloat(), 12 + RANDOM.nextInt(8));
                }
                reaches.remove();
            }
        }
    }

    /**
     * The many spears that burst up with each spike (the user: "many, of different sizes and shapes and jagged", the
     * damage the same): a few more through the body from round its foot, coming out of it at angles, and many round
     * it, leaning out, long and short, thick and thin, a moment behind it. Only the drawing has them: the spike the
     * server sent is the one that kills.
     */
    private static void spears(Impale impale, LivingEntity entity, Packets.Impale.Entry e, int index, int seed, int spikes) {
        if (!(entity.level() instanceof ClientLevel level)) {
            return;
        }
        Vector3f base = vec(e.base()), tip = vec(e.tip()), pierce = vec(e.pierce());
        Vector3f axis = new Vector3f(tip).sub(base).normalize();
        float w = entity.getBbWidth(), h = entity.getBbHeight();
        int through = spikes > 1 ? 1 : 2 + RANDOM.nextInt(2);
        for (int k = 0; k < through; k++) {
            float a = RANDOM.nextFloat() * Mth.TWO_PI;
            float d = 0.25F + 0.4F * RANDOM.nextFloat() + w * 0.3F;
            Vector3f foot = new Vector3f(base).add(Mth.cos(a) * d, 0.0F, Mth.sin(a) * d);
            if (!grounded(level, foot)) {
                continue;
            }
            Vector3f at = new Vector3f(pierce).add(jitter(0.3F * w), (RANDOM.nextFloat() - 0.4F) * 0.35F * h, jitter(0.3F * w));
            Vector3f dir = new Vector3f(at).sub(foot).normalize();
            float length = at.distance(foot) + 0.3F + 0.45F * RANDOM.nextFloat() + 0.2F * w;
            impale.spikes.add(new Spike(foot, new Vector3f(foot).fma(length, dir), e.radius() * (0.45F + 0.3F * RANDOM.nextFloat()), at,
                    index + 1 + RANDOM.nextInt(2), seed + k * 13, false));
        }
        int round = (spikes > 1 ? 5 : 9) + RANDOM.nextInt(5);
        float reach = Math.min(1.6F, 0.5F + e.radius() * 3.0F);
        for (int k = 0; k < round; k++) {
            float a = Mth.TWO_PI * (k + 0.7F * RANDOM.nextFloat()) / round;
            float d = e.radius() * 1.3F + RANDOM.nextFloat() * (0.5F + 0.4F * w);
            Vector3f foot = new Vector3f(base).add(Mth.cos(a) * d, 0.0F, Mth.sin(a) * d);
            if (!grounded(level, foot)) {
                continue;
            }
            float out = 0.15F + 0.85F * RANDOM.nextFloat();
            Vector3f dir = new Vector3f(Mth.cos(a) * out, 1.0F, Mth.sin(a) * out).add(axis.x * 0.25F, 0.0F, axis.z * 0.25F).normalize();
            boolean tall = RANDOM.nextFloat() < 0.4F;
            float length = reach * (tall ? 0.65F + 0.55F * RANDOM.nextFloat() : 0.18F + 0.4F * RANDOM.nextFloat())
                    * (1.15F - 0.35F * d / (0.9F + w)) + 0.15F;
            float radius = e.radius() * (0.28F + 0.45F * RANDOM.nextFloat()) * (tall ? 1.15F : 0.85F);
            impale.spikes.add(new Spike(foot, new Vector3f(foot).fma(length, dir), radius, null, index + RANDOM.nextInt(4), seed + 500 + k * 7, false));
        }
    }

    /** Whether there is ground at a spear's foot (its foot is sunk a little into it). */
    private static boolean grounded(ClientLevel level, Vector3f foot) {
        return solid(level, foot.x, foot.y + 0.05, foot.z);
    }

    /** The spike reaches the body: blood bursts out where it goes in and where it comes out, and drips. */
    private static void struck(Impale impale) {
        if (impale.entity == null) {
            return;
        }
        AABB box = impale.entity.getBoundingBox();
        for (Spike spike : impale.spikes) {
            if (!spike.main() || spike.pierce() == null) {
                continue;
            }
            Vec3 entry = new Vec3(spike.pierce().x, spike.pierce().y, spike.pierce().z);
            Vec3 tip = new Vec3(spike.tip().x, spike.tip().y, spike.tip().z);
            Vector3f axisF = spike.axis();
            Vec3 axis = new Vec3(axisF.x, axisF.y, axisF.z);
            Optional<Vec3> out = box.clip(tip, entry);
            Vec3 exit = out.orElse(tip);
            for (int i = 0; i < 22; i++) {
                Vec3 v = axis.scale(0.1 + RANDOM.nextDouble() * 0.18).add(jitter(0.12), 0.04 + RANDOM.nextDouble() * 0.1, jitter(0.12));
                blood(exit.add(jitter(0.05), jitter(0.05), jitter(0.05)), v, 0.05F + RANDOM.nextFloat() * 0.05F);
            }
            Vec3 below = entry.subtract(axis.scale(Math.min(0.4, box.getYsize() * 0.3)));
            for (int i = 0; i < 10; i++) {
                blood(below, new Vec3(jitter(0.08), 0.02 + RANDOM.nextDouble() * 0.06, jitter(0.08)), 0.05F + RANDOM.nextFloat() * 0.04F);
            }
            Vec3 ground = new Vec3(spike.base().x, spike.base().y + 0.17, spike.base().z);
            splat(new Vector3f((float) ground.x, (float) ground.y + 0.01F, (float) ground.z).add(jitter(0.2F), 0.0F, jitter(0.2F)), 0.7F);
        }
    }

    /** Blood dripping from the wound of a body hanging on a spike. */
    private static void drip(Impale impale) {
        List<Spike> mains = impale.spikes.stream().filter(s -> s.main() && s.pierce() != null).toList();
        if (mains.isEmpty()) {
            return;
        }
        Spike spike = mains.get(RANDOM.nextInt(mains.size()));
        Vector3f axis = spike.axis();
        float along = -RANDOM.nextFloat() * 0.5F;
        Vector3f p = new Vector3f(spike.pierce()).fma(along, axis).add(jitter(0.12F), 0.0F, jitter(0.12F));
        Mote m = blood(new Vec3(p.x, p.y, p.z), new Vec3(jitter(0.005), -0.01, jitter(0.005)), 0.035F + RANDOM.nextFloat() * 0.025F);
        m.stretched = true;
        m.col = Frost.DRIP;
    }

    /** The spikes shatter: chunks of ice fall from all along them. */
    private static void shatterSpikes(Impale impale) {
        for (Spike spike : impale.spikes) {
            float length = spike.length();
            int pieces = Math.max(3, (int) (length * spike.radius() * 60));
            for (int i = 0; i < Math.min(pieces, 26); i++) {
                Vector3f p = new Vector3f(spike.base()).lerp(spike.tip(), 0.15F + 0.85F * RANDOM.nextFloat());
                float size = spike.radius() * (0.35F + 0.4F * RANDOM.nextFloat());
                chunk(new Vec3(p.x, p.y, p.z), new Vec3(jitter(0.12), 0.05 + RANDOM.nextDouble() * 0.1, jitter(0.12)), Math.min(size, 0.16F),
                        Frost.FACET, 1.0F, 1.0F, 1.0F, 40 + RANDOM.nextInt(30));
            }
            Vector3f mid = new Vector3f(spike.base()).lerp(spike.tip(), 0.5F);
            powder(new Vec3(mid.x, mid.y, mid.z), new Vec3(0.0, 0.02, 0.0), 0.6F);
        }
    }

    /** The ice {@code ice} breaks off: chunks from its whole surface fall ({@code burst}: thrown outwards). */
    private static void breakIce(AABB ice, float speed, boolean burst) {
        Vec3 centre = ice.getCenter();
        double area = ice.getXsize() * ice.getZsize() * 2 + (ice.getXsize() + ice.getZsize()) * 2 * ice.getYsize();
        int pieces = Mth.clamp((int) (area * 9), 12, 70);
        for (int i = 0; i < pieces; i++) {
            Vec3 p = onBox(ice);
            Vec3 out = p.subtract(centre).normalize().scale(speed * (0.4 + 0.8 * RANDOM.nextDouble())).add(0.0, burst ? 0.12 : 0.02, 0.0);
            chunk(p, out, 0.04F + RANDOM.nextFloat() * (burst ? 0.1F : 0.08F), Frost.FACET, 1.0F, 1.0F, 1.0F, 45 + RANDOM.nextInt(40));
        }
        for (int i = 0; i < 8; i++) {
            powder(onBox(ice), new Vec3(jitter(0.03), 0.01, jitter(0.03)), 0.45F);
        }
    }

    // ================================================================== makers

    private static void add(Mote mote) {
        if (MOTES.size() < MAX_MOTES) {
            MOTES.add(mote);
        }
    }

    private static void mist(Vec3 at, Vec3 v, float size, int life) {
        Mote m = new Mote().at(at.x, at.y, at.z).move(v.x, v.y, v.z).cell(Frost.MIST, RANDOM.nextInt(8)).size(size * 0.6F, size * 1.3F).life(life)
                .tint(0.85F, 0.85F, 0.85F, 0.75F);
        m.roll = RANDOM.nextFloat() * Mth.TWO_PI;
        m.spin = jitter(0.05F);
        m.gravity = 0.0008F;                                   // cold air sinks
        m.drag = 0.9F;
        add(m);
    }

    private static void powder(Vec3 at, Vec3 v, float size) {
        Mote m = new Mote().at(at.x, at.y, at.z).move(v.x, v.y, v.z).cell(Frost.BITS, Frost.POWDER).size(size * 0.5F, size).life(14 + RANDOM.nextInt(10))
                .tint(1.0F, 1.0F, 1.0F, 0.85F);
        m.gravity = 0.003F;
        m.drag = 0.88F;
        m.lit = true;
        m.roll = RANDOM.nextFloat() * Mth.TWO_PI;
        add(m);
    }

    private static Mote blood(Vec3 at, Vec3 v, float size) {
        Mote m = new Mote().at(at.x, at.y, at.z).move(v.x, v.y, v.z).cell(Frost.BITS, Frost.DROP).size(size, size).life(60).tint(1.0F, 1.0F, 1.0F, 1.0F);
        m.gravity = 0.035F;
        m.drag = 0.98F;
        m.bleeds = true;
        m.lit = true;
        m.fadeIn = 0.0F;
        m.fadeOut = 0.1F;
        add(m);
        return m;
    }

    private static void chunk(Vec3 at, Vec3 v, float size, int col, float r, float g, float b, int life) {
        if (CHUNKS.size() >= MAX_CHUNKS) {
            return;
        }
        Chunk c = new Chunk();
        c.p.set((float) at.x, (float) at.y, (float) at.z);
        c.po.set(c.p);
        c.v.set((float) v.x, (float) v.y, (float) v.z);
        c.half.set(size * (0.5F + 0.6F * RANDOM.nextFloat()), size * (0.4F + 0.5F * RANDOM.nextFloat()), size * (0.5F + 0.6F * RANDOM.nextFloat()));
        c.turn.rotateXYZ(RANDOM.nextFloat() * 6.3F, RANDOM.nextFloat() * 6.3F, RANDOM.nextFloat() * 6.3F);
        c.turnO.set(c.turn);
        c.spinAxis.set(jitter(1.0F), jitter(1.0F), jitter(1.0F)).normalize();
        c.spin = 0.1F + RANDOM.nextFloat() * 0.35F;
        c.col = col;
        c.r = r;
        c.g = g;
        c.b = b;
        c.life = life;
        CHUNKS.add(c);
    }

    private static void mark(Vector3f at, float size, int col, float r, float g, float b, float a, int life, int grow, boolean lit) {
        Mark mark = new Mark();
        mark.x = at.x;
        mark.y = at.y;
        mark.z = at.z;
        mark.size = size;
        mark.turn = RANDOM.nextFloat() * Mth.TWO_PI;
        mark.col = col;
        mark.r = r;
        mark.g = g;
        mark.b = b;
        mark.a = a;
        mark.life = life;
        mark.grow = grow;
        mark.lit = lit;
        MARKS.add(mark);
    }

    /** A splash of blood on the ground. */
    private static void splat(Vector3f at, float size) {
        mark(at, Math.max(0.12F, size), Frost.SPLAT + RANDOM.nextInt(4), 1.0F, 1.0F, 1.0F, 1.0F, 600, 2, true);
    }

    private static double jitter(double amount) {
        return (RANDOM.nextDouble() - 0.5) * 2.0 * amount;
    }

    private static float jitter(float amount) {
        return (RANDOM.nextFloat() - 0.5F) * 2.0F * amount;
    }

    private static Vec3 randomDirection() {
        double y = RANDOM.nextDouble() * 2.0 - 1.0;
        double a = RANDOM.nextDouble() * Math.PI * 2.0;
        double r = Math.sqrt(1.0 - y * y);
        return new Vec3(r * Math.cos(a), y, r * Math.sin(a));
    }

    private static Vec3 inside(AABB box) {
        return new Vec3(Mth.lerp(RANDOM.nextDouble(), box.minX, box.maxX), Mth.lerp(RANDOM.nextDouble(), box.minY, box.maxY),
                Mth.lerp(RANDOM.nextDouble(), box.minZ, box.maxZ));
    }

    /** A point on the surface of {@code box}. */
    private static Vec3 onBox(AABB box) {
        Vec3 p = inside(box);
        int face = RANDOM.nextInt(6);
        return switch (face) {
            case 0 -> new Vec3(box.minX, p.y, p.z);
            case 1 -> new Vec3(box.maxX, p.y, p.z);
            case 2 -> new Vec3(p.x, box.maxY, p.z);
            case 3 -> new Vec3(p.x, p.y, box.minZ);
            case 4 -> new Vec3(p.x, p.y, box.maxZ);
            default -> new Vec3(p.x, box.minY + 0.05, p.z);
        };
    }

    /** The block of ice round a body's box: a little wider and higher, sitting on its feet. */
    static AABB iceBox(LivingEntity entity) {
        return iceBox(entity.getBoundingBox(), entity.yBodyRot);
    }

    /**
     * The block of ice round a body's box, its body turned {@code yaw}: a little bigger all round, and further out on
     * the side it faces, where the model reaches out past its box (a pig's head and snout, a zombie's arms).
     */
    static AABB iceBox(AABB body, float yaw) {
        double side = 0.12 + body.getXsize() * 0.08;
        double reach = 0.16 + body.getXsize() * 0.25;
        double fx = -Mth.sin(yaw * Mth.DEG_TO_RAD) * reach, fz = Mth.cos(yaw * Mth.DEG_TO_RAD) * reach;
        return new AABB(body.minX - side + Math.min(0.0, fx), body.minY - 0.02, body.minZ - side + Math.min(0.0, fz),
                body.maxX + side + Math.max(0.0, fx), body.maxY + 0.12, body.maxZ + side + Math.max(0.0, fz));
    }

    private static Vector3f vec(Vec3 v) {
        return new Vector3f((float) v.x, (float) v.y, (float) v.z);
    }

    private static boolean solid(ClientLevel level, double x, double y, double z) {
        BlockPos pos = BlockPos.containing(x, y, z);
        return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    static float brightness(ClientLevel level, double x, double y, double z, float sky) {
        int packed = LevelRenderer.getLightColor(level, BlockPos.containing(x, y, z));
        float block = LightTexture.block(packed) / 15.0F;
        float skyLight = LightTexture.sky(packed) / 15.0F * sky;
        float v = Math.max(block, skyLight);
        return 0.08F + 0.92F * (v / (4.0F - 3.0F * v));
    }

    /**
     * A mob's own colours, from its texture, so its frozen pieces are its own. Opaque pixels only; a few dozen are
     * enough. Kept per texture; a grey-blue of frozen flesh when the texture cannot be read.
     */
    public static int[] colours(LivingEntity entity) {
        Minecraft mc = Minecraft.getInstance();
        ResourceLocation texture;
        try {
            texture = mc.getEntityRenderDispatcher().getRenderer(entity).getTextureLocation(entity);
        } catch (RuntimeException e) {
            return new int[]{0x8899AA};
        }
        return COLOURS.computeIfAbsent(texture, location -> {
            List<Integer> found = new ArrayList<>();
            Optional<Resource> resource = mc.getResourceManager().getResource(location);
            if (resource.isPresent()) {
                try (InputStream in = resource.get().open(); NativeImage image = NativeImage.read(in)) {
                    RandomSource random = RandomSource.create(location.hashCode());
                    for (int i = 0; i < 600 && found.size() < 48; i++) {
                        int abgr = image.getPixelRGBA(random.nextInt(image.getWidth()), random.nextInt(image.getHeight()));
                        if (((abgr >>> 24) & 255) > 200) {
                            int r = abgr & 255, g = (abgr >> 8) & 255, b = (abgr >> 16) & 255;
                            found.add((r << 16) | (g << 8) | b);
                        }
                    }
                } catch (Exception ignored) {
                    // not readable: the fallback below
                }
            }
            if (found.isEmpty()) {
                return new int[]{0x8899AA, 0x6F7F90};
            }
            return found.stream().mapToInt(Integer::intValue).toArray();
        });
    }

    // ================================================================== draw

    /** After the world (and Lumen's fire): ice, then its cracks, then blood on it, then everything on the frost sheet. */
    public static void render(WorldRenderContext context) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        Vec3 cam = context.camera().getPosition();
        float partial = context.tickDelta();
        Matrix4f pose = context.matrixStack().last().pose();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        boolean anyIcicle = false;
        for (Entity entity : level.entitiesForRendering()) {
            if (entity instanceof GlacenIcicle icicle && !icicle.clientStopped) {
                anyIcicle = true;
                break;
            }
        }
        if (!ENCASED.isEmpty() || !IMPALES.isEmpty() || anyIcicle) {
            drawIce(buffers, pose, cam, partial, level);
        }
        if (!MOTES.isEmpty() || !CHUNKS.isEmpty() || !MARKS.isEmpty()) {
            drawSheet(buffers, pose, cam, partial);
        }
    }

    private static Vector3f rel(Vector3f world, Vec3 cam) {
        return new Vector3f((float) (world.x - cam.x), (float) (world.y - cam.y), (float) (world.z - cam.z));
    }

    private static void drawIce(MultiBufferSource.BufferSource buffers, Matrix4f pose, Vec3 cam, float partial, ClientLevel level) {
        RenderType iceType = FireRender.fx(Frost.ICE);
        VertexConsumer out = buffers.getBuffer(iceType);
        for (Encased e : ENCASED.values()) {
            drawBlock(out, pose, cam, partial, e, 1.0F, 0.95F);
        }
        for (Impale impale : IMPALES) {
            for (Spike spike : impale.spikes) {
                drawSpike(out, pose, cam, partial, impale, spike);
            }
        }
        for (Entity entity : level.entitiesForRendering()) {
            if (entity instanceof GlacenIcicle icicle && !icicle.clientStopped) {
                Vec3 at = icicle.drawPosition(partial);
                Vec3 motion = icicle.getDeltaMovement();
                Vec3 dir = motion.lengthSqr() < 1.0E-6 ? new Vec3(0.0, 0.0, 1.0) : motion.normalize();
                float grow = Mth.clamp((icicle.tickCount + partial) / 2.0F, 0.6F, 1.0F);
                Vector3f tip = new Vector3f((float) (at.x - cam.x + dir.x * 0.32), (float) (at.y - cam.y + dir.y * 0.32), (float) (at.z - cam.z + dir.z * 0.32));
                Vector3f back = new Vector3f((float) (at.x - cam.x - dir.x * 0.3 * grow), (float) (at.y - cam.y - dir.y * 0.3 * grow),
                        (float) (at.z - cam.z - dir.z * 0.3 * grow));
                Frost.cone(out, pose, back, tip, 0.055F, 7, icicle.getId(), true, LIGHT, 1.1F, 0.95F, 0.0F);
            }
        }
        buffers.endBatch(iceType);

        // cracks: in the ice before it thaws
        boolean cracking = false;
        for (Encased e : ENCASED.values()) {
            if (crackOf(e, partial) > 0.0F) {
                cracking = true;
                break;
            }
        }
        if (cracking) {
            RenderType crackType = FireRender.fx(Frost.CRACKS);
            out = buffers.getBuffer(crackType);
            for (Encased e : ENCASED.values()) {
                float crack = crackOf(e, partial);
                if (crack > 0.0F) {
                    drawBlock(out, pose, cam, partial, e, 1.2F, crack);
                }
            }
            buffers.endBatch(crackType);
        }

        // blood over the tips of the spikes that went through
        boolean bloody = false;
        for (Impale impale : IMPALES) {
            if (impale.held && impale.struck) {
                bloody = true;
                break;
            }
        }
        if (bloody) {
            RenderType bloodType = FireRender.fx(Frost.BLOOD);
            out = buffers.getBuffer(bloodType);
            for (Impale impale : IMPALES) {
                if (impale.held && impale.struck) {
                    for (Spike spike : impale.spikes) {
                        if (spike.pierce() != null) {
                            Vector3f at = spike.pierce();
                            drawBlood(out, pose, cam, partial, impale, spike, brightness(level, at.x, at.y, at.z, level.getSkyDarken(partial)));
                        }
                    }
                }
            }
            buffers.endBatch(bloodType);
        }
    }

    /** How cracked an encased body's ice is (0 to 1): once struck or the body in it died, or a player's last two seconds. */
    private static float crackOf(Encased e, float partial) {
        if (e.crackStart >= 0) {
            return Frost.smooth(0.0F, Math.max(1.0F, e.crackTicks - 2.0F), now() - e.crackStart + partial);
        }
        return e.ticks == Freezing.FOREVER ? 0.0F : Frost.smooth(e.ticks - 44.0F, e.ticks - 4.0F, e.time(partial));
    }

    private static void drawBlock(VertexConsumer out, Matrix4f pose, Vec3 cam, float partial, Encased e, float bright, float alpha) {
        Vec3 feet = e.entity.getPosition(partial);
        AABB body = e.entity.getBoundingBox().move(feet.subtract(e.entity.position()));
        AABB ice = iceBox(body, e.entity.yBodyRot);
        Vector3f min = new Vector3f((float) (ice.minX - cam.x), (float) (ice.minY - cam.y), (float) (ice.minZ - cam.z));
        Vector3f max = new Vector3f((float) (ice.maxX - cam.x), (float) (ice.maxY - cam.y), (float) (ice.maxZ - cam.z));
        Vector3f from = new Vector3f((float) (feet.x - cam.x) + e.from.x, (float) (feet.y - cam.y) + e.from.y, (float) (feet.z - cam.z) + e.from.z);
        float t = e.time(partial);
        float reach = (float) Math.sqrt(ice.getXsize() * ice.getXsize() + ice.getYsize() * ice.getYsize() + ice.getZsize() * ice.getZsize());
        // the ice grows out from where the hand touched, reaching the far side SPREAD_TICKS later
        Frost.Grow grow = p -> Frost.smooth(0.0F, 2.5F, t - Freezing.SPREAD_TICKS * Math.min(1.0F, p.distance(from) / Math.max(0.3F, reach)));
        Frost.block(out, pose, min, max, e.seed, from, grow, LIGHT, bright, alpha);
    }

    /**
     * Where a spike is now: its whole length rising out of the ground, as ice bursting up through the earth. Null before
     * it comes up, and once it has shattered into chunks.
     */
    @Nullable
    private static Vector3f[] risen(Vec3 cam, float partial, Impale impale, Spike spike) {
        float t = impale.time(partial) - spike.delay();
        if (t <= 0.0F || impale.released >= 0) {
            return null;
        }
        float rise = backOut(Mth.clamp(t / Freezing.ERUPT_TICKS, 0.0F, 1.0F));
        Vector3f axis = spike.axis();
        float sunk = (1.0F - rise) * spike.length();
        return new Vector3f[]{rel(spike.base(), cam).fma(-sunk, axis), rel(spike.tip(), cam).fma(-sunk, axis)};
    }

    /** A spike: a jagged spear of clear ice. */
    private static void drawSpike(VertexConsumer out, Matrix4f pose, Vec3 cam, float partial, Impale impale, Spike spike) {
        Vector3f[] ends = risen(cam, partial, impale, spike);
        if (ends != null) {
            Frost.spear(out, pose, ends[0], ends[1], spike.radius(), spike.main() ? 8 : 6, spike.seed(), LIGHT, 1.0F, 0.92F);
        }
    }

    /**
     * The blood on a spike that went through a body: its tip bloodied, streaks over the part that came out thinning
     * to the point; the rest of it clear ice (Frost.bloodied). {@code bright}: the world's light there.
     */
    private static void drawBlood(VertexConsumer out, Matrix4f pose, Vec3 cam, float partial, Impale impale, Spike spike, float bright) {
        Vector3f[] ends = risen(cam, partial, impale, spike);
        if (ends == null || spike.pierce() == null) {
            return;
        }
        float pierceAt = Mth.clamp(new Vector3f(spike.pierce()).sub(spike.base()).dot(spike.axis()) / spike.length(), 0.0F, 0.95F);
        Frost.spearCoat(out, pose, ends[0], ends[1], spike.radius(), spike.main() ? 8 : 6, spike.seed(), Frost.bloodied(pierceAt), LIGHT, bright, 1.0F);
    }

    private static float backOut(float x) {
        float c = 1.4F;
        float k = x - 1.0F;
        return 1.0F + (c + 1.0F) * k * k * k + c * k * k;
    }

    private static void drawSheet(MultiBufferSource.BufferSource buffers, Matrix4f pose, Vec3 cam, float partial) {
        RenderType type = FireRender.fx(Frost.SHEET);
        VertexConsumer out = buffers.getBuffer(type);
        Vector3f p = new Vector3f();
        for (Mark mark : MARKS) {
            float t = (mark.age + partial);
            float grow = mark.grow <= 0 ? 1.0F : Mth.clamp(t / mark.grow, 0.0F, 1.0F);
            float fade = 1.0F - Frost.smooth(mark.life * 0.7F, mark.life, t);
            float light = mark.lit ? mark.light : 1.0F;
            p.set((float) (mark.x - cam.x), (float) (mark.y - cam.y), (float) (mark.z - cam.z));
            float k = fade * light;
            Frost.ground(out, pose, p, mark.size * (0.4F + 0.6F * grow), mark.turn, mark.col, Frost.GROUND, mark.r * k, mark.g * k, mark.b * k,
                    mark.a * fade);
        }
        for (Chunk c : CHUNKS) {
            float t = (c.age + partial) / c.life;
            float melt = 1.0F - Frost.smooth(0.6F, 1.0F, t);
            if (melt <= 0.0F) {
                continue;
            }
            Vector3f at = new Vector3f(c.po).lerp(c.p, partial);
            at.sub((float) cam.x, (float) cam.y, (float) cam.z);
            Vector3f half = new Vector3f(c.half).mul(c.col == Frost.FACET ? Math.max(0.2F, melt) : 1.0F);
            Quaternionf turn = new Quaternionf(c.turnO).slerp(c.turn, partial);
            float light = c.light;
            Frost.chunk(out, pose, at, half, turn, LIGHT, c.col, c.r * light, c.g * light, c.b * light, c.col == Frost.FACET ? 0.9F * melt : melt);
        }
        for (Mote m : MOTES) {
            double dx = Mth.lerp(partial, m.xo, m.x) - cam.x;
            double dy = Mth.lerp(partial, m.yo, m.y) - cam.y;
            double dz = Mth.lerp(partial, m.zo, m.z) - cam.z;
            m.depth = dx * dx + dy * dy + dz * dz;
        }
        MOTES.sort((a, b) -> Double.compare(b.depth, a.depth));
        Vector3f fall = new Vector3f();
        for (Mote m : MOTES) {
            if (m.delay > 0) {
                continue;
            }
            float t = Mth.clamp((m.age + partial) / m.life, 0.0F, 1.0F);
            float fade = m.fadeIn > 0.0F && t < m.fadeIn ? t / m.fadeIn : 1.0F;
            if (m.fadeOut > 0.0F && t > 1.0F - m.fadeOut) {
                fade *= (1.0F - t) / m.fadeOut;
            }
            if (fade <= 0.0F) {
                continue;
            }
            p.set((float) (Mth.lerp(partial, m.xo, m.x) - cam.x), (float) (Mth.lerp(partial, m.yo, m.y) - cam.y),
                    (float) (Mth.lerp(partial, m.zo, m.z) - cam.z));
            float size = Mth.lerp(1.0F - (1.0F - t) * (1.0F - t), m.size0, m.size1);
            float light = m.lit ? m.light : 1.0F;
            float r = m.r * fade * light, g = m.g * fade * light, b = m.b * fade * light, a = m.a * fade;
            if (m.stretched) {
                fall.set((float) m.vx, (float) m.vy, (float) m.vz);
                if (fall.lengthSquared() < 1.0E-8F) {
                    fall.set(0.0F, -1.0F, 0.0F);
                }
                fall.normalize().negate();
                Frost.sprite(out, pose, p, fall, 0.0F, size * 0.6F, size * 1.6F, m.col, m.row, r, g, b, a);
            } else {
                Frost.sprite(out, pose, p, WORLD_UP, m.roll, size, m.col, m.row, r, g, b, a);
            }
        }
        buffers.endBatch(type);
    }

    /** For the hand's falling cold air (HandFrost): the world's light where the player stands. */
    static float lightAt(Player player) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || level.getEntity(player.getId()) != player) {
            return 1.0F;                                        // not in the world: the tutorial's figure, in its own light
        }
        return brightness(level, player.getX(), player.getEyeY(), player.getZ(), level.getSkyDarken(1.0F));
    }

    /** For tests: how many bodies are encased, and how many impales are being drawn. */
    public static int encasedCount() {
        return ENCASED.size();
    }

    public static int impaleCount() {
        return IMPALES.size();
    }

    public static int chunkCount() {
        return CHUNKS.size();
    }

    public static int markCount() {
        return MARKS.size();
    }
}
