package net.scarab.lorienlegacies.client.tutorial;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.scarab.lorienlegacies.ability.Freezing;
import net.scarab.lorienlegacies.client.fire.FireRender;
import net.scarab.lorienlegacies.client.ice.Frost;
import net.scarab.lorienlegacies.client.ice.IceFx;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Glacen's ice on the tutorial's stage (Cryokinesis, piece 22): what client.ice.IceFx draws in the world, in the
 * stage's own space: icicles thrown, a block of ice over a figure, its shattering, spikes impaling it with blood.
 * Drawn with the same ice (Frost), in the camera's space (Hologram.Place.toCamera), at the hologram's size.
 */
final class StageIce {
    private static final RandomSource RANDOM = RandomSource.create();
    private static final Vector3f LIGHT = new Vector3f(0.3F, 1.0F, 0.2F).normalize();
    private static final int SPREAD = 6;
    private static final int ERUPT = 4;

    private final Stage stage;
    private final List<Flight> flights = new ArrayList<>();
    private final List<Block> blocks = new ArrayList<>();
    private final List<Bit> bits = new ArrayList<>();
    private final List<Chunk> chunks = new ArrayList<>();
    private final List<Spike> spikes = new ArrayList<>();
    private final List<float[]> splats = new ArrayList<>();

    StageIce(Stage stage) {
        this.stage = stage;
    }

    private record Flight(Vector3f from, Vector3f to, int start, int ticks) {
    }

    private static final class Block {
        final Stage.Actor actor;
        final int start;
        final Vector3f from;
        int cracks = -1;

        Block(Stage.Actor actor, int start, Vector3f from) {
            this.actor = actor;
            this.start = start;
            this.from = from;
        }
    }

    private static final class Bit {
        final Vector3f p, v;
        Vector3f po;
        int age, life;
        int row, col;
        float size, gravity;
        boolean blood;

        Bit(Vector3f p, Vector3f v, int row, int col, float size, int life) {
            this.p = p;
            this.po = new Vector3f(p);
            this.v = v;
            this.row = row;
            this.col = col;
            this.size = size;
            this.life = life;
        }
    }

    private static final class Chunk {
        final Vector3f p, v, half;
        Vector3f po;
        final Quaternionf turn = new Quaternionf();
        final Vector3f axis;
        float spin;
        int age, life, col;
        float r, g, b;

        Chunk(Vector3f p, Vector3f v, float size, int col, float r, float g, float b, int life) {
            this.p = p;
            this.po = new Vector3f(p);
            this.v = v;
            this.half = new Vector3f(size * (0.5F + 0.6F * RANDOM.nextFloat()), size * (0.4F + 0.5F * RANDOM.nextFloat()),
                    size * (0.5F + 0.6F * RANDOM.nextFloat()));
            this.turn.rotateXYZ(RANDOM.nextFloat() * 6.3F, RANDOM.nextFloat() * 6.3F, RANDOM.nextFloat() * 6.3F);
            this.axis = new Vector3f(RANDOM.nextFloat() - 0.5F, RANDOM.nextFloat() - 0.5F, RANDOM.nextFloat() - 0.5F).normalize();
            this.spin = 0.1F + RANDOM.nextFloat() * 0.3F;
            this.col = col;
            this.r = r;
            this.g = g;
            this.b = b;
            this.life = life;
        }
    }

    private static final class Spike {
        final Vector3f base, tip;
        final float radius;
        final int start, seed;
        final Vector3f pierce;
        int broken = -1;

        Spike(Vector3f base, Vector3f tip, float radius, int start, int seed, Vector3f pierce) {
            this.base = base;
            this.tip = tip;
            this.radius = radius;
            this.start = start;
            this.seed = seed;
            this.pierce = pierce;
        }
    }

    // ================================================================== what happens

    /** Icicles flying from {@code from} to {@code to} over {@code ticks}: {@code count} of them, spread in a fan. */
    void throwIcicles(Vector3f from, Vector3f to, int ticks, int count) {
        Vector3f along = new Vector3f(to).sub(from);
        Vector3f across = new Vector3f(-along.z, 0.0F, along.x).normalize();
        for (int i = 0; i < count; i++) {
            float offset = i - (count - 1) / 2.0F;
            Vector3f end = new Vector3f(to).fma(offset * 0.45F, across).add(0.0F, offset * offset * -0.1F, 0.0F);
            flights.add(new Flight(new Vector3f(from).fma(offset * 0.14F, across), end, stage.time, ticks));
        }
    }

