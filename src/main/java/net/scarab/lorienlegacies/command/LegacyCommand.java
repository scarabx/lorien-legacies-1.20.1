package net.scarab.lorienlegacies.command;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.scarab.lorienlegacies.bestowal.Bestowal;
import net.scarab.lorienlegacies.data.Legacies;
import net.scarab.lorienlegacies.data.LegacyData;
import net.scarab.lorienlegacies.legacy.Legacy;
import net.scarab.lorienlegacies.stamina.StaminaRules;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.stream.Stream;

/**
 * Operator commands for testing (legacies are gained in play by bestowal, REBORN_PLAN.md piece 12):
 * {@code /ll legacy add|remove <players> <legacy|all>}, {@code /ll legacy list [players]},
 * {@code /ll stamina <players> <0-100>}. The list also shows the hidden chance of the next close call and the time
 * left on each legacy's wait.
 */
public final class LegacyCommand {
    private static final SuggestionProvider<CommandSourceStack> LEGACIES = (context, builder) ->
            SharedSuggestionProvider.suggest(Stream.concat(Stream.of("all"), Arrays.stream(Legacy.values()).map(legacy -> legacy.id)), builder);

    private LegacyCommand() {
    }

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
                Commands.literal("ll")
                        .then(Commands.literal("legacy").requires(source -> source.hasPermission(2))
                                .then(Commands.literal("add").then(Commands.argument("players", EntityArgument.players())
                                        .then(Commands.argument("legacy", StringArgumentType.word()).suggests(LEGACIES)
                                                .executes(context -> change(context, true)))))
                                .then(Commands.literal("remove").then(Commands.argument("players", EntityArgument.players())
                                        .then(Commands.argument("legacy", StringArgumentType.word()).suggests(LEGACIES)
                                                .executes(context -> change(context, false)))))
                                .then(Commands.literal("list")
                                        .executes(context -> list(context.getSource(), List.of(context.getSource().getPlayerOrException())))
                                        .then(Commands.argument("players", EntityArgument.players())
                                                .executes(context -> list(context.getSource(), EntityArgument.getPlayers(context, "players"))))))
                        .then(Commands.literal("stamina").requires(source -> source.hasPermission(2))
                                .then(Commands.argument("players", EntityArgument.players())
                                        .then(Commands.argument("value", FloatArgumentType.floatArg(0.0F, StaminaRules.MAX))
                                                .executes(LegacyCommand::stamina))))));
    }

    private static int change(CommandContext<CommandSourceStack> context, boolean add) throws CommandSyntaxException {
        String id = StringArgumentType.getString(context, "legacy");
        List<Legacy> legacies = id.equals("all") ? List.of(Legacy.values()) : Legacy.byId(id) == null ? List.of() : List.of(Legacy.byId(id));
        if (legacies.isEmpty()) {
            context.getSource().sendFailure(Component.literal("No legacy called " + id));
            return 0;
        }
        Collection<ServerPlayer> players = EntityArgument.getPlayers(context, "players");
        int changed = 0;
        for (ServerPlayer player : players) {
            LegacyData data = Legacies.data(player);
            for (Legacy legacy : legacies) {
                if (add ? data.add(legacy) : data.remove(legacy)) {
                    changed++;
                }
            }
        }
        int count = changed;
        context.getSource().sendSuccess(() -> Component.literal((add ? "Gave " : "Took ") + count + " legacies"), true);
        return count;
    }

    private static int list(CommandSourceStack source, Collection<ServerPlayer> players) {
        for (ServerPlayer player : players) {
            String line = line(player);
            source.sendSuccess(() -> Component.literal(line), false);
        }
        return players.size();
    }

    /**
     * One player's line in the list: their legacies, what is on, stamina, and the next close call: its hidden chance and
     * the time left on each legacy's wait (the user, 27 Dec 2026: "make the list command name the time you have to wait,
     * the time left"), or at the cap Ximic's roll.
     */
    public static String line(ServerPlayer player) {
        LegacyData data = Legacies.data(player);
        String close;
        if (Bestowal.atCap(data)) {
            long left = Bestowal.ximicLeft(data, player.serverLevel().getGameTime());
            close = " | at the cap: Ximic " + data.ximicRolls() + " of " + Bestowal.XIMIC_ROLLS + " rolls used ("
                    + Math.round(Bestowal.XIMIC_CHANCE * 100) + "% each)"
                    + (data.ximicRolls() >= Bestowal.XIMIC_ROLLS ? ", no more"
                    : left > 0 ? ", next roll in " + Bestowal.time(left) : ", the next close call in a danger rolls");
        } else {
            List<String> waits = Bestowal.waits(data, player.serverLevel().getGameTime());
            close = " | next close call " + Math.round(Bestowal.chance(data) * 100) + "%"
                    + (waits.isEmpty() ? ", no waits" : ", waits: " + String.join(", ", waits));
        }
        return player.getGameProfile().getName() + ": " + (data.hasAny() ? String.join(", ", data.legacyIds()) : "no legacies")
                + " | on: " + String.join(", ", data.onIds()) + " | stamina " + Math.round(data.stamina())
                + (data.exhausted() ? " (exhausted)" : "") + close;
    }

    private static int stamina(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        float value = FloatArgumentType.getFloat(context, "value");
        Collection<ServerPlayer> players = EntityArgument.getPlayers(context, "players");
        for (ServerPlayer player : players) {
            LegacyData data = Legacies.data(player);
            data.setStamina(value);
            data.setExhausted(value <= 0.0F);
        }
        context.getSource().sendSuccess(() -> Component.literal("Stamina set to " + value), true);
        return players.size();
    }
}
