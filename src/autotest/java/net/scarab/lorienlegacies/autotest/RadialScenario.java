package net.scarab.lorienlegacies.autotest;

import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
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
 * letting go chooses, a left click chooses and stays open, only abilities are shown and never a legacy's
 * own icon (names read "Legacy: Ability"),
 * every legacy fits on one screen without icons touching, it fades in and out without holding up the
 * controls, every icon and the choose hum exist, and a chosen left-click ability fires on a left click
 * only while the menu is shut. Screenshots: radial_opening (mid-ripple), radial_hover, radial_all,
 * radial_one_ability (Novis), radial_exhausted.
 */
final class RadialScenario {
    /** Moves the menu's pointer back to the middle, on nothing, the way the mouse moves it. */
    private static void toCentre() {
        float before = RadialMenu.pointer().x;
        RadialMenu.onMouseMove(1.0, 0.0);
        org.joml.Vector2f p = RadialMenu.pointer();
        float speed = p.x - before;
        RadialMenu.onMouseMove(-p.x / speed, -p.y / speed);
    }

    private RadialScenario() {
    }

    private static RadialMenu.Entry entry(Minecraft mc, Ability ability) {
        return RadialMenu.layout(Legacies.data(mc.player)).entries().stream()
                .filter(e -> e.ability() == ability).findFirst().orElseThrow();
    }

    /**
     * Piece 4, abilities only: every ability of the player's legacies has exactly one icon, in the same
     * place as before (a passive on the inner circle, the rest on the outer), and no legacy has an icon
     * of its own except Ximic, which has no ability. Every icon is its ability's picture (which pictures
     * are their legacy's is checked by the art scenario); every ability is named "Legacy: Ability". Pointing: an inner icon answers on both circles, an outer icon on
     * the outer circle, and inside a legacy with no inner icon nothing answers.
     */
    private static void checkAbilitiesOnly(RadialMenu.Layout layout, LegacyData data, String who) {
        boolean once = true;
        for (Ability ability : Ability.values()) {
            List<RadialMenu.Entry> icons = layout.entries().stream().filter(e -> e.ability() == ability).toList();
            once &= icons.size() == (data.has(ability.legacy) ? 1 : 0)
                    && icons.stream().allMatch(e -> e.inner() == ability.isPassive());
        }
        check(who + ": every ability has exactly one icon, passives inside, the rest outside", once);
        List<RadialMenu.Entry> legacyIcons = layout.entries().stream().filter(e -> e.ability() == null && !e.locked()).toList();
        check(who + ": no legacy icon but Ximic's (" + legacyIcons.size() + ")", legacyIcons.size() == (data.has(Legacy.XIMIC) ? 1 : 0)
                && legacyIcons.stream().allMatch(e -> e.legacy() == Legacy.XIMIC));
        // piece 15: each legacy you do not have is one grey icon of its own on the inner circle
        boolean locked = true;
        for (Legacy legacy : Legacy.values()) {
            List<RadialMenu.Entry> grey = layout.entries().stream().filter(e -> e.locked() && e.legacy() == legacy).toList();
            locked &= grey.size() == (data.has(legacy) ? 0 : 1) && grey.stream().allMatch(e -> e.inner() && e.ability() == null
                    && e.icon().getPath().equals("dynamic/locked_" + legacy.id) && e.name().getString().equals(legacy.displayName().getString()));
        }
        check(who + ": each legacy you do not have is one grey icon on the inner circle, named as the legacy", locked);
        boolean looks = true;
        for (RadialMenu.Entry e : layout.entries()) {
            if (e.locked()) {
                continue;
            }
            looks &= e.icon().equals(e.ability() == null ? e.legacy().icon() : e.ability().icon())
                    && e.name().getString().equals(e.ability() == null ? e.legacy().displayName().getString()
                    : e.legacy().displayName().getString() + ": " + e.ability().displayName().getString());
        }
        check(who + ": every icon is its ability's picture (Ximic's its own); every name is \"Legacy: Ability\"", looks);
        boolean picks = true;
        for (RadialMenu.Group group : layout.groups()) {
            float middle = layout.startAngle() + (group.start() + group.span() / 2.0F) * layout.slotAngle();
            RadialMenu.Entry inside = RadialMenu.pick(layout, Math.cos(middle) * layout.innerRadius(), Math.sin(middle) * layout.innerRadius());
            picks &= inside == group.inner();
        }
        for (RadialMenu.Entry e : layout.entries()) {
            picks &= RadialMenu.pick(layout, Math.cos(e.angle()) * layout.outerRadius(), Math.sin(e.angle()) * layout.outerRadius()) == e;
        }
        check(who + ": pointing lands on the right icon, and on nothing inside a legacy with no inner icon", picks);
    }

