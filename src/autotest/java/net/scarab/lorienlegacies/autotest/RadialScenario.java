package net.scarab.lorienlegacies.autotest;

import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.phys.AABB;
import net.scarab.lorienlegacies.ability.Lumen;
import net.scarab.lorienlegacies.client.LorienLegaciesClient;
import net.scarab.lorienlegacies.client.radial.RadialMenu;
import net.scarab.lorienlegacies.content.ModContent;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;

import java.lang.reflect.Field;
import java.util.List;

import static net.scarab.lorienlegacies.autotest.LorienAutotest.*;

/**
 * The radial menu: holding the key opens it, the mouse steers its pointer (and not the camera),
 * letting go chooses, a left click chooses and stays open, every legacy fits on one screen without
 * icons touching, it fades in and out without holding up the controls, every icon and the choose hum
 * exist, and a chosen left-click ability fires on a left click only while the menu is shut.
 * Screenshots: radial_opening (mid-ripple), radial_hover, radial_all, radial_exhausted.
 */
final class RadialScenario {
    private RadialScenario() {
    }

    private static RadialMenu.Entry entry(Minecraft mc, Ability ability) {
        return RadialMenu.layout(Legacies.data(mc.player)).entries().stream()
                .filter(e -> e.ability() == ability && e.inner() == ability.isPassive()).findFirst().orElseThrow();
    }

    private static RadialMenu.Entry legacyEntry(Minecraft mc, Legacy legacy) {
        return RadialMenu.layout(Legacies.data(mc.player)).groups().stream()
                .filter(group -> group.legacy() == legacy).findFirst().orElseThrow().inner();
    }

