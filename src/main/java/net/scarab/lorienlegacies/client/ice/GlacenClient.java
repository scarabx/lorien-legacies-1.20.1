package net.scarab.lorienlegacies.client.ice;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.client.hand.HandEffects;
import net.scarab.lorienlegacies.content.GlacenIcicle;
import net.scarab.lorienlegacies.content.ModContent;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.network.Packets;
import org.joml.Vector3f;

/**
 * Glacen's ice on the client (Cryokinesis, piece 22): wiring for the frost hand and its icicles (HandFrost), the
 * icicles in flight, the ice that encases, shatters and impales (IceFx). Packets.Cast for the icicles comes in through
 * LumenClient's receiver, which hands each cast to its own (Packets.Cast.which).
 */
public final class GlacenClient {
    private GlacenClient() {
    }

    public static void init() {
        // the icicle in flight is drawn with the rest of the ice, after the world (IceFx.render)
        EntityRendererRegistry.register(ModContent.GLACEN_ICICLE, NoopRenderer::new);
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof PlayerRenderer player) {
                helper.register(new HandFrost.Layer(player));
            }
        });
        HandEffects.register(new HandFrost());

        ClientPlayNetworking.registerGlobalReceiver(Packets.Frost.TYPE, (packet, player, sender) -> {
            if (player.level().getEntity(packet.player()) instanceof Player frosted) {
                Legacies.data(frosted).frostHand = packet.on();
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(Packets.Encase.TYPE, (packet, player, sender) -> {
            if (player.level().getEntity(packet.entity()) instanceof LivingEntity entity) {
                IceFx.encase(entity, packet.ticks(), new Vector3f(packet.x(), packet.y(), packet.z()), packet.from());
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(Packets.Shatter.TYPE, (packet, player, sender) -> {
            if (player.level().getEntity(packet.entity()) instanceof LivingEntity entity) {
                IceFx.shatter(entity);
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(Packets.Impale.TYPE, (packet, player, sender) -> {
            if (player.level().getEntity(packet.entity()) instanceof LivingEntity entity && !packet.spikes().isEmpty()) {
                IceFx.impale(entity, packet.held(), packet.spikes());
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(Packets.IceFx.TYPE, (packet, player, sender) ->
                IceFx.fx(packet.kind(), new Vec3(packet.x(), packet.y(), packet.z()), new Vec3(packet.dx(), packet.dy(), packet.dz()), packet.size(),
                        packet.from()));

        GlacenIcicle.clientSpawned = HandFrost::icicleSpawned;
        GlacenIcicle.clientTick = IceFx::trail;
        // after Lumen's fire (registered before this): ice and frost over it
        WorldRenderEvents.LAST.register(IceFx::render);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> IceFx.clear());
    }

    /** End of every client tick. */
    public static void tick(Minecraft mc) {
        if (mc.level == null || mc.isPaused()) {
            return;
        }
        for (Player player : mc.level.players()) {
            HandFrost.tick(player);
        }
        IceFx.tick(mc.level);
    }
}
