package net.scarab.lorienlegacies.client.fire;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.scarab.lorienlegacies.ability.HandCast;
import net.scarab.lorienlegacies.client.hand.HandEffects;
import net.scarab.lorienlegacies.client.light.FireLight;
import net.scarab.lorienlegacies.content.LumenFireball;
import net.scarab.lorienlegacies.content.ModContent;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.network.Packets;
import org.joml.Vector3f;

/** Lumen's fire on the client (piece 5): wiring for the hand (Pyrokinesis: the burning hand and the fireball), the whole body burning (Human Fireball), the flight, the burned bodies and the sounds. */
public final class LumenClient {
    private LumenClient() {
    }

    public static void init() {
        CoreShaderRegistrationCallback.EVENT.register(FireRender::registerShaders);
        // the ball in flight is drawn with the rest of the fire, after the translucent pass (FireFx.render)
        EntityRendererRegistry.register(ModContent.LUMEN_FIREBALL, NoopRenderer::new);
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
            if (renderer instanceof PlayerRenderer player) {
                helper.register(new HandFire.Layer(player));
                helper.register(new BodyFire.Layer(player));
            }
        });

        HandEffects.register(new HandFire());

        ClientPlayNetworking.registerGlobalReceiver(Packets.Cast.TYPE, (packet, player, sender) -> {
            Entity entity = player.level().getEntity(packet.player());
            if (entity instanceof Player caster) {
                // a fireball's, or Glacen's icicles' (client.ice.GlacenClient)
                HandCast cast = packet.which() == Packets.Cast.ICICLES ? Legacies.data(caster).icicles : Legacies.data(caster).fireball;
                cast.set(HandCast.Phase.of(packet.phase()), packet.age(), packet.throwQueued(), packet.conjureQueued(), packet.charge(),
                        packet.stalled());
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(Packets.Incinerate.TYPE, (packet, player, sender) -> {
            if (player.level().getEntity(packet.entity()) instanceof LivingEntity body) {
                FireFx.burned(body, packet.kind(), packet.touched() ? new Vector3f(packet.x(), packet.y(), packet.z()) : null);
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(Packets.Hands.TYPE, (packet, player, sender) -> {
            if (player.level().getEntity(packet.player()) instanceof Player burning) {
                Legacies.data(burning).burningHand = packet.lit();
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(Packets.BodyFire.TYPE, (packet, player, sender) -> {
            if (player.level().getEntity(packet.player()) instanceof Player burning) {
                Legacies.data(burning).humanFireball = packet.lit();
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(Packets.Creep.TYPE, (packet, player, sender) -> {
            if (player.level().getEntity(packet.player()) instanceof Player toucher) {
                FireFx.creep(toucher, new Vec3(packet.x(), packet.y(), packet.z()), packet.fromBody());
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(Packets.BlockBurns.TYPE, (packet, player, sender) -> BlockFlames.caught(packet.entries()));
        ClientPlayNetworking.registerGlobalReceiver(Packets.LumenFx.TYPE, (packet, player, sender) ->
                FireFx.ended(packet.kind(), new Vec3(packet.x(), packet.y(), packet.z()), new Vec3(packet.dx(), packet.dy(), packet.dz()),
                        packet.size()));

        LumenFireball.clientSpawned = HandFire::fireballSpawned;
        LumenFireball.clientTick = ball -> {
            FireFx.trail(ball);
            FireSounds.fly(ball);
        };
        // Drawn last, after the clouds and the rain: clouds then hide fire behind them instead of cutting
        // through it, and with Fabulous graphics water behind a fireball no longer covers it (notes.md).
        WorldRenderEvents.LAST.register(FireFx::render);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            FireFx.clear();
            FireSounds.clear();
            BlockFlames.clear();
            FireLight.clear();
        });
    }

    /** End of every client tick. */
    public static void tick(Minecraft mc) {
        if (mc.level == null || mc.isPaused()) {
            return;
        }
        for (Player player : mc.level.players()) {
            HandFire.tick(player);
            BodyFire.tick(player);
            FireSounds.hover(player);
        }
        BodyFire.tickCamera(mc);
        FireFx.tick(mc.level);
        BlockFlames.tick(mc.level);
        ClientLevel level = mc.level;
        FireLight.tick(mc, () -> LumenLight.fires(level));
    }
}
