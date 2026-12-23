package net.scarab.lorienlegacies.autotest;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.scarab.lorienlegacies.ability.FireballCast;
import net.scarab.lorienlegacies.content.LumenFireball;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;

import java.util.List;

import static net.scarab.lorienlegacies.autotest.LorienAutotest.*;

/**
 * The fire on the hand and the ball, redrawn as flowing flame (piece 7): one shot every tick of the conjure
 * and the pop (the covering spreading from the wrist over the whole hand, then drawing into the ball), the
 * ball hovering (first person, third person from the front and from behind), and the ball in flight seen
 * from the side, its flame leaning back. Screenshots go to run-autotest/screenshots/handfire_*.
 */
final class HandFireScenario {
    private HandFireScenario() {
    }

    private static FireballCast clientCast(Minecraft mc) {
        return Legacies.data(mc.player).fireball;
    }

    private static FireballCast serverCast(ServerPlayer player) {
        return Legacies.data(player).fireball;
    }

    private static void click(String name) {
        step(name + ": press", 0, mc -> mc.options.keyAttack.setDown(true));
        step(name + ": release", 1, mc -> mc.options.keyAttack.setDown(false));
    }

    static void build() {
        step("handfire: set up", 5, mc -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui = false; // F1 would hide the hand too
            server(mc, (level, player) -> {
                buildRange(level, player, 24);
                LegacyData data = Legacies.data(player);
                data.add(Legacy.LUMEN);
                data.setOn(Ability.LUMEN_PYROKINESIS, true);
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            });
        });
        waitUntil("handfire: Pyrokinesis chosen on the client", 200, mc -> Legacies.data(mc.player).isOn(Ability.LUMEN_PYROKINESIS));

        // --- the conjure and the pop, a shot every tick, named by the phase and its tick
        step("handfire: conjure: press", 0, mc -> mc.options.keyAttack.setDown(true));
        for (int i = 0; i < 14; i++) {
            int shot = i;
            step("handfire: conjure shot " + i, 0, mc -> {
                if (shot == 1) {
                    mc.options.keyAttack.setDown(false);
                }
                FireballCast cast = clientCast(mc);
                screenshot(mc, String.format("handfire_1_%02d_%s%02d", shot, cast.phase().name().toLowerCase(), cast.age()));
            });
        }
        waitUntil("handfire: hovering", 20, mc -> clientCast(mc).phase() == FireballCast.Phase.HOVER);
        step("handfire: the conjure went through", 0, mc -> server(mc, (level, player) -> {
            check("the ball hovers on the server (" + serverCast(player).phase() + ")", serverCast(player).phase() == FireballCast.Phase.HOVER);
            check("nothing was thrown", level.getEntitiesOfClass(LumenFireball.class, new AABB(player.blockPosition()).inflate(40)).isEmpty());
        }));

        // --- the ball hovering: first person, a few ticks apart (its flame flows), then third person
        step("handfire: hover shot 1", 1, mc -> screenshot(mc, "handfire_2_hover_a"));
        step("handfire: hover shot 2", 3, mc -> screenshot(mc, "handfire_2_hover_b"));
        step("handfire: hover shot 3", 3, mc -> screenshot(mc, "handfire_2_hover_c"));
        step("handfire: third person front", 0, mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        step("handfire: third person front shot", 3, mc -> screenshot(mc, "handfire_3_third_person_front"));
        step("handfire: third person back", 0, mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        step("handfire: third person back shot", 3, mc -> screenshot(mc, "handfire_3_third_person_back"));
        step("handfire: first person again", 0, mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));

        // --- thrown: its flight from the side
        click("handfire: throw");
        waitUntil("handfire: it flies", 30, mc -> !mc.level.getEntitiesOfClass(LumenFireball.class, new AABB(mc.player.blockPosition()).inflate(60)).isEmpty());
        step("handfire: watch from the side", 0, mc -> {
            mc.options.hideGui = true;
            server(mc, (level, player) -> {
                player.getAbilities().mayfly = true;
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
                List<LumenFireball> balls = level.getEntitiesOfClass(LumenFireball.class, new AABB(player.blockPosition()).inflate(60));
                if (!balls.isEmpty()) {
                    LumenFireball ball = balls.get(0);
                    // ahead of it and off to its side, looking back at where it will be
                    player.connection.teleport(ball.getX() + 7.0, ball.getY(), ball.getZ() + 14.0, 90.0F, 0.0F);
                }
            });
        });
        step("handfire: flight shot 1", 2, mc -> screenshot(mc, "handfire_4_flight_a"));
        step("handfire: flight shot 2", 1, mc -> screenshot(mc, "handfire_4_flight_b"));
        step("handfire: flight shot 3", 1, mc -> screenshot(mc, "handfire_4_flight_c"));
        step("handfire: done", 0, mc -> {
            mc.options.hideGui = false;
            server(mc, (level, player) -> {
                player.getAbilities().flying = false;
                player.getAbilities().mayfly = false;
                player.onUpdateAbilities();
            });
        });
    }
}
