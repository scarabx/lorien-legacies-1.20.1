package net.scarab.lorienlegacies.network;

import net.fabricmc.fabric.api.networking.v1.FabricPacket;
import net.fabricmc.fabric.api.networking.v1.PacketType;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.scarab.lorienlegacies.LorienLegacies;

import java.util.List;

/**
 * The mod's packets. To the client: the data, and Lumen's fire (a player's cast, a burning hand, a burned
 * mob, the fire where a fireball ends). From the client: choices and clicks.
 */
public final class Packets {
    private Packets() {
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation(LorienLegacies.MOD_ID, path);
    }

    /** Server to client: the player's whole legacy record (LegacyData.save). */
    public record Sync(CompoundTag data) implements FabricPacket {
        public static final PacketType<Sync> TYPE = PacketType.create(id("sync"), buf -> new Sync(buf.readNbt()));

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeNbt(data);
        }

        @Override
        public PacketType<?> getType() {
            return TYPE;
        }
    }

    /** Server to client: stamina only, sent whenever it changes (often, so it is small). */
    public record Stamina(float stamina, boolean exhausted) implements FabricPacket {
        public static final PacketType<Stamina> TYPE = PacketType.create(id("stamina"), buf -> new Stamina(buf.readFloat(), buf.readBoolean()));

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeFloat(stamina);
            buf.writeBoolean(exhausted);
        }

        @Override
        public PacketType<?> getType() {
            return TYPE;
        }
    }

    /**
     * Server to client: a close call tried for a legacy and gave nothing yet; it stirs (piece 16). {@code stage} is
     * the tries that gave nothing since the last new legacy, 1 and up: the stirring grows with it.
     */
    public record Stir(String legacy, int stage) implements FabricPacket {
        public static final PacketType<Stir> TYPE = PacketType.create(id("stir"), buf -> new Stir(buf.readUtf(64), buf.readVarInt()));

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeUtf(legacy, 64);
            buf.writeVarInt(stage);
        }

        @Override
        public PacketType<?> getType() {
            return TYPE;
        }
    }

    /** Client to server: the player chose an ability on the radial menu (by its id). */
    public record Choose(String ability) implements FabricPacket {
        public static final PacketType<Choose> TYPE = PacketType.create(id("choose"), buf -> new Choose(buf.readUtf(64)));

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeUtf(ability, 64);
        }

        @Override
        public PacketType<?> getType() {
            return TYPE;
        }
    }

    /** Client to server: a left or right click for the chosen click ability. */
    public record Click(boolean right) implements FabricPacket {
        public static final PacketType<Click> TYPE = PacketType.create(id("click"), buf -> new Click(buf.readBoolean()));

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeBoolean(right);
        }

        @Override
        public PacketType<?> getType() {
            return TYPE;
        }
    }

    /** Server to client: where a player's fireball cast stands (FireballCast), sent when a click changes it; charge is how long the ball grew on the hand. */
    public record Cast(int player, byte phase, byte age, boolean throwQueued, boolean conjureQueued, byte charge, boolean stalled)
            implements FabricPacket {
        public static final PacketType<Cast> TYPE = PacketType.create(id("cast"), buf ->
                new Cast(buf.readVarInt(), buf.readByte(), buf.readByte(), buf.readBoolean(), buf.readBoolean(), buf.readByte(), buf.readBoolean()));

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(player);
            buf.writeByte(phase);
            buf.writeByte(age);
            buf.writeBoolean(throwQueued);
            buf.writeBoolean(conjureQueued);
            buf.writeByte(charge);
            buf.writeBoolean(stalled);
        }

        @Override
        public PacketType<?> getType() {
            return TYPE;
        }
    }

    /**
     * Server to client: a mob was burned (Incineration.ASH or MOLTEN), or NONE if it lived after all. A burning
     * hand's touch (Pyrokinesis) burns it from where it touched, (x, y, z) from the mob's position; a
     * fireball's burst all at once ({@code touched} false).
     */
    public record Incinerate(int entity, byte kind, boolean touched, float x, float y, float z) implements FabricPacket {
        public static final PacketType<Incinerate> TYPE = PacketType.create(id("incinerate"), buf ->
                new Incinerate(buf.readVarInt(), buf.readByte(), buf.readBoolean(), buf.readFloat(), buf.readFloat(), buf.readFloat()));

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(entity);
            buf.writeByte(kind);
            buf.writeBoolean(touched);
            buf.writeFloat(x);
            buf.writeFloat(y);
            buf.writeFloat(z);
        }

        @Override
        public PacketType<?> getType() {
            return TYPE;
        }
    }

    /** Server to client: a player's hand burns with Pyrokinesis, or has gone out (sent again every second while lit). */
    public record Hands(int player, boolean lit) implements FabricPacket {
        public static final PacketType<Hands> TYPE = PacketType.create(id("hands"), buf -> new Hands(buf.readVarInt(), buf.readBoolean()));

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(player);
            buf.writeBoolean(lit);
        }

        @Override
        public PacketType<?> getType() {
            return TYPE;
        }
    }

    /** Client to server: left and right click together, with Pyrokinesis chosen: Human Fireball on or off (piece 20). */
    public record Ignite() implements FabricPacket {
        public static final PacketType<Ignite> TYPE = PacketType.create(id("ignite"), buf -> new Ignite());

        @Override
        public void write(FriendlyByteBuf buf) {
        }

        @Override
        public PacketType<?> getType() {
            return TYPE;
        }
    }

    /** Client to server: the burning hand hits a block (piece 20) at (x, y, z), on its face {@code face}. */
    public record BurnBlock(BlockPos pos, byte face, float x, float y, float z) implements FabricPacket {
        public static final PacketType<BurnBlock> TYPE = PacketType.create(id("burn_block"), buf ->
                new BurnBlock(buf.readBlockPos(), buf.readByte(), buf.readFloat(), buf.readFloat(), buf.readFloat()));

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
            buf.writeByte(face);
            buf.writeFloat(x);
            buf.writeFloat(y);
            buf.writeFloat(z);
        }

        @Override
        public PacketType<?> getType() {
            return TYPE;
        }
    }

    /** Server to client: a player burns all over with Human Fireball, or has gone out (sent again every second while lit). */
    public record BodyFire(int player, boolean lit) implements FabricPacket {
        public static final PacketType<BodyFire> TYPE = PacketType.create(id("body_fire"), buf -> new BodyFire(buf.readVarInt(), buf.readBoolean()));

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(player);
            buf.writeBoolean(lit);
        }

        @Override
        public PacketType<?> getType() {
            return TYPE;
        }
    }

    /** Server to client: a player's burning hand touched something at (x, y, z): the fire creeps from the hand onto it. */
    public record Creep(int player, float x, float y, float z, boolean fromBody) implements FabricPacket {
        public static final PacketType<Creep> TYPE = PacketType.create(id("creep"), buf ->
                new Creep(buf.readVarInt(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readBoolean()));

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(player);
            buf.writeFloat(x);
            buf.writeFloat(y);
            buf.writeFloat(z);
            buf.writeBoolean(fromBody);
        }

        @Override
        public PacketType<?> getType() {
            return TYPE;
        }
    }

    /** Server to client: a fireball of this size (1 normal) ended here (Incineration.FX_*), flying along (dx, dy, dz). */
    public record LumenFx(byte kind, double x, double y, double z, float dx, float dy, float dz, float size) implements FabricPacket {
        public static final PacketType<LumenFx> TYPE = PacketType.create(id("lumen_fx"), buf ->
                new LumenFx(buf.readByte(), buf.readDouble(), buf.readDouble(), buf.readDouble(),
                        buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat()));

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeByte(kind);
            buf.writeDouble(x);
            buf.writeDouble(y);
            buf.writeDouble(z);
            buf.writeFloat(dx);
            buf.writeFloat(dy);
            buf.writeFloat(dz);
            buf.writeFloat(size);
        }

        @Override
        public PacketType<?> getType() {
            return TYPE;
        }
    }

    /**
     * Server to client: blocks a fireball's blast set burning caught now (piece 14, ability.BlockFire). Each burns
     * {@code ticks}, then chars ({@code chars}: the natural ground) or crumbles into ash; the client draws it all.
     */
    public record BlockBurns(List<Entry> entries) implements FabricPacket {
        public static final PacketType<BlockBurns> TYPE = PacketType.create(id("block_burns"), buf ->
                new BlockBurns(buf.readList(b -> new Entry(b.readBlockPos(), b.readVarInt(), b.readBoolean()))));

        public record Entry(BlockPos pos, int ticks, boolean chars) {
        }

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeCollection(entries, (b, entry) -> {
                b.writeBlockPos(entry.pos());
                b.writeVarInt(entry.ticks());
                b.writeBoolean(entry.chars());
            });
        }

        @Override
        public PacketType<?> getType() {
            return TYPE;
        }
    }
}
