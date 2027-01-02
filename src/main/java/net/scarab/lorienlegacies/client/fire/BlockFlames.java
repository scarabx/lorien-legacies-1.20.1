package net.scarab.lorienlegacies.client.fire;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.scarab.lorienlegacies.ability.Scorch;
import net.scarab.lorienlegacies.content.ModContent;
import net.scarab.lorienlegacies.network.Packets;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Blocks a fireball's blast set burning (piece 14), as this client sees them: the mod's own flames from each burning
 * block's open faces (since piece 28 one joined blaze on its top and up each open side, wider than the block so the
 * fire of blocks side by side runs together, with a few loose tongues licking off it), embers and smoke; the block cracking apart over the second half of its burning, then bursting
 * into ash and flakes as it crumbles (the ground instead smoulders a few seconds as it chars); and their sounds, a
 * whoomp as a block catches, the crackling roar of the fire (one sound following it, louder the more burns) and a dry
 * crumble as a block falls to ash. The server says what caught and for how long ({@link Packets.BlockBurns}).
 */
public final class BlockFlames {
    /** A burning block's flames grow over this many ticks as it catches. */
    private static final int GROW_TICKS = 8;
    /** The cracks start this far into a block's burning (a share of it) and have gone all the way at its end. */
    private static final float CRACKS_FROM = 0.45F;
    /** Charred ground smoulders this long after its flames die. */
    private static final int SMOULDER_TICKS = 70;
    /** Past this many burning blocks each draws less, so a big fire stays within what the client can draw. */
    private static final int FULL_DRAW = 120;
    /** At most this many catches, and this many crumbles, are heard each tick. */
    private static final int SOUNDS_PER_TICK = 2;
    /** Blocks burning further than this from the camera are not heard. */
    private static final double HEAR_RANGE = 40.0;
    /** Blazes (piece 28) are drawn out to this far from the camera, and up the sides only out to BLAZE_SIDES. */
    private static final double BLAZE_RANGE = 64.0;
    private static final double BLAZE_SIDES = 28.0;
    /** A blaze's loop in frames per tick: round in about a second. */
    private static final float BLAZE_FLOW = 0.7F;
    /** How wide a blaze is, for the block's width: wider, so it runs into the next block's. */
    private static final float BLAZE_WIDE = 1.6F;
    /** The loose tongues licking off the blazes, for the many that made up a burning block's fire before piece 28. */
    private static final float LOOSE_TONGUES = 0.35F;
    /** How many blazes stand scattered on a burning block's top near you (piece 29), and the sorting of them. */
    private static final int TOP_BLAZES = 4;
    private static final float[] FIELD_X = new float[TOP_BLAZES], FIELD_Z = new float[TOP_BLAZES], FIELD_D = new float[TOP_BLAZES];
    private static final int[] FIELD_I = new int[TOP_BLAZES];

    private static final class Burning {
        final BlockPos pos;
        final int ticks;
        final boolean chars;
        final int crackId;
        int age;
        int crack = -1;
        List<Direction> open = List.of();
        /** Its outline, as the last tick found it (what the blazes stand on); null until then. */
        AABB box;
        double depth;

        Burning(BlockPos pos, int ticks, boolean chars, int crackId) {
            this.pos = pos;
            this.ticks = ticks;
            this.chars = chars;
            this.crackId = crackId;
        }
    }

    private static final Map<BlockPos, Burning> BURNING = new HashMap<>();
    private static final Map<BlockPos, Integer> SMOULDERING = new HashMap<>();
    private static final RandomSource RANDOM = RandomSource.create();
    /** The cracks drawn on a burning block go under ids no player has. */
    private static int nextCrackId = -1_000_000;
    private static Roar roar;
    private static int caughtHeard;
    private static int crumbledHeard;
    private static final List<Burning> DRAWN = new ArrayList<>();
    private static final Vector3f AT = new Vector3f();
    private static final Vector3f ALONG = new Vector3f();

    private BlockFlames() {
    }

    /** The server says these blocks caught. */
    public static void caught(List<Packets.BlockBurns.Entry> entries) {
        for (Packets.BlockBurns.Entry entry : entries) {
            if (BURNING.containsKey(entry.pos())) {
                continue;
            }
            BURNING.put(entry.pos(), new Burning(entry.pos(), entry.ticks(), entry.chars(), nextCrackId--));
            if (caughtHeard < SOUNDS_PER_TICK && heard(entry.pos())) {
                caughtHeard++;
                play(ModContent.LUMEN_BLOCK_CATCH, entry.pos(), 0.55F, 0.85F + RANDOM.nextFloat() * 0.3F);
            }
        }
    }

