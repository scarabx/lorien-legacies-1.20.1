package net.scarab.lorienlegacies.client.light;

import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

/**
 * Light from Lumen's fire (piece 24; the user: "everything must make light. And the more dramatic, the more light ...
 * just around you. It shouldn't be better than night vision"). Every client tick each fire says where it is, how bright
 * (0 to 15, a torch is 14) and how far it reaches ({@link #add}); the blocks and mobs near it are lit as by a torch,
 * brightest at the fire and fading to nothing at its reach. Only on this client's picture: nothing is placed in the
 * world, nothing is sent (LevelRendererLightMixin raises the block light the game meshes blocks with,
 * EntityRendererLightMixin the light a mob is drawn with).
 * <p>
 * A fire's place is taken to its block and its brightness and reach to whole steps, so the lit blocks change only when
 * a fire crosses into another block, grows or dies a step: then the light map is built again (read by the chunk mesh
 * builders on their own threads, so it is replaced whole, never changed in place) and the block sections it touches
 * are redrawn.
 */
public final class FireLight {
    /** At most this many fires light things at once, those nearest the camera; none further than FAR. */
    private static final int MOST = 64;
    private static final double FAR = 96.0;
    /** A flash: a fireball's blast. */
    private static final List<Flash> FLASHES = new ArrayList<>();
    private static final List<Source> COLLECTING = new ArrayList<>();
    private static Set<Source> lit = Set.of();
    /** Block (BlockPos.asLong) to its light from fire, 1 to 15; replaced whole. */
    private static volatile Long2ByteOpenHashMap map = new Long2ByteOpenHashMap();

    /** A fire as it lights things: its block, its light there, how far it reaches (in half blocks). */
    private record Source(int x, int y, int z, int level, int halfBlocks) {
    }

    private static final class Flash {
        final Vec3 at;
        final float level;
        final float reach;
        final int ticks;
        int age;

        Flash(Vec3 at, float level, float reach, int ticks) {
            this.at = at;
            this.level = level;
            this.reach = reach;
            this.ticks = ticks;
        }
    }

    private FireLight() {
    }

    /** A fire at {@code (x, y, z)}: its light {@code level} there (0 to 15), none past {@code reach} blocks. While ticking. */
    public static void add(double x, double y, double z, float level, float reach) {
        int light = Math.min(15, Math.round(level));
        int half = Math.round(reach * 2.0F);
        if (light > 0 && half > 0) {
            COLLECTING.add(new Source(Mth.floor(x), Mth.floor(y), Mth.floor(z), light, half));
        }
    }

    public static void add(Vec3 at, float level, float reach) {
        add(at.x, at.y, at.z, level, reach);
    }

    /** A flash of {@code level} at {@code at}, reaching {@code reach} blocks, dying away over {@code ticks}. */
    public static void flash(Vec3 at, float level, float reach, int ticks) {
        FLASHES.add(new Flash(at, level, reach, ticks));
    }

    /** The light from fire at {@code pos}, 0 to 15. Any thread. */
    public static int at(BlockPos pos) {
        return at(pos.getX(), pos.getY(), pos.getZ());
    }

    /** The light from fire at block {@code (x, y, z)}, 0 to 15. Any thread. */
    public static int at(int x, int y, int z) {
        Long2ByteOpenHashMap now = map;
        return now.isEmpty() ? 0 : now.get(BlockPos.asLong(x, y, z));
    }

    /** {@code packed} light (block and sky) at {@code pos}, its block light raised to the fire's there where that is brighter. */
    public static int lit(int packed, BlockPos pos) {
        int fire = at(pos);
        return fire > LightTexture.block(packed) ? LightTexture.pack(fire, LightTexture.sky(packed)) : packed;
    }

    public static void clear() {
        FLASHES.clear();
        COLLECTING.clear();
        lit = Set.of();
        map = new Long2ByteOpenHashMap();
    }

    /**
     * End of every client tick, after every fire has moved on: {@code fires} adds them all ({@link #add}); then the light
     * map is built again where it changed.
     */
    public static void tick(Minecraft mc, Runnable fires) {
        ClientLevel level = mc.level;
        if (level == null) {
            if (!lit.isEmpty()) {
                clear();
            }
            return;
        }
        COLLECTING.clear();
        fires.run();
        Iterator<Flash> flashes = FLASHES.iterator();
        while (flashes.hasNext()) {
            Flash flash = flashes.next();
            float left = 1.0F - flash.age / (float) flash.ticks;
            add(flash.at, flash.level * left * Mth.sqrt(left), flash.reach);
            if (++flash.age >= flash.ticks) {
                flashes.remove();
            }
        }
        Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
        COLLECTING.removeIf(s -> camera.distanceToSqr(s.x + 0.5, s.y + 0.5, s.z + 0.5) > FAR * FAR);
        if (COLLECTING.size() > MOST) {
            COLLECTING.sort(Comparator.comparingDouble(s -> camera.distanceToSqr(s.x + 0.5, s.y + 0.5, s.z + 0.5)));
            COLLECTING.subList(MOST, COLLECTING.size()).clear();
        }
        Set<Source> now = new HashSet<>(COLLECTING);
        if (now.equals(lit)) {
            return;
        }
        LongOpenHashSet dirty = new LongOpenHashSet();
        for (Source s : lit) {
            if (!now.contains(s)) {
                touched(s, dirty);
            }
        }
        for (Source s : now) {
            if (!lit.contains(s)) {
                touched(s, dirty);
            }
        }
        lit = now;
        map = build(now);
        for (long section : dirty) {
            mc.levelRenderer.setSectionDirty(SectionPos.x(section), SectionPos.y(section), SectionPos.z(section));
        }
    }

    /** The light map of {@code sources}: each lights the blocks round it, fading to nothing at its reach; the brightest wins. */
    private static Long2ByteOpenHashMap build(Set<Source> sources) {
        Long2ByteOpenHashMap built = new Long2ByteOpenHashMap();
        for (Source s : sources) {
            float reach = s.halfBlocks / 2.0F;
            int r = Mth.ceil(reach);
            for (int dx = -r; dx <= r; dx++) {
                for (int dy = -r; dy <= r; dy++) {
                    for (int dz = -r; dz <= r; dz++) {
                        float d = Mth.sqrt(dx * dx + dy * dy + dz * dz);
                        int light = Math.round(s.level * (1.0F - d / reach));
                        if (light <= 0) {
                            continue;
                        }
                        long key = BlockPos.asLong(s.x + dx, s.y + dy, s.z + dz);
                        if (light > built.get(key)) {
                            built.put(key, (byte) light);
                        }
                    }
                }
            }
        }
        return built;
    }

    /** The block sections {@code s} lights, and those beside it (a block's faces take light from the blocks next to them). */
    private static void touched(Source s, LongOpenHashSet dirty) {
        int r = Mth.ceil(s.halfBlocks / 2.0F) + 1;
        for (int sx = SectionPos.blockToSectionCoord(s.x - r); sx <= SectionPos.blockToSectionCoord(s.x + r); sx++) {
            for (int sy = SectionPos.blockToSectionCoord(s.y - r); sy <= SectionPos.blockToSectionCoord(s.y + r); sy++) {
                for (int sz = SectionPos.blockToSectionCoord(s.z - r); sz <= SectionPos.blockToSectionCoord(s.z + r); sz++) {
                    dirty.add(SectionPos.asLong(sx, sy, sz));
                }
            }
        }
    }

    /** For the autotest: how many fires light things now. */
    public static int count() {
        return lit.size();
    }
}