    /** Ice grows over {@code actor} from where {@code toucher}'s hand touched it, cold air reaching to it. */
    void encase(Stage.Actor actor, Stage.Actor toucher) {
        Vector3f hand = stage.hand(toucher);
        Vector3f centre = actor.centre();
        Vector3f touch = new Vector3f(hand).lerp(centre, 0.8F);
        blocks.add(new Block(actor, stage.time, touch));
        actor.frost = 1.0F;
        actor.hurt();
        for (int i = 0; i < 14; i++) {
            float k = RANDOM.nextFloat();
            Vector3f p = new Vector3f(hand).lerp(touch, k);
            bits.add(mist(p, new Vector3f(touch).sub(hand).mul(0.02F), 0.3F + 0.3F * k, 8 + (int) (k * 6)));
        }
    }

    /** {@code actor}'s ice cracks, to break in {@code ticks}. */
    void crack(Stage.Actor actor) {
        for (Block block : blocks) {
            if (block.actor == actor && block.cracks < 0) {
                block.cracks = stage.time;
            }
        }
    }

    /** Its ice is broken: it shatters with it, chunks of ice and of it in its own colours. */
    void shatter(Stage.Actor actor) {
        Block block = null;
        for (Block b : blocks) {
            if (b.actor == actor) {
                block = b;
            }
        }
        blocks.remove(block);
        float[] box = box(actor);
        Vector3f centre = new Vector3f((box[0] + box[3]) / 2.0F, (box[1] + box[4]) / 2.0F, (box[2] + box[5]) / 2.0F);
        int[] colours = IceFx.colours((LivingEntity) actor.entity);
        for (int i = 0; i < 40; i++) {
            Vector3f p = inside(box);
            Vector3f out = new Vector3f(p).sub(centre).normalize().mul(0.08F + RANDOM.nextFloat() * 0.12F).add(0.0F, 0.08F + RANDOM.nextFloat() * 0.1F, 0.0F);
            if (i % 2 == 0) {
                chunks.add(new Chunk(p, out, 0.06F + RANDOM.nextFloat() * 0.1F, Frost.FACET, 1.0F, 1.0F, 1.0F, 50 + RANDOM.nextInt(30)));
            } else {
                int c = colours[RANDOM.nextInt(colours.length)];
                float r = ((c >> 16) & 255) / 255.0F, g = ((c >> 8) & 255) / 255.0F, b = (c & 255) / 255.0F;
                chunks.add(new Chunk(p, out, 0.05F + RANDOM.nextFloat() * 0.09F, Frost.SOLID, Mth.lerp(0.2F, r, 0.75F), Mth.lerp(0.2F, g, 0.85F),
                        Mth.lerp(0.2F, b, 1.0F), 50 + RANDOM.nextInt(30)));
            }
        }
        for (int i = 0; i < 8; i++) {
            bits.add(powder(inside(box)));
        }
        actor.shown = false;
    }

    /** Icicles strike {@code actor}: shards of ice and blood where they went in, and it is chilled. */
    void struck(Stage.Actor actor, Vector3f from) {
        Vector3f at = actor.centre();
        Vector3f on = new Vector3f(at).sub(from).normalize();
        for (int i = 0; i < 14; i++) {
            chunks.add(new Chunk(new Vector3f(at), new Vector3f(on).mul(0.05F).add(jitter(0.07F), 0.06F + RANDOM.nextFloat() * 0.06F, jitter(0.07F)),
                    0.03F + RANDOM.nextFloat() * 0.04F, Frost.FACET, 1.0F, 1.0F, 1.0F, 26 + RANDOM.nextInt(20)));
        }
        for (int i = 0; i < 8; i++) {
            bits.add(blood(new Vector3f(at), new Vector3f(on).mul(0.05F).add(jitter(0.05F), 0.04F + RANDOM.nextFloat() * 0.05F, jitter(0.05F))));
        }
        actor.hurt();
        actor.frost = 0.6F;
    }