    /** This client draws the block at {@code pos} burning. */
    public static boolean burning(BlockPos pos) {
        return BURNING.containsKey(pos);
    }

    /** Every client tick. */
    public static void tick(ClientLevel level) {
        caughtHeard = 0;
        crumbledHeard = 0;
        float share = Math.min(1.0F, FULL_DRAW / (float) Math.max(1, BURNING.size()));
        Iterator<Burning> it = BURNING.values().iterator();
        while (it.hasNext()) {
            Burning burning = it.next();
            burning.age++;
            BlockState state = level.getBlockState(burning.pos);
            // its time is up, or the server has turned it already (the two meet within a tick or two)
            boolean turned = state.isAir() || (burning.chars && Scorch.burnedAlready(state));
            if (burning.age >= burning.ticks || (turned && burning.age > 1)) {
                it.remove();
                end(burning, state, level);
                continue;
            }
            if (burning.age % 10 == 1) {
                burning.open = openFaces(level, burning.pos);
            }
            draw(level, burning, state, share);
            if (!burning.chars) {
                float progress = burning.age / (float) burning.ticks;
                int crack = progress < CRACKS_FROM ? -1 : Math.min(9, (int) ((progress - CRACKS_FROM) / (1.0F - CRACKS_FROM) * 10.0F));
                if (crack != burning.crack) {
                    burning.crack = crack;
                    Minecraft.getInstance().levelRenderer.destroyBlockProgress(burning.crackId, burning.pos, crack);
                }
            }
        }
        Iterator<Map.Entry<BlockPos, Integer>> smoulders = SMOULDERING.entrySet().iterator();
        while (smoulders.hasNext()) {
            Map.Entry<BlockPos, Integer> smouldering = smoulders.next();
            int age = smouldering.getValue() + 1;
            smouldering.setValue(age);
            if (smoulder(level, smouldering.getKey(), age)) {
                smoulders.remove();
            }
        }
        roar(level);
    }

