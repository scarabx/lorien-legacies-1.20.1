package net.scarab.lorienlegacies.autotest;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.block.Blocks;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.flight.LegacyFlight;
import net.scarab.lorienlegacies.legacy.Ability;
import net.scarab.lorienlegacies.legacy.Legacy;
import net.scarab.lorienlegacies.stamina.StaminaRules;

import static net.scarab.lorienlegacies.autotest.LorienAutotest.*;

/**
 * Avex and Intangibility flight, with real key presses: double-tap jump, W, superman flight while
 * sprinting, both flights straight through a solid wall, landing, Intangibility on its own, and
 * exhaustion cutting Avex mid-air (a slow fall until landing, flight back once stamina recovers).
 */
final class FlightScenario {
    /** The 10-block-thick stone wall starts this far down the range (+Z). */
    private static final int WALL_Z = 40;
    private static final int WALL_DEPTH = 10;

    private FlightScenario() {
    }

    static void build() {
        step("flight: build the range", 5, mc -> server(mc, (level, player) -> {
            buildRange(level, player, 95);
            for (int dx = -6; dx <= 6; dx++) {
                for (int dy = -1; dy <= 14; dy++) {
                    for (int dz = WALL_Z; dz < WALL_Z + WALL_DEPTH; dz++) {
                        level.setBlock(origin.offset(dx, dy, dz), Blocks.STONE.defaultBlockState(), 2);
                    }
                }
            }
            Legacies.data(player).add(Legacy.AVEX);
            markServerTick(level, "built");
        }));
        waitUntil("flight: range built, Avex on the client", 600,
                mc -> serverTicksSince(mc, "built", 20) && Legacies.data(mc.player).has(Legacy.AVEX) && mc.player.onGround());

        step("flight: Avex allows flight", 0, mc -> {
            check("Avex: flight allowed on the client", mc.player.getAbilities().mayfly);
            check("Avex: not flying before the double tap", !mc.player.getAbilities().flying);
            server(mc, (w, p) -> check("Avex: flight allowed on the server", p.getAbilities().mayfly));
        });

        // --- double-tap jump takes off, creative style
        step("flight: tap jump", 2, mc -> mc.options.keyJump.setDown(true));
        step("flight: release jump", 2, mc -> mc.options.keyJump.setDown(false));
        step("flight: tap jump again", 2, mc -> mc.options.keyJump.setDown(true));
        step("flight: release jump again", 2, mc -> mc.options.keyJump.setDown(false));
        step("flight: double tap flies", 15, mc -> {
            check("double tap: flying on the client", mc.player.getAbilities().flying);
            check("double tap: creative style, not the superman pose", !mc.player.isFallFlying());
            server(mc, (w, p) -> check("double tap: flying on the server", p.getAbilities().flying));
            NUM.put("y0", mc.player.getY());
        });
        step("flight: hover", 20, mc -> {
            double drift = Math.abs(mc.player.getY() - NUM.get("y0"));
            check("hover: holds height with no keys (drift " + fmt(drift) + ")", drift < 0.3);
            check("hover: still flying", mc.player.getAbilities().flying);
            server(mc, (w, p) -> check("hover: flying costs stamina (" + fmt(Legacies.data(p).stamina()) + ")",
                    Legacies.data(p).stamina() < StaminaRules.MAX));
            NUM.put("z0", mc.player.getZ());
            NUM.put("y0", mc.player.getY());
            mc.options.keyUp.setDown(true);
        });
        step("flight: W flies creative style", 20, mc -> {
            double dz = mc.player.getZ() - NUM.get("z0");
            double dy = Math.abs(mc.player.getY() - NUM.get("y0"));
            check("W: moves forward (" + fmt(dz) + " blocks)", dz > 3);
            check("W: level, creative style (drift " + fmt(dy) + ")", dy < 0.5);
            check("W: not sprinting", !mc.player.isSprinting());
            check("W: not the superman pose", !mc.player.isFallFlying() && mc.player.getPose() != Pose.FALL_FLYING);
            mc.options.keyUp.setDown(false);
        });

        // --- sprint while flying: superman flight in the fall-flying pose, where you look
        step("flight: superman start", 10, mc -> teleport(mc, 0, 4, -4));
        step("flight: press sprint and W", 5, mc -> {
            look(mc);
            mc.options.keyUp.setDown(true);
            mc.options.keySprint.setDown(true);
            NUM.put("y0", mc.player.getY());
        });
        step("flight: superman pose", 4, mc -> {
            check("superman: sprinting", mc.player.isSprinting());
            check("superman: fall-flying pose on the client", mc.player.isFallFlying() && mc.player.getPose() == Pose.FALL_FLYING);
            check("superman: still flying", mc.player.getAbilities().flying);
            server(mc, (w, p) -> check("superman: fall-flying pose on the server", p.isFallFlying() && p.getPose() == Pose.FALL_FLYING));
        });
        repeat("flight: superman cruise", 14, mc -> look(mc));
        step("flight: superman speed", 0, mc -> {
            double speed = mc.player.getDeltaMovement().horizontalDistance();
            double dy = Math.abs(mc.player.getY() - NUM.get("y0"));
            check("superman: fast along the look direction (" + fmt(speed) + " blocks/tick)", speed > 1.0 && mc.player.getDeltaMovement().z > 1.0);
            check("superman: level while looking level, no gravity (drift " + fmt(dy) + ")", dy < 0.6);
            check("superman: still in the pose", mc.player.isFallFlying());
            server(mc, (w, p) -> check("superman: pose held on the server over time", p.isFallFlying()));
            mc.options.keyUp.setDown(false);
            mc.options.keySprint.setDown(false);
        });
        step("flight: superman ends when W is released", 6, mc -> {
            check("release W: sprint ends", !mc.player.isSprinting());
            check("release W: pose ends on the client", !mc.player.isFallFlying());
            check("release W: back to creative-style flight", mc.player.getAbilities().flying);
            server(mc, (w, p) -> check("release W: pose ends on the server", !p.isFallFlying()));
        });

        // --- creative-style flight with Intangibility stays creative-style through a solid wall
        step("flight: intangible creative start", 10, mc -> {
            server(mc, (w, p) -> {
                Legacies.data(p).add(Legacy.PONDUS);
                Legacies.data(p).setOn(Ability.PONDUS_INTANGIBILITY, true);
            });
            teleport(mc, 0, 4, WALL_Z - 3);
        });
        step("flight: intangible creative, W into the wall", 10, mc -> {
            look(mc);
            NUM.put("y0", mc.player.getY());
            NUM.put("inside", 0.0);
            NUM.put("bad", 0.0);
            mc.options.keyUp.setDown(true);
        });
        repeat("flight: intangible creative through the wall", 45, mc -> {
            look(mc);
            LocalPlayer p = mc.player;
            if (LegacyFlight.isInsideBlocks(p)) {
                NUM.merge("inside", 1.0, Double::sum);
                if (!p.getAbilities().flying || p.isFallFlying() || !p.noPhysics) {
                    NUM.merge("bad", 1.0, Double::sum);
                }
            }
        });
        step("flight: intangible creative came out", 0, mc -> {
            mc.options.keyUp.setDown(false);
            double exit = origin.getZ() + WALL_Z + WALL_DEPTH;
            check("intangible creative: went inside the wall (" + NUM.get("inside").intValue() + " ticks)", NUM.get("inside") >= 5);
            check("intangible creative: stayed creative-style flying inside (" + NUM.get("bad").intValue() + " bad ticks)", NUM.get("bad") == 0);
            check("intangible creative: came out the far side (z " + fmt(mc.player.getZ() - exit) + " past it)", mc.player.getZ() > exit);
            double dy = Math.abs(mc.player.getY() - NUM.get("y0"));
            check("intangible creative: no sinking (drift " + fmt(dy) + ")", dy < 0.6);
        });
        step("flight: Avex keeps the flight after the intangible grace", 130, mc -> {
            check("after grace: still flying on the client", mc.player.getAbilities().flying);
            check("after grace: flight still allowed", mc.player.getAbilities().mayfly);
            server(mc, (w, p) -> check("after grace: still flying on the server", p.getAbilities().flying));
        });

        // --- superman flight with Intangibility stays superman through a solid wall
        step("flight: intangible superman start", 5, mc -> teleport(mc, 0, 4, WALL_Z - 8));
        step("flight: intangible superman, sprint and W", 10, mc -> {
            look(mc);
            NUM.put("inside", 0.0);
            NUM.put("bad", 0.0);
            mc.options.keyUp.setDown(true);
            mc.options.keySprint.setDown(true);
        });
        repeat("flight: intangible superman through the wall", 32, mc -> {
            look(mc);
            LocalPlayer p = mc.player;
            if (LegacyFlight.isInsideBlocks(p)) {
                NUM.merge("inside", 1.0, Double::sum);
                if (!p.isSprinting() || !p.isFallFlying() || !p.getAbilities().flying) {
                    NUM.merge("bad", 1.0, Double::sum);
                }
                if (NUM.get("inside") == 3.0) {
                    server(mc, (w, sp) -> check("intangible superman: pose held on the server inside the wall", sp.isFallFlying()));
                }
            }
        });
        step("flight: intangible superman came out", 0, mc -> {
            double exit = origin.getZ() + WALL_Z + WALL_DEPTH;
            check("intangible superman: went inside the wall (" + NUM.get("inside").intValue() + " ticks)", NUM.get("inside") >= 3);
            check("intangible superman: stayed superman inside (" + NUM.get("bad").intValue() + " bad ticks)", NUM.get("bad") == 0);
            check("intangible superman: came out the far side (z " + fmt(mc.player.getZ() - exit) + " past it)", mc.player.getZ() > exit);
            check("intangible superman: still superman after the wall", mc.player.isFallFlying() && mc.player.isSprinting());
            mc.options.keyUp.setDown(false);
            mc.options.keySprint.setDown(false);
        });

        // --- landing ends Avex flight (no intangibility)
        step("flight: landing start", 10, mc -> {
            server(mc, (w, p) -> Legacies.data(p).setOn(Ability.PONDUS_INTANGIBILITY, false));
            teleport(mc, 0, 2, 0);
        });
        step("flight: sink with sneak", 5, mc -> mc.options.keyShift.setDown(true));
        step("flight: landed", 40, mc -> {
            mc.options.keyShift.setDown(false);
            check("landing: on the ground", mc.player.onGround());
            check("landing: flight ends", !mc.player.getAbilities().flying);
            check("landing: flight still allowed", mc.player.getAbilities().mayfly);
            server(mc, (w, p) -> check("landing: flight ends on the server", !p.getAbilities().flying));
        });

        // --- Intangibility on its own still keeps you up inside blocks, then the grace runs out
        step("flight: Avex switched off", 5, mc -> server(mc, (w, p) -> Legacies.data(p).setOn(Ability.AVEX_FLIGHT, false)));
        step("flight: no Avex, no flight", 5, mc -> {
            check("Avex off: flight taken away on the client", !mc.player.getAbilities().mayfly);
            server(mc, (w, p) -> {
                check("Avex off: flight taken away on the server", !p.getAbilities().mayfly);
                Legacies.data(p).setOn(Ability.PONDUS_INTANGIBILITY, true);
            });
        });
        step("flight: intangible alone inside the wall", 5, mc -> teleportRaw(mc, 0, 3, WALL_Z + 5));
        step("flight: intangible alone flies inside", 8, mc -> {
            check("intangible alone: inside the wall", LegacyFlight.isInsideBlocks(mc.player));
            check("intangible alone: kept flying inside blocks", mc.player.getAbilities().flying);
            server(mc, (w, p) -> check("intangible alone: flying on the server inside blocks", p.getAbilities().flying));
        });
        step("flight: intangible alone out in the air", 2, mc -> teleportRaw(mc, 0, 6, 20));
        step("flight: intangible alone grace holds", 60, mc ->
                check("intangible alone: grace keeps flying after leaving blocks", mc.player.getAbilities().flying));
        step("flight: intangible alone grace ends", 60, mc -> {
            check("intangible alone: flight ends after the grace", !mc.player.getAbilities().flying && !mc.player.getAbilities().mayfly);
            server(mc, (w, p) -> {
                check("intangible alone: flight ends on the server", !p.getAbilities().flying && !p.getAbilities().mayfly);
                Legacies.data(p).setOn(Ability.PONDUS_INTANGIBILITY, false);
                Legacies.data(p).setOn(Ability.AVEX_FLIGHT, true);
            });
            teleport(mc, 0, 0, 0);
        });

        // --- exhaustion cuts Avex mid-flight: a slow fall until landing, flight back on recovery
        step("flight: exhaustion start", 10, mc -> server(mc, (w, p) -> {
            p.setHealth(p.getMaxHealth());
            p.connection.teleport(origin.getX() + 0.5, origin.getY() + 12, origin.getZ() + 0.5, 0, 0);
        }));
        step("flight: exhaustion start flying", 5, mc -> server(mc, (w, p) -> {
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
        }));
        step("flight: run out of stamina", 10, mc -> {
            check("exhaustion: flying before", mc.player.getAbilities().flying);
            server(mc, (w, p) -> {
                LegacyData data = Legacies.data(p);
                data.setStamina(0.0F);
                data.setExhausted(true);
            });
        });
        step("flight: exhaustion cuts the flight", 6, mc -> {
            check("exhaustion: flight cut on the client", !mc.player.getAbilities().flying && !mc.player.getAbilities().mayfly);
            check("exhaustion: slow falling on the client", LegacyFlight.slowFalling(mc.player));
            check("exhaustion: no status effect used for it", mc.player.getActiveEffects().isEmpty());
            server(mc, (w, p) -> check("exhaustion: flight cut on the server", !p.getAbilities().flying && !p.getAbilities().mayfly));
        });
        step("flight: falling slowly", 10, mc -> {
            double fall = mc.player.getDeltaMovement().y;
            check("exhaustion: still in the air after 16 ticks", !mc.player.onGround());
            check("exhaustion: falling as slowly as Slow Falling (" + fmt(fall) + " blocks/tick)", fall < 0.0 && fall > -0.3);
        });
        waitUntil("flight: landed after the cut", 300, mc -> mc.player.onGround());
        step("flight: after landing", 5, mc -> {
            check("exhaustion: slow falling ends on landing", !LegacyFlight.slowFalling(mc.player));
            check("exhaustion: no fall damage (Avex)", mc.player.getHealth() >= mc.player.getMaxHealth());
            server(mc, (w, p) -> Legacies.data(p).setStamina(StaminaRules.RECOVER_AT + 1.0F));
        });
        waitUntil("flight: recovered", 120, mc -> !Legacies.data(mc.player).exhausted());
        step("flight: flight back after recovering", 5, mc -> {
            check("recovered: flight allowed again", mc.player.getAbilities().mayfly);
            server(mc, (w, p) -> check("recovered: flight allowed again on the server", p.getAbilities().mayfly));
        });
    }

    /** Teleports to the range, facing down it (+Z), flying, with no keys held and a full bar. */
    private static void teleport(Minecraft mc, double dx, double dy, double dz) {
        releaseKeys(mc);
        server(mc, (w, p) -> {
            Legacies.data(p).setStamina(StaminaRules.MAX);
            p.setDeltaMovement(0, 0, 0);
            p.connection.teleport(origin.getX() + 0.5 + dx, origin.getY() + dy, origin.getZ() + 0.5 + dz, 0, 0);
            if (p.getAbilities().mayfly) {
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
            }
        });
    }

    /** Teleports without touching flight. */
    private static void teleportRaw(Minecraft mc, double dx, double dy, double dz) {
        releaseKeys(mc);
        server(mc, (w, p) -> p.connection.teleport(origin.getX() + 0.5 + dx, origin.getY() + dy, origin.getZ() + 0.5 + dz, 0, 0));
    }

    /** Looks straight down the range, level. */
    private static void look(Minecraft mc) {
        mc.player.setYRot(0);
        mc.player.setXRot(0);
    }

}