    static void build() {
        step("radial: set up", 5, mc -> server(mc, (level, player) -> {
            buildRange(level, player, 12);
            LegacyData data = Legacies.data(player);
            for (Legacy legacy : List.of(Legacy.AVEX, Legacy.LUMEN, Legacy.PONDUS, Legacy.TELEKINESIS, Legacy.STURMA)) {
                data.add(legacy);
            }
        }));
        waitUntil("radial: legacies on the client", 200, mc -> Legacies.data(mc.player).has(Legacy.STURMA));

        // --- every icon is drawn, and the hum is there
        step("radial: icons and sound", 0, mc -> {
            for (Legacy legacy : Legacy.values()) {
                check("icon for " + legacy.id, mc.getResourceManager().getResource(legacy.icon()).isPresent());
            }
            for (Ability ability : Ability.values()) {
                check("icon for " + ability.id, mc.getResourceManager().getResource(ability.icon()).isPresent());
            }
            check("the choose hum is a registered sound", mc.getSoundManager().getSoundEvent(ModContent.MENU_CHOOSE.getLocation()) != null);
        });

        // --- hold the key, point, let go
        step("radial: hold the key", 0, mc -> LorienLegaciesClient.RADIAL_MENU.setDown(true));
        step("radial: mid-ripple", 1, mc -> screenshot(mc, "radial_opening"));
        step("radial: open", 1, mc -> {
            check("menu opens while the key is held", RadialMenu.isOpen());
            RadialMenu.pointAt(entry(mc, Ability.LUMEN_FIREBALL));
            check("pointer on Fireball", RadialMenu.hovered() != null && RadialMenu.hovered().ability() == Ability.LUMEN_FIREBALL);
        });
        step("radial: look", 12, mc -> screenshot(mc, "radial_hover"));
        step("radial: let go", 0, mc -> LorienLegaciesClient.RADIAL_MENU.setDown(false));
        step("radial: letting go frees the controls at once", 0, mc -> {
            check("menu stops taking input the moment the key is let go", !RadialMenu.isOpen());
            check("...while it fades back into the centre", RadialMenu.isVisible());
        });
        step("radial: chosen", 5, mc -> {
            check("menu has faded out", !RadialMenu.isVisible());
            server(mc, (level, player) -> check("letting go chose Fireball", Legacies.data(player).isOn(Ability.LUMEN_FIREBALL)));
        });

        // --- the mouse steers the pointer, not the camera
        step("radial: open again", 0, mc -> LorienLegaciesClient.RADIAL_MENU.setDown(true));
        step("radial: move the mouse", 2, mc -> {
            float yaw = mc.player.getYRot();
            float pitch = mc.player.getXRot();
            try {
                Field dx = MouseHandler.class.getDeclaredField("accumulatedDX");
                dx.setAccessible(true);
                dx.setDouble(mc.mouseHandler, 400.0);
            } catch (ReflectiveOperationException e) {
                fail("cannot reach MouseHandler.accumulatedDX: " + e);
            }
            mc.mouseHandler.turnPlayer();
            check("camera holds still while the menu is open", mc.player.getYRot() == yaw && mc.player.getXRot() == pitch);
            check("the mouse moved the pointer onto a diamond", RadialMenu.hovered() != null);
        });

        // --- left click chooses and stays open
        step("radial: left click Skin", 0, mc -> {
            RadialMenu.pointAt(entry(mc, Ability.PONDUS_SKIN));
            RadialMenu.click(0);
            check("menu stays open after a left click", RadialMenu.isOpen());
            RadialMenu.click(1);
            check("a right click does not close the menu (only letting go of R does)", RadialMenu.isOpen());
            RadialMenu.pointAt(entry(mc, Ability.PONDUS_INTANGIBILITY));
        });
        step("radial: let go on Intangibility", 2, mc -> LorienLegaciesClient.RADIAL_MENU.setDown(false));
        step("radial: two switches on", 5, mc -> server(mc, (level, player) -> {
            LegacyData data = Legacies.data(player);
            check("left click chose Impenetrable Skin", data.isOn(Ability.PONDUS_SKIN));
            check("letting go chose Intangibility", data.isOn(Ability.PONDUS_INTANGIBILITY));
            data.setOn(Ability.PONDUS_SKIN, false);
            data.setOn(Ability.PONDUS_INTANGIBILITY, false);
        }));

        // --- a click ability fires only while the menu is shut
        step("radial: attack with the menu open", 2, mc -> {
            LorienLegaciesClient.RADIAL_MENU.setDown(true);
            NUM.put("fireballs", 0.0);
        });
        step("radial: press attack", 1, mc -> mc.options.keyAttack.setDown(true));
        step("radial: release attack", 1, mc -> mc.options.keyAttack.setDown(false));
        step("radial: shut the menu on a label", 3, mc -> {
            RadialMenu.pointAt(legacyEntry(mc, Legacy.LUMEN)); // Lumen's own icon has no passive: choosing it does nothing
            LorienLegaciesClient.RADIAL_MENU.setDown(false);
        });
        step("radial: no fireball from the open menu", 5, mc -> server(mc, (level, player) ->
                check("no fireball while the menu was open", level.getEntitiesOfClass(SmallFireball.class, new AABB(player.blockPosition()).inflate(30)).isEmpty())));
        step("radial: left click shoots", 1, mc -> mc.options.keyAttack.setDown(true));
        step("radial: release", 1, mc -> mc.options.keyAttack.setDown(false));
        step("radial: fireball out", 5, mc -> server(mc, (level, player) -> {
            List<SmallFireball> fireballs = level.getEntitiesOfClass(SmallFireball.class, new AABB(player.blockPosition()).inflate(30));
            check("a left click shot a Lumen fireball", fireballs.stream().anyMatch(f -> f.getTags().contains(Lumen.FIREBALL_TAG)));
            check("it cost stamina (" + fmt(Legacies.data(player).stamina()) + ")", Legacies.data(player).stamina() < 96.0F);
            fireballs.forEach(f -> f.discard());
        }));

        // --- every legacy on one screen
        step("radial: every legacy", 0, mc -> server(mc, (level, player) -> {
            for (Legacy legacy : Legacy.values()) {
                Legacies.data(player).add(legacy);
            }
        }));
        waitUntil("radial: all on the client", 100, mc -> Legacies.data(mc.player).has(Legacy.XIMIC));
        step("radial: open with everything", 0, mc -> LorienLegaciesClient.RADIAL_MENU.setDown(true));
        step("radial: everything fits", 12, mc -> {
            RadialMenu.Layout layout = RadialMenu.layout(Legacies.data(mc.player));
            int abilities = (int) java.util.Arrays.stream(Ability.values()).count();
            check("every ability has a diamond (" + layout.entries().size() + ")", layout.entries().stream().filter(e -> e.ability() != null).count() == abilities);
            // the closest pair on each circle, against that circle's icon size plus a little room
            double closestInner = Double.MAX_VALUE;
            double closestOuter = Double.MAX_VALUE;
            for (RadialMenu.Entry a : layout.entries()) {
                for (RadialMenu.Entry b : layout.entries()) {
                    if (a != b && a.inner() == b.inner()) {
                        double gap = Math.hypot(a.x() - b.x(), a.y() - b.y());
                        if (a.inner()) {
                            closestInner = Math.min(closestInner, gap);
                        } else {
                            closestOuter = Math.min(closestOuter, gap);
                        }
                    }
                }
            }
            check("no two inner icons touch (closest " + fmt(closestInner) + ")", closestInner >= RadialMenu.INNER_SIZE + 2.0);
            check("no two outer icons touch (closest " + fmt(closestOuter) + ")", closestOuter >= RadialMenu.OUTER_SIZE + 2.0);
            RadialMenu.pointAt(entry(mc, Ability.PONDUS_INTANGIBILITY));
        });
        step("radial: everything, pointing", 10, mc -> screenshot(mc, "radial_all"));
        step("radial: exhausted look", 2, mc -> server(mc, (level, player) -> {
            Legacies.data(player).setStamina(0.0F);
            Legacies.data(player).setExhausted(true);
        }));
        step("radial: exhausted screenshot", 10, mc -> {
            RadialMenu.pointAt(legacyEntry(mc, Legacy.GLACEN));
            screenshot(mc, "radial_exhausted");
        });
        step("radial: close", 2, mc -> {
            LorienLegaciesClient.RADIAL_MENU.setDown(false);
            server(mc, (level, player) -> {
                Legacies.data(player).setStamina(100.0F);
                Legacies.data(player).setExhausted(false);
            });
        });
    }
}