    /**
     * Every frame, in the fire's pass (FireFx.render): each burning block's blaze (piece 28), the farthest first. On its
     * top a blaze stands facing the camera; up each open side one lies on the face, rising past its top edge; under it
     * only the loose tongues hang. Its flames lick on a loop of their own for each block and face, so no two move alike.
     */
    static void render(VertexConsumer out, Matrix4f pose, Vec3 cam, float partial, long gameTime) {
        if (BURNING.isEmpty()) {
            return;
        }
        DRAWN.clear();
        for (Burning burning : BURNING.values()) {
            if (burning.box == null || burning.open.isEmpty()) {
                continue;
            }
            AABB b = burning.box;
            double dx = (b.minX + b.maxX) * 0.5 - cam.x, dy = (b.minY + b.maxY) * 0.5 - cam.y, dz = (b.minZ + b.maxZ) * 0.5 - cam.z;
            burning.depth = dx * dx + dy * dy + dz * dz;
            if (burning.depth < BLAZE_RANGE * BLAZE_RANGE) {
                DRAWN.add(burning);
            }
        }
        DRAWN.sort((a, b) -> Double.compare(b.depth, a.depth));
        float time = (gameTime % 100_000L + partial) * BLAZE_FLOW;
        for (Burning burning : DRAWN) {
            float age = burning.age + partial;
            float strength = Math.min(1.0F, age / GROW_TICKS);
            if (burning.chars) {
                strength *= Mth.clamp((1.0F - age / burning.ticks) / 0.35F, 0.0F, 1.0F);
            }
            if (strength <= 0.01F) {
                continue;
            }
            AABB box = burning.box;
            float scale = (float) Mth.clamp(Math.max(box.getXsize(), box.getZsize()), 0.4, 1.0);
            int seed = burning.pos.hashCode();
            float phase = Flames.hash(seed) * Flames.FLOW_FRAMES;
            // each block's blaze a little its own (how high it roots, how tall and wide it is, a shift sideways), so a
            // burning wall doesn't show the rows of its blocks as stripes of flame
            float tall = 0.8F + 0.45F * Flames.hash(seed * 31 + 7);
            float wide = 0.9F + 0.25F * Flames.hash(seed * 17 + 3);
            float shift = (Flames.hash(seed * 13 + 11) - 0.5F) * 0.3F;
            float lift = Flames.hash(seed * 7 + 5);
            boolean sides = burning.depth < BLAZE_SIDES * BLAZE_SIDES || !burning.open.contains(Direction.UP);
            float k = strength;                                             // colours are premultiplied: fade them all
            float cx = (float) ((box.minX + box.maxX) * 0.5 - cam.x), cz = (float) ((box.minZ + box.maxZ) * 0.5 - cam.z);
            for (Direction face : burning.open) {
                if (face == Direction.DOWN) {
                    continue;
                }
                float facePhase = phase + face.ordinal() * 5.3F;
                boolean mirror = ((seed >> face.ordinal()) & 1) == 0;
                if (face == Direction.UP) {
                    float height = (0.7F + 0.55F * strength) * scale * tall * (burning.chars ? 0.75F : 1.0F);
                    topField(out, pose, burning, cx, (float) (box.maxY - 0.02 - cam.y), cz, scale, wide, height, time + facePhase, seed, k);
                } else if (sides) {
                    double across = face.getAxis() == Direction.Axis.Z ? box.getXsize() : box.getZsize();
                    ALONG.set(face.getStepZ(), 0.0F, -face.getStepX());
                    // two blazes up each open side near you (piece 29), each rooted at its own height in the face's
                    // lower part and shifted along it, so a burning wall is one climbing fire, not a band per row
                    int up = burning.depth < 24 * 24 ? 2 : 1;
                    for (int c = 0; c < up; c++) {
                        int cs = seed * 37 + face.ordinal() * 13 + c * 71;
                        float rise = up == 1 ? lift : Flames.hash(cs + 1);
                        float slide = up == 1 ? shift : (Flames.hash(cs + 2) - 0.5F) * (float) across * 0.6F;
                        float root = (float) (box.minY + box.getYsize() * (up == 1 ? 0.05F + 0.4F * rise : -0.1F + 0.7F * rise));
                        AT.set(cx + face.getStepX() * (float) (box.getXsize() * 0.5 + 0.04) + ALONG.x * slide, root - (float) cam.y,
                                cz + face.getStepZ() * (float) (box.getZsize() * 0.5 + 0.04) + ALONG.z * slide);
                        // near you a little taller, so each row's fire reaches well into the one above and they join
                        float height = ((float) box.getYsize() * 0.6F + 0.5F) * (up == 1 ? tall : 1.05F + 0.5F * Flames.hash(cs + 3))
                                * (0.6F + 0.4F * strength);
                        float f = k * (up == 1 ? 0.85F : 0.75F);
                        Flames.blazeOnFace(out, pose, AT, ALONG, (float) across * (up == 1 ? 1.3F : 1.05F) * wide, height,
                                time * 1.1F + facePhase + c * 7.3F, c == 0 ? mirror : !mirror, f, f, f, f);
                    }
                }
            }
        }
    }

    /**
     * The fire on a block's top (piece 29): not one blaze on a line through its middle, which made a burning patch
     * straight strips with the ground showing between its rows (the user, 2 Jan, with a drawing: "too straight. The
     * fire should be ... curvy and irregular like in real life ... 3 separate stripes ... not connected"), but several
     * blazes at their own spots scattered over the top and a little past its edges, each its own size and place in the
     * loop, wandering a little, so the fire over many blocks is one field with a ragged, curving edge. Each faces you
     * and leans back as you look down on it ({@link Flames#blaze}), so from above they still stand up and run into the
     * ones behind. Drawn farthest first.
     */
    private static void topField(VertexConsumer out, Matrix4f pose, Burning burning, float cx, float top, float cz, float scale, float wide,
                                 float height, float frame, int seed, float k) {
        int n = burning.depth < 24 * 24 ? TOP_BLAZES : burning.depth < 48 * 48 ? TOP_BLAZES - 1 : 2;
        float spread = 0.5F * scale;
        for (int c = 0; c < n; c++) {
            int cs = seed * 29 + c * 101;
            FIELD_X[c] = cx + (Flames.hash(cs + 1) - 0.5F) * 2.0F * spread + 0.06F * Mth.sin(frame * 0.044F + c * 2.1F);
            FIELD_Z[c] = cz + (Flames.hash(cs + 2) - 0.5F) * 2.0F * spread + 0.06F * Mth.sin(frame * 0.039F + c * 1.7F);
            FIELD_D[c] = FIELD_X[c] * FIELD_X[c] + top * top + FIELD_Z[c] * FIELD_Z[c];
            FIELD_I[c] = c;
        }
        for (int a = 1; a < n; a++) {
            for (int b = a; b > 0 && FIELD_D[FIELD_I[b]] > FIELD_D[FIELD_I[b - 1]]; b--) {
                int t = FIELD_I[b];
                FIELD_I[b] = FIELD_I[b - 1];
                FIELD_I[b - 1] = t;
            }
        }
        for (int o = 0; o < n; o++) {
            int c = FIELD_I[o];
            int cs = seed * 29 + c * 101;
            float h = height * (0.65F + 0.6F * Flames.hash(cs + 3));
            float w = Math.min(BLAZE_WIDE * scale * wide * (0.6F + 0.3F * Flames.hash(cs + 4)), h * 1.7F);
            float f = k * 0.9F;
            AT.set(FIELD_X[c], top, FIELD_Z[c]);
            Flames.blaze(out, pose, AT, w, h, frame + Flames.hash(cs + 5) * Flames.FLOW_FRAMES, ((seed >> c) & 1) == 0, f, f, f, f);
        }
    }