    /**
     * Spikes of ice burst up from the ground through {@code actor} at {@code height} (0 its feet, 1 its head), leaning
     * towards {@code caster} (as Freezing's), and many jagged spears with them, a few through it too; it hangs on them,
     * carried a little up.
     */
    void impale(Stage.Actor actor, Stage.Actor caster, float height) {
        float h = actor.entity.getBbHeight();
        float toward = Math.signum(caster.x - actor.x);
        Vector3f pierce = new Vector3f(actor.x, actor.y + h * height, actor.z);
        Vector3f base = new Vector3f(actor.x - toward * 0.45F, actor.y - 0.1F, actor.z + 0.05F);
        Vector3f dir = new Vector3f(pierce).sub(base).normalize();
        Vector3f tip = new Vector3f(pierce).fma(0.75F, dir);
        spikes.add(new Spike(base, tip, 0.24F, stage.time, actor.hashCode(), pierce));
        // many more with it, as IceFx's: two more through the body, coming out of it at angles, and many round it
        float w = actor.entity.getBbWidth();
        for (int k = 0; k < 2; k++) {
            float a = RANDOM.nextFloat() * Mth.TWO_PI;
            float d = 0.3F + 0.35F * RANDOM.nextFloat() + w * 0.3F;
            Vector3f foot = new Vector3f(base).add(Mth.cos(a) * d, 0.0F, Mth.sin(a) * d);
            Vector3f at = new Vector3f(pierce).add(jitter(0.3F * w), (RANDOM.nextFloat() - 0.4F) * 0.35F * h, jitter(0.3F * w));
            Vector3f d2 = new Vector3f(at).sub(foot).normalize();
            spikes.add(new Spike(foot, new Vector3f(foot).fma(at.distance(foot) + 0.35F + 0.4F * RANDOM.nextFloat(), d2),
                    0.11F + 0.06F * RANDOM.nextFloat(), stage.time + 1 + RANDOM.nextInt(2), k * 13 + 3, at));
        }
        int round = 9 + RANDOM.nextInt(4);
        for (int k = 0; k < round; k++) {
            float a = Mth.TWO_PI * (k + RANDOM.nextFloat() * 0.7F) / round;
            float d = 0.3F + RANDOM.nextFloat() * 0.7F;
            Vector3f foot = new Vector3f(base).add(Mth.cos(a) * d, 0.0F, Mth.sin(a) * d);
            float out = 0.15F + 0.85F * RANDOM.nextFloat();
            Vector3f d2 = new Vector3f(Mth.cos(a) * out, 1.0F, Mth.sin(a) * out).normalize();
            boolean tall = RANDOM.nextFloat() < 0.4F;
            float length = (tall ? 0.8F + 0.6F * RANDOM.nextFloat() : 0.25F + 0.45F * RANDOM.nextFloat()) * (1.15F - 0.3F * d);
            spikes.add(new Spike(foot, new Vector3f(foot).fma(length, d2), (0.07F + 0.1F * RANDOM.nextFloat()) * (tall ? 1.2F : 0.85F),
                    stage.time + RANDOM.nextInt(4), k * 31 + 7, null));
        }
        for (int i = 0; i < 10; i++) {
            bits.add(powder(new Vector3f(base).add(jitter(0.3F), 0.1F, jitter(0.3F))));
        }
        splats.add(new float[]{base.x, base.z, 1.3F, Frost.CRACK, stage.time, 0});
        splats.add(new float[]{base.x, base.z, 1.8F, Frost.FROST, stage.time, 0});
    }

    /** The spikes it hangs on shatter. */
    void shatterSpikes() {
        for (Spike spike : spikes) {
            if (spike.broken >= 0) {
                continue;
            }
            spike.broken = stage.time;
            for (int i = 0; i < 6; i++) {
                Vector3f p = new Vector3f(spike.base).lerp(spike.tip, 0.2F + 0.8F * RANDOM.nextFloat());
                chunks.add(new Chunk(p, new Vector3f(jitter(0.08F), 0.05F + RANDOM.nextFloat() * 0.08F, jitter(0.08F)),
                        Math.min(0.14F, spike.radius * 0.6F), Frost.FACET, 1.0F, 1.0F, 1.0F, 40 + RANDOM.nextInt(30)));
            }
        }
    }

    /** How far up its spike {@code actor} is carried now (scene blocks). */
    float lift(Stage.Actor actor, float partial) {
        for (Spike spike : spikes) {
            if (spike.pierce != null && spike.broken < 0 && Math.abs(spike.pierce.x - actor.x) < 0.01F) {
                return 0.3F * Frost.smooth(ERUPT - 1.0F, ERUPT + 3.0F, stage.time + partial - spike.start);
            }
        }
        return 0.0F;
    }

    // ================================================================== ticking

