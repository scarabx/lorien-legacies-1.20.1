package net.scarab.lorienlegacies;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.EntityElytraEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.scarab.lorienlegacies.ability.Abilities;
import net.scarab.lorienlegacies.ability.Afflictions;
import net.scarab.lorienlegacies.ability.BlockFire;
import net.scarab.lorienlegacies.ability.Telekinesis;
import net.scarab.lorienlegacies.bestowal.Bestowal;
import net.scarab.lorienlegacies.bestowal.Watching;
import net.scarab.lorienlegacies.command.LegacyCommand;
import net.scarab.lorienlegacies.content.ModContent;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.flight.LegacyFlight;
import net.scarab.lorienlegacies.network.ServerNetwork;
import net.scarab.lorienlegacies.stamina.StaminaSettings;

/** Common start-up: content, packets, commands, and the events that keep a player's legacies with them. */
public class LorienLegacies implements ModInitializer {
    public static final String MOD_ID = "lorienlegacies";

    @Override
    public void onInitialize() {
        // the stamina settings: read now, and again whenever a world starts (a pack maker may have changed them)
        StaminaSettings.load();
        ServerLifecycleEvents.SERVER_STARTING.register(server -> StaminaSettings.load());
        ModContent.register();
        ServerNetwork.register();
        LegacyCommand.register();

        // vanilla makes a new player object on respawn and on the way back from the End
        ServerPlayerEvents.COPY_FROM.register((oldPlayer, newPlayer, alive) -> {
            Telekinesis.release(oldPlayer); // the old player object is done with: what it held falls
            Legacies.data(newPlayer).copyFrom(Legacies.data(oldPlayer), alive);
        });
        // the client makes a new player object on joining, respawning and changing dimension;
        // every player has Telekinesis from joining on (bestowal, as in the old mod)
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            Bestowal.giveTelekinesis(handler.player);
            ServerNetwork.sendData(handler.player);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> Telekinesis.release(handler.player));
        // a player coming into view: who holds what by Telekinesis, for the haze and the hum
        EntityTrackingEvents.START_TRACKING.register(Telekinesis::startedSeeing);
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> ServerNetwork.sendData(newPlayer));
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) -> ServerNetwork.sendData(player));

        ServerTickEvents.END_WORLD_TICK.register(BlockFire::tick);
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            server.getPlayerList().getPlayers().forEach(Bestowal::tick);
            Afflictions.tick(server);
            ServerNetwork.flush(server);
        });
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            // a hit an ability replaced (Cryokinesis's frost hit) does none of the game's own damage
            if (player instanceof ServerPlayer serverPlayer && entity instanceof LivingEntity target && Abilities.onAttack(serverPlayer, target)) {
                return InteractionResult.FAIL;
            }
            return InteractionResult.PASS;
        });
        // Ximic sees a blaze's fireball or a stray's arrow shot at you
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> Watching.spawned(entity));
        EntityElytraEvents.CUSTOM.register((entity, tickElytra) -> LegacyFlight.holdsSupermanPose(entity));
    }
}
