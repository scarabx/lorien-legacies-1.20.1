package net.scarab.lorienlegacies.client.fire;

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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Blocks a fireball's blast set burning (piece 14), as this client sees them: the mod's own flames from each burning
 * block's open faces, embers and smoke; the block cracking apart over the second half of its burning, then bursting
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

    private static final class Burning {
        final BlockPos pos;
        final int ticks;
        final boolean chars;
        final int crackId;
        int age;
        int crack = -1;
        List<Direction> open = List.of();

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
        float scale = (float) Mth.clamp(Math.max(box.getXsize(), box.getZsize()), 0.4, 1.0);
        float flames = strength * share * (0.55F + 0.2F * faces);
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
