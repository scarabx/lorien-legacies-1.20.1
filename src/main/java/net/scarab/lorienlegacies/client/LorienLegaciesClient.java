package net.scarab.lorienlegacies.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.server.packs.PackType;
import net.scarab.lorienlegacies.client.bestowal.Stirring;
import net.scarab.lorienlegacies.client.tutorial.Hologram;
import net.scarab.lorienlegacies.client.fire.LumenClient;
import net.scarab.lorienlegacies.client.ice.GlacenClient;
import net.scarab.lorienlegacies.client.hand.HandEffects;
import net.scarab.lorienlegacies.client.body.OwnBody;
import net.scarab.lorienlegacies.client.radial.RadialMenu;
import net.scarab.lorienlegacies.content.ModContent;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.mixin.client.LocalPlayerAccessor;
import net.scarab.lorienlegacies.network.Packets;
import net.scarab.lorienlegacies.client.telekinesis.ClientTelekinesis;
import net.scarab.lorienlegacies.client.telekinesis.Haze;
import org.lwjgl.glfw.GLFW;

/** Client start-up: the radial menu key, the HUD, the renderers, and the client's copy of the legacy data. */
public class LorienLegaciesClient implements ClientModInitializer {
    public static final KeyMapping RADIAL_MENU = new KeyMapping("key.lorienlegacies.radial_menu", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_R, "key.categories.lorienlegacies");
    /** Your own body seen in first person, off and on (OwnBody, piece 21). */
    public static final KeyMapping FIRST_PERSON_BODY = new KeyMapping("key.lorienlegacies.first_person_body", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_B, "key.categories.lorienlegacies");

    @Override
    public void onInitializeClient() {
        KeyBindingHelper.registerKeyBinding(RADIAL_MENU);
        KeyBindingHelper.registerKeyBinding(FIRST_PERSON_BODY);
        OwnBody.load();
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new StaminaBarTexture());

        ClientPlayNetworking.registerGlobalReceiver(Packets.Sync.TYPE, (packet, player, sender) ->
                Legacies.data(player).load(packet.data()));
        ClientPlayNetworking.registerGlobalReceiver(Packets.Stamina.TYPE, (packet, player, sender) -> {
            LegacyData data = Legacies.data(player);
            data.setStamina(packet.stamina());
            data.setExhausted(packet.exhausted());
        });
        // overexertion's health is a cost, not a hit: the next health heard is set without the hurt shake
        ClientPlayNetworking.registerGlobalReceiver(Packets.Overexerted.TYPE, (packet, player, sender) ->
                ((LocalPlayerAccessor) player).lorienlegacies$setFlashOnSetHealth(false));

        ClientTickEvents.START_CLIENT_TICK.register(RadialMenu::takeVrPresses);
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            RadialMenu.tick(mc, RADIAL_MENU.isDown());
            while (FIRST_PERSON_BODY.consumeClick()) {
                OwnBody.toggle(mc);
            }
            ClientInput.tick(mc);
            StaminaHud.tick(mc);
            LumenClient.tick(mc);
            GlacenClient.tick(mc);
            Hologram.tick(mc);
            Stirring.tick(mc);
        });
        HudRenderCallback.EVENT.register((graphics, tickDelta) -> {
            StaminaHud.render(graphics);
            RadialMenu.render(graphics);
            Stirring.render(graphics, tickDelta);
        });

        EntityRendererRegistry.register(ModContent.THROWN_KINETIC_PROJECTILE, ThrownItemRenderer::new);
        LumenClient.init();
        GlacenClient.init();
        // Telekinesis's haze, after the fire and ice so it bends them too (piece 23)
        ClientTelekinesis.init();
        WorldRenderEvents.LAST.register(Haze::render);
        // the tutorial's hologram over the world (piece 15); then, in VR, what is on the hands and the menu in front of you
        Hologram.init();
        WorldRenderEvents.LAST.register(Hologram::render);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            Hologram.clear();
            Stirring.clear();
        });
        // a legacy stirring after a close call that gave nothing yet (piece 16)
        Stirring.init();
        WorldRenderEvents.LAST.register(Stirring::renderInVr);
        WorldRenderEvents.LAST.register(HandEffects::drawInVr);
        WorldRenderEvents.LAST.register(RadialMenu::renderInVr);
    }
}
