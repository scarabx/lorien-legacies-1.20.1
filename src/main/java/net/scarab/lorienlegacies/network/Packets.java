package net.scarab.lorienlegacies.network;

import net.fabricmc.fabric.api.networking.v1.FabricPacket;
import net.fabricmc.fabric.api.networking.v1.PacketType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.scarab.lorienlegacies.LorienLegacies;

/** The mod's four packets. Two go to the client (the data), two come from it (choices and clicks). */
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
}
