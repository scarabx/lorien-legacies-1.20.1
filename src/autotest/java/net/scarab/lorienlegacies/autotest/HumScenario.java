package net.scarab.lorienlegacies.autotest;

import net.minecraft.client.Minecraft;
import net.minecraft.util.RandomSource;
import net.scarab.lorienlegacies.client.LorienLegaciesClient;
import net.scarab.lorienlegacies.client.radial.RadialMenu;
import net.scarab.lorienlegacies.content.ModContent;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;

import java.util.ArrayList;
import java.util.List;

import static net.scarab.lorienlegacies.autotest.LorienAutotest.*;

/**
 * The radial menu's hum (the user, 4 Dec 2026): it hums when the menu opens, when it closes on nothing
 * (a touch lower), and once - not twice - when letting go on an icon chooses it; it plays at 0.35 volume.
 * Counted with a sound listener, which hears sounds even in a muted test game.
 */
final class HumScenario {
    /** Pitches of every menu hum played since the last clear. */
    private static final List<Float> HUMS = new ArrayList<>();
    private static boolean listening;

    private HumScenario() {
    }

    private static boolean near(float a, float b) {
        return Math.abs(a - b) <= 0.04F;
    }

    static void build() {
        step("hum: set up", 5, mc -> {
            if (!listening) {
                listening = true;
                mc.getSoundManager().addListener((sound, events) -> {
                    if (sound.getLocation().equals(ModContent.MENU_CHOOSE.getLocation())) {
                        HUMS.add(sound.getPitch());
                    }
                });
            }
            server(mc, (level, player) -> {
                buildRange(level, player, 6);
                Legacies.data(player).add(Legacy.LUMEN);
            });
        });
        waitUntil("hum: Lumen on the client", 200, mc -> Legacies.data(mc.player).has(Legacy.LUMEN));
        step("hum: louder", 0, mc -> {
            float volume = mc.getSoundManager().getSoundEvent(ModContent.MENU_CHOOSE.getLocation())
                    .getSound(RandomSource.create()).getVolume().sample(RandomSource.create());
            check("the hum plays at 0.35 volume (" + fmt(volume) + ")", Math.abs(volume - 0.35F) < 0.001F);
            HUMS.clear();
        });

        step("hum: open", 0, mc -> LorienLegaciesClient.RADIAL_MENU.setDown(true));
        step("hum: opened", 3, mc -> {
            check("the menu is open", RadialMenu.isOpen());
            check("opening hums once (" + HUMS + ")", HUMS.size() == 1 && near(HUMS.get(0), 1.0F));
            check("the pointer rests on nothing", RadialMenu.hovered() == null);
        });
        step("hum: close on nothing", 0, mc -> LorienLegaciesClient.RADIAL_MENU.setDown(false));
        step("hum: closed", 3, mc -> {
            check("the menu is shut", !RadialMenu.isOpen());
            check("closing on nothing hums once, a touch lower (" + HUMS + ")", HUMS.size() == 2 && near(HUMS.get(1), 0.9F));
            HUMS.clear();
        });

        step("hum: open again", 0, mc -> LorienLegaciesClient.RADIAL_MENU.setDown(true));
        step("hum: point at Fireball", 3, mc -> RadialMenu.pointAt(RadialMenu.layout(Legacies.data(mc.player)).entries().stream()
                .filter(e -> e.ability() == Ability.LUMEN_PYROKINESIS).findFirst().orElseThrow()));
        step("hum: let go on Fireball", 1, mc -> LorienLegaciesClient.RADIAL_MENU.setDown(false));
        step("hum: chosen", 5, mc -> {
            check("opening and letting go on an icon: two hums, not three (" + HUMS + ")",
                    HUMS.size() == 2 && near(HUMS.get(0), 1.0F) && near(HUMS.get(1), 1.0F));
            server(mc, (level, player) -> check("letting go chose Pyrokinesis", Legacies.data(player).isOn(Ability.LUMEN_PYROKINESIS)));
        });
    }
}
