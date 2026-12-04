package net.scarab.lorienlegacies.autotest;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.scarab.lorienlegacies.client.StaminaBarTexture;
import net.scarab.lorienlegacies.client.StaminaHud;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;
import net.scarab.lorienlegacies.network.Packets;
import net.scarab.lorienlegacies.stamina.StaminaRules;

import static net.scarab.lorienlegacies.autotest.LorienAutotest.*;

/**
 * Stamina: drains only while a legacy works (Impenetrable Skin here), the bar appears the moment it
 * does, comes back after a pause, and at zero the player is exhausted (legacies stop) until it is back
 * to 20.
 */
final class StaminaScenario {
    private StaminaScenario() {
    }

    private static float serverStamina = -1.0F;

    static void build() {
        step("stamina: set up", 5, mc -> server(mc, (level, player) -> {
            buildRange(level, player, 8);
            Legacies.data(player).add(Legacy.PONDUS);
            player.getInventory().clearContent();
            player.getInventory().selected = 0;
        }));
        step("stamina: the bar is the experience bar, blue", 0, mc -> {
            AbstractTexture texture = mc.getTextureManager().getTexture(StaminaBarTexture.ID, null);
            check("bar made in game from the experience bar", texture instanceof DynamicTexture);
            if (texture instanceof DynamicTexture dynamic && dynamic.getPixels() != null) {
                NativeImage pixels = dynamic.getPixels();
                int full = pixels.getPixelRGBA(25, 7); // the full bar's middle row (ABGR)
                int r = full & 255;
                int g = (full >> 8) & 255;
                int b = (full >> 16) & 255;
                check("the full bar is blue (r " + r + " g " + g + " b " + b + ")", b > g && b > r);
                check("rounded ends kept, as on the experience bar", ((pixels.getPixelRGBA(0, 5) >>> 24) & 255) == 0);
            }
        });
        waitUntil("stamina: Pondus on the client, bar hidden while full", 200, mc ->
                Legacies.data(mc.player).has(Legacy.PONDUS) && StaminaHud.visibility() == 0.0F);
        step("stamina: nothing drains while nothing is on", 40, mc -> {
            check("idle: client bar full", Legacies.data(mc.player).stamina() >= StaminaRules.MAX);
            check("idle: bar hidden", StaminaHud.visibility() == 0.0F);
        });

        // --- switch Skin on through the real client packet
        step("stamina: switch Impenetrable Skin on", 0, mc -> ClientPlayNetworking.send(new Packets.Choose(Ability.PONDUS_SKIN.id)));
        waitUntil("stamina: bar appears as soon as Skin drains", 40, mc ->
                Legacies.data(mc.player).isOn(Ability.PONDUS_SKIN) && StaminaHud.visibility() > 0.99F);
        step("stamina: Skin drains", 60, mc -> {
            float stamina = Legacies.data(mc.player).stamina();
            check("Skin on: client stamina going down (" + fmt(stamina) + ")", stamina < StaminaRules.MAX - 1.0F && stamina > 90.0F);
            server(mc, (level, player) -> {
                float before = player.getHealth();
                boolean hurt = player.hurt(player.damageSources().generic(), 6.0F);
                check("Skin on: a hit is stopped", !hurt && player.getHealth() == before);
                NUM.put("afterHit", (double) Legacies.data(player).stamina());
            });
            screenshot(mc, "stamina_bar");
        });
        step("stamina: a stopped hit costs stamina", 2, mc -> server(mc, (level, player) -> {
            check("stopped hit: cost about 3 (" + fmt(NUM.get("afterHit")) + ")", NUM.get("afterHit") < 97.0);
        }));
        step("stamina: held item name moves up over the bar", 0, mc -> {
            server(mc, (level, player) -> player.getInventory().setItem(0, new ItemStack(Items.DIAMOND_SWORD)));
        });
        step("stamina: item name lift", 10, mc -> {
            check("held item name lifted while the bar shows (" + StaminaHud.itemNameLift() + " px)", StaminaHud.itemNameLift() > 0);
            screenshot(mc, "stamina_bar_item_name");
        });

        // --- switch it off: a pause, then stamina comes back
        step("stamina: switch Skin off", 0, mc -> ClientPlayNetworking.send(new Packets.Choose(Ability.PONDUS_SKIN.id)));
        step("stamina: remember", 5, mc -> server(mc, (level, player) -> serverStamina = Legacies.data(player).stamina()));
        step("stamina: no regaining during the pause", 15, mc -> server(mc, (level, player) ->
                check("pause: stamina not back yet", Legacies.data(player).stamina() <= serverStamina + 0.01F)));
        step("stamina: regaining after the pause", 60, mc -> server(mc, (level, player) ->
                check("regaining: stamina rising (" + fmt(serverStamina) + " to " + fmt(Legacies.data(player).stamina()) + ")",
                        Legacies.data(player).stamina() > serverStamina + 5.0F)));

        // --- exhaustion, at an empty bar (overexertion off: the overexertion scenario tests it)
        step("stamina: run out", 0, mc -> server(mc, (level, player) -> {
            overexertion(false);
            LegacyData data = Legacies.data(player);
            data.setStamina(0.4F);
            data.setOn(Ability.PONDUS_SKIN, true);
        }));
        waitUntil("stamina: exhausted", 40, mc -> Legacies.data(mc.player).exhausted());
        step("stamina: exhausted", 5, mc -> {
            check("exhausted: the bar shows", StaminaHud.visibility() > 0.99F);
            screenshot(mc, "stamina_exhausted");
            server(mc, (level, player) -> {
                check("exhausted: Skin is switched on but stops nothing", !Legacies.canUse(player)
                        && player.hurt(player.damageSources().generic(), 2.0F));
                Legacies.data(player).setStamina(19.0F);
            });
        });
        waitUntil("stamina: recovered at 20", 120, mc -> !Legacies.data(mc.player).exhausted());
        step("stamina: recovered", 5, mc -> server(mc, (level, player) -> {
            check("recovered: legacies work again", Legacies.canUse(player));
            check("recovered: Skin stops hits again", !player.hurt(player.damageSources().generic(), 2.0F));
            net.scarab.lorienlegacies.stamina.StaminaSettings.load();
            Legacies.data(player).setOn(Ability.PONDUS_SKIN, false);
            Legacies.data(player).setStamina(StaminaRules.MAX);
            player.setHealth(player.getMaxHealth());
        }));
        waitUntil("stamina: bar fades out when full", 120, mc -> StaminaHud.visibility() == 0.0F);
        step("stamina: creative costs nothing", 0, mc -> server(mc, (level, player) -> {
            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            Legacies.data(player).setOn(Ability.PONDUS_SKIN, true);
        }));
        step("stamina: creative", 40, mc -> server(mc, (level, player) -> {
            check("creative: Skin costs nothing", Legacies.data(player).stamina() >= StaminaRules.MAX);
            Legacies.data(player).setOn(Ability.PONDUS_SKIN, false);
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        }));
    }
}