    void tick() {
        int time = stage.time;
        Iterator<Flight> flying = flights.iterator();
        while (flying.hasNext()) {
            Flight flight = flying.next();
            float k = (time - flight.start) / (float) flight.ticks;
            if (k >= 1.0F) {
                flying.remove();
                continue;
            }
            Vector3f at = new Vector3f(flight.from).lerp(flight.to, k);
            bits.add(mist(at, new Vector3f(0.0F, -0.004F, 0.0F), 0.25F, 8));
        }
        for (Block block : blocks) {
            if (time - block.start <= SPREAD + 1) {
                float[] box = iceBox(block.actor);
                bits.add(mist(surface(box), new Vector3f(jitter(0.01F), 0.01F, jitter(0.01F)), 0.4F, 12));
            }
        }
        for (Spike spike : spikes) {
            if (spike.pierce != null && spike.broken < 0) {
                int age = time - spike.start;
                if (age == ERUPT - 1) {
                    Vector3f dir = new Vector3f(spike.tip).sub(spike.base).normalize();
                    for (int i = 0; i < 18; i++) {
                        bits.add(blood(new Vector3f(spike.pierce).fma(0.25F, dir),
                                new Vector3f(dir).mul(0.07F + RANDOM.nextFloat() * 0.1F).add(jitter(0.08F), 0.03F, jitter(0.08F))));
                    }
                } else if (age > ERUPT && RANDOM.nextFloat() < 0.4F) {
                    Bit drip = blood(new Vector3f(spike.pierce).add(jitter(0.12F), -0.1F, jitter(0.12F)), new Vector3f(0.0F, -0.01F, 0.0F));
                    drip.col = Frost.DRIP;
                    bits.add(drip);
                }
            }
        }
        spikes.removeIf(spike -> spike.broken >= 0 && time - spike.broken > 2);
        Iterator<Bit> it = bits.iterator();
        while (it.hasNext()) {
            Bit bit = it.next();
            bit.po = new Vector3f(bit.p);
            if (++bit.age >= bit.life) {
                it.remove();
                continue;
            }
            bit.v.y -= bit.gravity;
            bit.p.add(bit.v);
            bit.v.mul(bit.blood ? 0.98F : 0.92F);
            if (bit.blood && bit.p.y <= 0.0F) {
                splats.add(new float[]{bit.p.x, bit.p.z, 0.2F + RANDOM.nextFloat() * 0.25F, Frost.SPLAT + RANDOM.nextInt(4), time, 1});
                it.remove();
            }
        }
        Iterator<Chunk> pieces = chunks.iterator();
        while (pieces.hasNext()) {
            Chunk c = pieces.next();
            c.po = new Vector3f(c.p);
            if (++c.age >= c.life) {
                pieces.remove();
                continue;
            }
            c.v.y -= 0.035F;
            c.p.add(c.v);
            if (c.p.y < c.half.y && Math.abs(c.p.x) < 3.0F && Math.abs(c.p.z + 0.5F) < 1.0F) {
                c.p.y = c.half.y;
                c.v.set(c.v.x * 0.5F, -c.v.y * 0.3F, c.v.z * 0.5F);
                c.spin *= 0.5F;
                if (Math.abs(c.v.y) < 0.03F) {
                    c.v.y = 0.0F;
                    c.spin = 0.0F;
                }
            }
            c.turn.rotateAxis(c.spin, c.axis);
        }
        splats.removeIf(splat -> time - splat[4] > 220);
    }

    // ================================================================== drawing