    static void build() {
        step("radial: set up", 5, mc -> server(mc, (level, player) -> {
            buildRange(level, player, 12);
            LegacyData data = Legacies.data(player);
            for (Legacy legacy : List.of(Legacy.AVEX, Legacy.LUMEN, Legacy.NOVIS, Legacy.PONDUS, Legacy.TELEKINESIS, Legacy.STURMA)) {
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
            checkAbilitiesOnly(RadialMenu.layout(Legacies.data(mc.player)), Legacies.data(mc.player), "six legacies");
            RadialMenu.pointAt(entry(mc, Ability.LUMEN_PYROKINESIS));
            check("pointer on Pyrokinesis", RadialMenu.hovered() != null && RadialMenu.hovered().ability() == Ability.LUMEN_PYROKINESIS);
            check("its name above the menu is \"Lumen: Pyrokinesis\" (" + RadialMenu.hovered().name().getString() + ")",
                    RadialMenu.hovered().name().getString().equals("Lumen: Pyrokinesis"));
        });
        step("radial: look", 12, mc -> screenshot(mc, "radial_hover"));
        step("radial: let go", 0, mc -> LorienLegaciesClient.RADIAL_MENU.setDown(false));
        step("radial: letting go frees the controls at once", 0, mc -> {
            check("menu stops taking input the moment the key is let go", !RadialMenu.isOpen());
            check("...while it fades back into the centre", RadialMenu.isVisible());
        });
        step("radial: chosen", 5, mc -> {
            check("menu has faded out", !RadialMenu.isVisible());
            server(mc, (level, player) -> check("letting go chose Pyrokinesis", Legacies.data(player).isOn(Ability.LUMEN_PYROKINESIS)));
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
            // a right click on an icon shows how it is used (piece 18, the menu closes for it): on nothing it does nothing
            toCentre();
            RadialMenu.click(1);
            check("a right click on nothing does not close the menu (only letting go of R does)", RadialMenu.isOpen());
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

        // --- a one-ability legacy's icon uses its ability: Novis's turns invisibility on
        step("radial: open for Novis", 0, mc -> LorienLegaciesClient.RADIAL_MENU.setDown(true));
        step("radial: point at Novis", 2, mc -> {
            RadialMenu.Entry novis = entry(mc, Ability.NOVIS_INVISIBILITY);
            check("Novis is one icon on the outer circle, named \"Novis: Invisibility\" (" + novis.name().getString() + ")",
                    !novis.inner() && novis.name().getString().equals("Novis: Invisibility"));
            RadialMenu.pointAt(novis);
        });
        step("radial: let go on Novis", 1, mc -> LorienLegaciesClient.RADIAL_MENU.setDown(false));
        step("radial: invisible", 5, mc -> server(mc, (level, player) -> {
            check("choosing Novis's icon turned invisibility on", Legacies.data(player).isOn(Ability.NOVIS_INVISIBILITY));
            Legacies.data(player).setOn(Ability.NOVIS_INVISIBILITY, false);
        }));

        // --- a click ability fires only while the menu is shut (Fireball: a click conjures it on the hand)
        step("radial: attack with the menu open", 2, mc -> LorienLegaciesClient.RADIAL_MENU.setDown(true));
        step("radial: press attack", 1, mc -> mc.options.keyAttack.setDown(true));
        step("radial: release attack", 1, mc -> mc.options.keyAttack.setDown(false));
        step("radial: shut the menu on nothing", 3, mc -> {
            check("the pointer starts in the middle, on nothing", RadialMenu.hovered() == null);
            LorienLegaciesClient.RADIAL_MENU.setDown(false);
        });
        step("radial: no fireball from the open menu", 5, mc -> server(mc, (level, player) ->
                check("no fireball conjured while the menu was open", !Legacies.data(player).fireball.active())));
        step("radial: left click shoots", 1, mc -> mc.options.keyAttack.setDown(true));
        step("radial: release", 1, mc -> mc.options.keyAttack.setDown(false));
        step("radial: fireball out", 5, mc -> server(mc, (level, player) -> {
            check("a left click conjured a Lumen fireball", Legacies.data(player).fireball.active());
            check("it cost stamina (" + fmt(Legacies.data(player).stamina()) + ")", Legacies.data(player).stamina() < 96.0F);
            Legacies.data(player).fireball.cancel();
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
            checkAbilitiesOnly(layout, Legacies.data(mc.player), "every legacy");
            check("Accelix's icon is named \"Accelix: Superspeed\" (" + entry(mc, Ability.ACCELIX_SPEED).name().getString() + ")",
                    entry(mc, Ability.ACCELIX_SPEED).name().getString().equals("Accelix: Superspeed"));
            check("Noxen's icon is named \"Noxen: Night Vision\" (" + entry(mc, Ability.NOXEN_SIGHT).name().getString() + ")",
                    entry(mc, Ability.NOXEN_SIGHT).name().getString().equals("Noxen: Night Vision"));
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
        step("radial: point at Novis", 0, mc -> RadialMenu.pointAt(entry(mc, Ability.NOVIS_INVISIBILITY)));
        step("radial: one-ability screenshot", 10, mc -> screenshot(mc, "radial_one_ability"));
        step("radial: exhausted look", 2, mc -> server(mc, (level, player) -> {
            Legacies.data(player).setStamina(0.0F);
            Legacies.data(player).setExhausted(true);
        }));
        step("radial: exhausted screenshot", 10, mc -> {
            RadialMenu.pointAt(entry(mc, Ability.GLACEN_CRYOKINESIS));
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