    /** Every client tick (LumenLight): each burning block's light, growing as it catches; the ground's as it smoulders. */
    static void lights() {
        for (Burning burning : BURNING.values()) {
            LumenLight.BLOCK_BURNING.at(Vec3.atCenterOf(burning.pos), Math.min(1.0F, (burning.age + 1) / (float) GROW_TICKS));
        }
        for (Map.Entry<BlockPos, Integer> smouldering : SMOULDERING.entrySet()) {
            LumenLight.SMOULDER.at(Vec3.atCenterOf(smouldering.getKey()), 1.0F - Math.min(1.0F, smouldering.getValue() / (float) SMOULDER_TICKS));
        }
    }

    public static void clear() {
        for (Burning burning : BURNING.values()) {
            Minecraft.getInstance().levelRenderer.destroyBlockProgress(burning.crackId, burning.pos, -1);
        }
        BURNING.clear();
        SMOULDERING.clear();
        roar = null;
    }

    /** Its burning is over: it crumbles into ash, or (the ground) it smoulders on. */
    private static void end(Burning burning, BlockState state, ClientLevel level) {
        if (burning.crack >= 0) {
            Minecraft.getInstance().levelRenderer.destroyBlockProgress(burning.crackId, burning.pos, -1);
        }
        if (burning.chars) {
            SMOULDERING.put(burning.pos, 0);
            return;
        }
        FireFx.blockAsh(box(level, burning.pos, state));
        if (crumbledHeard < SOUNDS_PER_TICK && heard(burning.pos)) {
            crumbledHeard++;
            play(ModContent.LUMEN_BLOCK_CRUMBLE, burning.pos, 0.6F, 0.85F + RANDOM.nextFloat() * 0.3F);
        }
    }

    /** One tick of a burning block's flames, embers and smoke, from its open faces. */
    private static void draw(ClientLevel level, Burning burning, BlockState state, float share) {
        int faces = burning.open.size();
        if (faces == 0) {
            return;                                            // still shut in: nothing shows
        }
        float progress = burning.age / (float) burning.ticks;
        float strength = Math.min(1.0F, burning.age / (float) GROW_TICKS);
        if (burning.chars) {
            strength *= Math.min(1.0F, (1.0F - progress) / 0.35F);    // the ground's flames die down as it chars
        }
        AABB box = box(level, burning.pos, state);
        burning.box = box;
        float scale = (float) Mth.clamp(Math.max(box.getXsize(), box.getZsize()), 0.4, 1.0);
        float flames = strength * share * (0.55F + 0.2F * faces) * LOOSE_TONGUES;
        for (int i = 0; i < count(flames); i++) {
            Direction face = burning.open.get(RANDOM.nextInt(faces));
            Vec3 p = root(box, face);
            float size = (0.45F + 0.4F * RANDOM.nextFloat()) * scale * (0.6F + 0.4F * strength) * (face == Direction.DOWN ? 0.6F : 1.0F);
            FireFx.blockFlame(p.x, p.y, p.z, size);
        }
        if (RANDOM.nextFloat() < 0.12F * strength * share) {
            Vec3 p = root(box, burning.open.get(RANDOM.nextInt(faces)));
            FireFx.blockEmber(p.x, p.y + 0.2, p.z);
        }
        if (RANDOM.nextFloat() < (0.12F + 0.2F * progress) * share) {
            Vec3 p = root(box, burning.open.get(RANDOM.nextInt(faces)));
            FireFx.blockSmoke(p.x, p.y + 0.4, p.z, progress);
        }
    }