    /** After the solid things; {@code pose} is the camera's turn, points through {@code place}. */
    void draw(Matrix4f pose, Hologram.Place place, MultiBufferSource.BufferSource buffers, float partial) {
        if (flights.isEmpty() && blocks.isEmpty() && bits.isEmpty() && chunks.isEmpty() && spikes.isEmpty() && splats.isEmpty()) {
            return;
        }
        float t = stage.time + partial;
        float s = Hologram.SCALE;
        RenderType iceType = FireRender.fx(Frost.ICE);
        VertexConsumer ice = buffers.getBuffer(iceType);
        for (Flight flight : flights) {
            float k = Mth.clamp((t - flight.start) / flight.ticks, 0.0F, 1.0F);
            Vector3f at = new Vector3f(flight.from).lerp(flight.to, k);
            Vector3f dir = new Vector3f(flight.to).sub(flight.from).normalize();
            Frost.cone(ice, pose, place.toCamera(new Vector3f(at).fma(-0.3F, dir)), place.toCamera(new Vector3f(at).fma(0.32F, dir)), 0.055F * s, 7,
                    flight.start, true, LIGHT, 1.1F, 0.95F, 0.0F);
        }
        for (Block block : blocks) {
            drawBlock(ice, pose, place, block, t, 1.0F, 0.95F);
        }
        for (Spike spike : spikes) {
            drawSpike(ice, pose, place, spike, t, false);
        }
        buffers.endBatch(iceType);

        RenderType crackType = FireRender.fx(Frost.CRACKS);
        VertexConsumer cracks = buffers.getBuffer(crackType);
        for (Block block : blocks) {
            if (block.cracks >= 0) {
                drawBlock(cracks, pose, place, block, t, 1.2F, Frost.smooth(0.0F, Freezing.STRIKE_TICKS - 2.0F, t - block.cracks));
            }
        }
        buffers.endBatch(crackType);

        RenderType bloodType = FireRender.fx(Frost.BLOOD);
        VertexConsumer blood = buffers.getBuffer(bloodType);
        for (Spike spike : spikes) {
            if (spike.pierce != null && t - spike.start > ERUPT - 1) {
                drawSpike(blood, pose, place, spike, t, true);
            }
        }
        buffers.endBatch(bloodType);

        RenderType sheetType = FireRender.fx(Frost.SHEET);
        VertexConsumer sheet = buffers.getBuffer(sheetType);
        Vector3f up = new Vector3f(0.0F, 1.0F, 0.0F);
        for (float[] splat : splats) {
            float age = t - splat[4];
            float grow = Mth.clamp(age / 3.0F, 0.0F, 1.0F);
            float fade = 1.0F - Frost.smooth(160.0F, 220.0F, age);
            float k = fade;
            Frost.ground(sheet, pose, place.toCamera(new Vector3f(splat[0], 0.012F + splat[5] * 0.004F, splat[1])), splat[2] * s * (0.4F + 0.6F * grow),
                    splat[0] * 7.0F, (int) splat[3], Frost.GROUND, k, k, k, fade);
        }
        for (Chunk c : chunks) {
            float melt = 1.0F - Frost.smooth(0.6F, 1.0F, (c.age + partial) / c.life);
            Vector3f at = new Vector3f(c.po).lerp(c.p, partial);
            Vector3f half = new Vector3f(c.half).mul(s * (c.col == Frost.FACET ? Math.max(0.2F, melt) : 1.0F));
            Frost.chunk(sheet, pose, place.toCamera(at), half, c.turn, LIGHT, c.col, c.r, c.g, c.b, c.col == Frost.FACET ? 0.9F * melt : melt);
        }
        for (Bit bit : bits) {
            float k = (bit.age + partial) / bit.life;
            float fade = Math.min(1.0F, k / 0.15F) * Math.min(1.0F, (1.0F - k) / 0.5F);
            Vector3f at = place.toCamera(new Vector3f(bit.po).lerp(bit.p, partial));
            float size = bit.size * s * (bit.blood ? 1.0F : 0.7F + 0.6F * k);
            float a = bit.blood ? 1.0F : fade * 0.7F;
            float c = bit.blood ? 1.0F : a;
            if (bit.blood && bit.col == Frost.DRIP) {
                Frost.sprite(sheet, pose, at, up, 0.0F, size * 0.6F, size * 1.6F, bit.col, bit.row, c, c, c, a);
            } else {
                Frost.sprite(sheet, pose, at, up, bit.age * 0.05F + bit.p.x, size, bit.col, bit.row, c, c, c, a);
            }
        }
        buffers.endBatch(sheetType);
    }

    private void drawBlock(VertexConsumer out, Matrix4f pose, Hologram.Place place, Block block, float t, float bright, float alpha) {
        float[] box = iceBox(block.actor);
        Vector3f min = new Vector3f(box[0], box[1], box[2]);
        Vector3f max = new Vector3f(box[3], box[4], box[5]);
        Vector3f from = block.from;
        float reach = min.distance(max);
        float time = t - block.start;
        // built in the scene's space, each corner then taken to the camera's (the stage may be turned any way)
        Frost.block(out, pose, min, max, block.actor.hashCode(), from,
                p -> Frost.smooth(0.0F, 2.5F, time - SPREAD * Math.min(1.0F, p.distance(from) / Math.max(0.3F, reach))), LIGHT, bright, alpha,
                place::toCamera);
    }

