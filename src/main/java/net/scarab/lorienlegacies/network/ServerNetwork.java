package net.scarab.lorienlegacies.network;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.ability.Abilities;
import net.scarab.lorienlegacies.ability.Lumen;
import net.scarab.lorienlegacies.ability.Telekinesis;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.stamina.StaminaRules;

/** The server's side of the packets: receiving choices and clicks, and keeping each client's copy current. */
public final class ServerNetwork {
    /** Stamina changes smaller than this are not worth a packet (the bar is 182 pixels wide). */
    private static final float STAMINA_STEP = 0.05F;

    private ServerNetwork() {
    }

    public static void register() {
        ServerPlayNetworking.registerGlobalReceiver(Packets.Choose.TYPE, (packet, player, sender) -> {
            Ability ability = Ability.byId(packet.ability());
            if (ability != null) {
                player.server.execute(() -> Abilities.choose(player, ability));
            }
        });
        ServerPlayNetworking.registerGlobalReceiver(Packets.Click.TYPE, (packet, player, sender) ->
                player.server.execute(() -> Abilities.click(player, packet.right())));
        ServerPlayNetworking.registerGlobalReceiver(Packets.TelekinesisUse.TYPE, (packet, player, sender) ->
                player.server.execute(() -> Telekinesis.use(player, packet.action(), packet.entity())));
        ServerPlayNetworking.registerGlobalReceiver(Packets.Steer.TYPE, (packet, player, sender) ->
                player.server.execute(() -> Telekinesis.steer(player, packet.push(), packet.lift())));
        ServerPlayNetworking.registerGlobalReceiver(Packets.BothClick.TYPE, (packet, player, sender) ->
                player.server.execute(() -> Abilities.bothClick(player)));
        ServerPlayNetworking.registerGlobalReceiver(Packets.BurnBlock.TYPE, (packet, player, sender) ->
                player.server.execute(() -> Lumen.burnBlock(player, packet.pos(), Direction.from3DDataValue(packet.face()),
                        new Vec3(packet.x(), packet.y(), packet.z()))));
    }

    /** Sends the whole record now (join, respawn, dimension change). */
    public static void sendData(ServerPlayer player) {
        LegacyData data = Legacies.data(player);
        data.dirty = false;
        data.sentStamina = data.stamina();
        ServerPlayNetworking.send(player, new Packets.Sync(data.save()));
    }

    /** End of every server tick: sends each player whatever changed. */
    public static void flush(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            LegacyData data = Legacies.data(player);
            if (data.dirty) {
                sendData(player);
            } else if (Math.abs(data.stamina() - data.sentStamina) >= STAMINA_STEP
                    || (data.stamina() >= StaminaRules.MAX && data.sentStamina < StaminaRules.MAX)) {
                data.sentStamina = data.stamina();
                ServerPlayNetworking.send(player, new Packets.Stamina(data.stamina(), data.exhausted()));
            }
        }
    }
}
