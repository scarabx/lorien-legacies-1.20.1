package net.scarab.lorienlegacies.network;

import net.fabricmc.fabric.api.networking.v1.FabricPacket;
import net.fabricmc.fabric.api.networking.v1.PacketType;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.LorienLegacies;

import java.util.List;

/**
 * The mod's packets. To the client: the data, Lumen's fire (a player's cast, a burning hand, a burned mob, the fire
 * where a fireball ends), Glacen's ice (the frost hand, an encased, shattered or impaled mob, where an icicle
 * ends) and Telekinesis (who holds what, a stopped hit). From the client: choices, clicks and Telekinesis's steering.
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

    /**
     * Server to client: overexertion is about to lower your health within half a second of its last shake, so the
     * client sets the next health it hears without starting the hurt shake again (28 Dec 2026).
     */
    public record Overexerted() implements FabricPacket {
        public static final PacketType<Overexerted> TYPE = PacketType.create(id("overexerted"), buf -> new Overexerted());

        @Override
        public void write(FriendlyByteBuf buf) {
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

    /**
     * Client to server: Telekinesis's right click (piece 23). {@link #GRAB} what the client aimed at (its id: in VR the
     * controller aims, which only the client knows), {@link #RELEASE} what is held, or {@link #DEFLECT}: raise the guard.
     */
    public record TelekinesisUse(byte action, int entity) implements FabricPacket {
        public static final byte GRAB = 0;
        public static final byte RELEASE = 1;
        public static final byte DEFLECT = 2;
        public static final PacketType<TelekinesisUse> TYPE = PacketType.create(id("telekinesis_use"), buf ->
                new TelekinesisUse(buf.readByte(), buf.readVarInt()));

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeByte(action);
            buf.writeVarInt(entity);
        }

        @Override
        public PacketType<?> getType() {
            return TYPE;
        }
    }

    /** Client to server, each tick something is held and moved: blocks pushed away (negative: pulled in), notches lifted. */
    public record Steer(float push, float lift) implements FabricPacket {
        public static final PacketType<Steer> TYPE = PacketType.create(id("steer"), buf -> new Steer(buf.readFloat(), buf.readFloat()));

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeFloat(push);
            buf.writeFloat(lift);
        }

        @Override
        public PacketType<?> getType() {
            return TYPE;
        }
    }

    /** Server to client: {@code holder} now holds {@code entity} by Telekinesis (-1: let go). For the haze and the hum. */
    public record Hold(int holder, int entity) implements FabricPacket {
        public static final PacketType<Hold> TYPE = PacketType.create(id("hold"), buf -> new Hold(buf.readVarInt(), buf.readVarInt()));

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(holder);
            buf.writeVarInt(entity);
        }

        @Override
        public PacketType<?> getType() {
            return TYPE;
        }
    }

    /** Server to client: Deflect stopped a hit on {@code player}; the air ripples at (x, y, z), between them and it. */
    public record Deflected(int player, float x, float y, float z) implements FabricPacket {
        public static final PacketType<Deflected> TYPE = PacketType.create(id("deflected"), buf ->
                new Deflected(buf.readVarInt(), buf.readFloat(), buf.readFloat(), buf.readFloat()));

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(player);
            buf.writeFloat(x);
            buf.writeFloat(y);
            buf.writeFloat(z);
        }

        @Override
        public PacketType<?> getType() {
            return TYPE;
        }
    }

    /**
     * Server to client: where a player's cast on the hand stands (HandCast: {@link #FIREBALL} or {@link #ICICLES}), sent
     * when a click changes it; charge is how long it grew on the hand.
     */
    public record Cast(int player, byte which, byte phase, byte age, boolean throwQueued, boolean conjureQueued, byte charge, boolean stalled)
            implements FabricPacket {
        public static final byte FIREBALL = 0;
        public static final byte ICICLES = 1;
        public static final PacketType<Cast> TYPE = PacketType.create(id("cast"), buf ->
                new Cast(buf.readVarInt(), buf.readByte(), buf.readByte(), buf.readByte(), buf.readBoolean(), buf.readBoolean(), buf.readByte(),
                        buf.readBoolean()));

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(player);
            buf.writeByte(which);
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

    /**
     * Client to server: left and right click together. With Pyrokinesis chosen, Human Fireball on or off (piece 20); with
     * Cryokinesis, the mob looked at is impaled (piece 22).
     */
    public record BothClick() implements FabricPacket {
        public static final PacketType<BothClick> TYPE = PacketType.create(id("both_click"), buf -> new BothClick());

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

    /** Server to client: a player's hand is covered in frost with Cryokinesis, or it has gone (sent again every second while on). */
    public record Frost(int player, boolean on) implements FabricPacket {
        public static final PacketType<Frost> TYPE = PacketType.create(id("frost"), buf -> new Frost(buf.readVarInt(), buf.readBoolean()));

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(player);
            buf.writeBoolean(on);
        }

        @Override
        public PacketType<?> getType() {
            return TYPE;
        }
    }

    /**
     * Server to client: Glacen's ice (ability.Freezing). {@code ticks} above 0: the entity is encased that long, the ice
     * growing over it from (x, y, z), from its position, where player {@code from}'s frost hand touched it (its cloud
     * reaching there from the hand); 0: it thawed, the ice falls away; -1: the ice broke and it is free.
     */
    public record Encase(int entity, int ticks, float x, float y, float z, int from) implements FabricPacket {
        public static final PacketType<Encase> TYPE = PacketType.create(id("encase"), buf ->
                new Encase(buf.readVarInt(), buf.readVarInt(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readVarInt()));

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(entity);
            buf.writeVarInt(ticks);
            buf.writeFloat(x);
            buf.writeFloat(y);
            buf.writeFloat(z);
            buf.writeVarInt(from);
        }

        @Override
        public PacketType<?> getType() {
            return TYPE;
        }
    }

    /**
     * Server to client: the ice round a mob shatters (Freezing). An encased mob shatters with it and is gone; an impaled
     * one's spikes shatter and its body falls.
     */
    public record Shatter(int entity) implements FabricPacket {
        public static final PacketType<Shatter> TYPE = PacketType.create(id("shatter"), buf -> new Shatter(buf.readVarInt()));

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(entity);
        }

        @Override
        public PacketType<?> getType() {
            return TYPE;
        }
    }

    /**
     * Server to client: spikes of ice burst from the ground through an entity (Freezing.impale), each from its foot to
     * its tip through {@code pierce}; {@code held}: it died and hangs on them.
     */
    public record Impale(int entity, boolean held, List<Entry> spikes) implements FabricPacket {
        public static final PacketType<Impale> TYPE = PacketType.create(id("impale"), buf ->
                new Impale(buf.readVarInt(), buf.readBoolean(), buf.readList(b -> new Entry(vec(b), vec(b), b.readFloat(), vec(b), b.readByte()))));

        /** One spike; {@code part} is Freezing.Part's ordinal. */
        public record Entry(Vec3 base, Vec3 tip, float radius, Vec3 pierce, byte part) {
        }

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeVarInt(entity);
            buf.writeBoolean(held);
            buf.writeCollection(spikes, (b, spike) -> {
                vec(b, spike.base());
                vec(b, spike.tip());
                b.writeFloat(spike.radius());
                vec(b, spike.pierce());
                b.writeByte(spike.part());
            });
        }

        @Override
        public PacketType<?> getType() {
            return TYPE;
        }
    }

    /**
     * Server to client: something of Glacen's ice to draw at (x, y, z) (client.ice.IceFx: a burst of frost, an icicle
     * shattering on a block or piercing a mob), moving along (dx, dy, dz), {@code size} across; {@code from}: the player
     * whose frost hand reached there, or -1.
     */
    public record IceFx(byte kind, double x, double y, double z, float dx, float dy, float dz, float size, int from) implements FabricPacket {
        public static final byte FROST_BURST = 0;
        public static final byte ICICLE_SHATTER = 1;
        public static final byte ICICLE_PIERCE = 2;
        public static final PacketType<IceFx> TYPE = PacketType.create(id("ice_fx"), buf ->
                new IceFx(buf.readByte(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
                        buf.readFloat(), buf.readVarInt()));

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
            buf.writeVarInt(from);
        }

        @Override
        public PacketType<?> getType() {
            return TYPE;
        }
    }

    private static Vec3 vec(FriendlyByteBuf buf) {
        return new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
    }

    private static void vec(FriendlyByteBuf buf, Vec3 v) {
        buf.writeDouble(v.x);
        buf.writeDouble(v.y);
        buf.writeDouble(v.z);
    }
}