    private static void drawSpike(VertexConsumer out, Matrix4f pose, Hologram.Place place, Spike spike, float t, boolean blood) {
        float age = t - spike.start;
        if (age <= 0.0F || spike.broken >= 0) {
            return;
        }
        float rise = Mth.clamp(age / ERUPT, 0.0F, 1.0F);
        rise = 1.0F + 2.4F * (rise - 1.0F) * (rise - 1.0F) * (rise - 1.0F) + 1.4F * (rise - 1.0F) * (rise - 1.0F);
        Vector3f axis = new Vector3f(spike.tip).sub(spike.base);
        float length = axis.length();
        axis.normalize();
        float sunk = (1.0F - rise) * length;
        Vector3f base = place.toCamera(new Vector3f(spike.base).fma(-sunk, axis));
        Vector3f tip = place.toCamera(new Vector3f(spike.tip).fma(-sunk, axis));
        float radius = spike.radius * Hologram.SCALE;
        int sides = spike.pierce != null ? 8 : 6;
        if (!blood) {
            Frost.spear(out, pose, base, tip, radius, sides, spike.seed, LIGHT, 1.0F, 0.92F);
            return;
        }
        // its tip bloodied, the rest of it clear ice (as IceFx's)
        float pierceAt = Mth.clamp(new Vector3f(spike.pierce).sub(spike.base).dot(axis) / length, 0.0F, 0.95F);
        Frost.spearCoat(out, pose, base, tip, radius, sides, spike.seed, Frost.bloodied(pierceAt), LIGHT, 1.0F, 1.0F);
    }

    // ================================================================== bits

    private static Bit mist(Vector3f at, Vector3f v, float size, int life) {
        Bit bit = new Bit(new Vector3f(at).add(jitter(0.05F), jitter(0.05F), jitter(0.05F)), v, Frost.MIST, RANDOM.nextInt(8), size, life);
        bit.gravity = 0.0008F;
        return bit;
    }

    private static Bit powder(Vector3f at) {
        Bit bit = new Bit(at, new Vector3f(jitter(0.05F), 0.03F + RANDOM.nextFloat() * 0.05F, jitter(0.05F)), Frost.BITS, Frost.POWDER,
                0.5F + RANDOM.nextFloat() * 0.4F, 14 + RANDOM.nextInt(10));
        bit.gravity = 0.003F;
        return bit;
    }

    private static Bit blood(Vector3f at, Vector3f v) {
        Bit bit = new Bit(at, v, Frost.BITS, Frost.DROP, 0.07F + RANDOM.nextFloat() * 0.05F, 50);
        bit.gravity = 0.03F;
        bit.blood = true;
        return bit;
    }

    private static float jitter(float amount) {
        return (RANDOM.nextFloat() - 0.5F) * 2.0F * amount;
    }

    /** {minX, minY, minZ, maxX, maxY, maxZ} of a figure, in the scene. */
    private static float[] box(Stage.Actor actor) {
        float w = actor.entity.getBbWidth() / 2.0F, h = actor.entity.getBbHeight();
        return new float[]{actor.x - w, actor.y, actor.z - w, actor.x + w, actor.y + h, actor.z + w};
    }

    private static float[] iceBox(Stage.Actor actor) {
        float[] b = box(actor);
        float side = 0.12F + (b[3] - b[0]) * 0.08F;
        // further out on the side it faces, as IceFx.iceBox
        float reach = 0.16F + (b[3] - b[0]) * 0.25F;
        float fx = -Mth.sin(actor.yaw * Mth.DEG_TO_RAD) * reach, fz = Mth.cos(actor.yaw * Mth.DEG_TO_RAD) * reach;
        return new float[]{b[0] - side + Math.min(0.0F, fx), b[1] - 0.02F, b[2] - side + Math.min(0.0F, fz),
                b[3] + side + Math.max(0.0F, fx), b[4] + 0.12F, b[5] + side + Math.max(0.0F, fz)};
    }

    private static Vector3f inside(float[] b) {
        return new Vector3f(Mth.lerp(RANDOM.nextFloat(), b[0], b[3]), Mth.lerp(RANDOM.nextFloat(), b[1], b[4]), Mth.lerp(RANDOM.nextFloat(), b[2], b[5]));
    }

    private static Vector3f surface(float[] b) {
        Vector3f p = inside(b);
        switch (RANDOM.nextInt(5)) {
            case 0 -> p.x = b[0];
            case 1 -> p.x = b[3];
            case 2 -> p.y = b[4];
            case 3 -> p.z = b[2];
            default -> p.z = b[5];
        }
        return p;
    }
}