    /** One tick of charred ground smouldering; true when it is over. */
    private static boolean smoulder(ClientLevel level, BlockPos pos, int age) {
        float left = 1.0F - age / (float) SMOULDER_TICKS;
        if (left <= 0.0F || !level.getBlockState(pos.above()).isAir()) {
            return true;
        }
        double x = pos.getX() + RANDOM.nextDouble(), y = pos.getY() + 1.02, z = pos.getZ() + RANDOM.nextDouble();
        if (RANDOM.nextFloat() < 0.12F * left) {
            FireFx.blockEmber(x, y, z);
        } else if (RANDOM.nextFloat() < 0.15F * left) {
            FireFx.blockSmoke(x, y, z, 0.3F * left);
        }
        return false;
    }

    /** The crackling roar: one sound, at the middle of the burning blocks near enough to hear, louder the more burn. */
    private static void roar(ClientLevel level) {
        double x = 0.0, y = 0.0, z = 0.0;
        int count = 0;
        for (Burning burning : BURNING.values()) {
            if (heard(burning.pos)) {
                x += burning.pos.getX() + 0.5;
                y += burning.pos.getY() + 0.5;
                z += burning.pos.getZ() + 0.5;
                count++;
            }
        }
        if (count > 0 && (roar == null || roar.isStopped())) {
            roar = new Roar();
            Minecraft.getInstance().getSoundManager().play(roar);
        }
        if (roar != null) {
            roar.follow(count == 0 ? null : new Vec3(x / count, y / count, z / count), count);
        }
    }

    /** The faces of the block open to the air (their neighbour is not a full block). */
    private static List<Direction> openFaces(ClientLevel level, BlockPos pos) {
        List<Direction> open = new ArrayList<>(6);
        for (Direction direction : Direction.values()) {
            BlockPos next = pos.relative(direction);
            if (!level.getBlockState(next).isCollisionShapeFullBlock(level, next)) {
                open.add(direction);
            }
        }
        return open;
    }

    /** The block's outline in the world (a whole block if it has none). */
    private static AABB box(ClientLevel level, BlockPos pos, BlockState state) {
        VoxelShape shape = state.getShape(level, pos);
        AABB box = shape.isEmpty() ? new AABB(0.0, 0.0, 0.0, 1.0, 1.0, 1.0) : shape.bounds();
        return box.move(pos);
    }

    /** Where a flame roots on a face: on top it stands on it; on a side it rises against it; below it hangs under it. */
    private static Vec3 root(AABB box, Direction face) {
        double x = box.minX + RANDOM.nextDouble() * box.getXsize();
        double y = box.minY + RANDOM.nextDouble() * box.getYsize() * 0.7;
        double z = box.minZ + RANDOM.nextDouble() * box.getZsize();
        return switch (face) {
            case UP -> new Vec3(x, box.maxY + 0.01, z);
            case DOWN -> new Vec3(x, box.minY - 0.3, z);
            case NORTH -> new Vec3(x, y, box.minZ - 0.04);
            case SOUTH -> new Vec3(x, y, box.maxZ + 0.04);
            case WEST -> new Vec3(box.minX - 0.04, y, z);
            case EAST -> new Vec3(box.maxX + 0.04, y, z);
        };
    }

    /** {@code rate} flames a tick: its whole part, and one more by chance for the rest. */
    private static int count(float rate) {
        int whole = (int) rate;
        return whole + (RANDOM.nextFloat() < rate - whole ? 1 : 0);
    }

    private static boolean heard(BlockPos pos) {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(Vec3.atCenterOf(pos)) < HEAR_RANGE * HEAR_RANGE;
    }

    private static void play(SoundEvent sound, BlockPos pos, float volume, float pitch) {
        Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(sound, SoundSource.BLOCKS, volume, pitch,
                SoundInstance.createUnseededRandom(), pos));
    }

    /** The fire's crackling roar: follows the middle of what burns, and fades in and out with it. */
    private static final class Roar extends AbstractTickableSoundInstance {
        private Vec3 target;
        private int count;
        private float fade;

        Roar() {
            super(ModContent.LUMEN_BLOCK_BURN, SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
            looping = true;
            delay = 0;
            volume = 0.0F;
            pitch = 0.95F + random.nextFloat() * 0.1F;
        }

        void follow(Vec3 middle, int count) {
            if (middle != null) {
                target = middle;
            }
            this.count = count;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            fade = count > 0 ? Math.min(1.0F, fade + 0.1F) : fade - 0.05F;
            if (fade <= 0.0F && count == 0) {
                stop();
                return;
            }
            if (target != null) {
                x = target.x;
                y = target.y;
                z = target.z;
            }
            volume = Math.max(0.0F, fade) * Mth.clamp(0.35F + 0.04F * count, 0.35F, 1.4F);
        }
    }
}
