package dev.tacticalmobs.content;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Comparator;

/** /contract, /combo top и /night (для операторов). */
public final class ContentCommands {
    private ContentCommands() {}

    private interface PlayerAction {
        void run(ServerPlayer p);
    }

    private static int player(CommandContext<CommandSourceStack> ctx, PlayerAction action) throws CommandSyntaxException {
        action.run(ctx.getSource().getPlayerOrException());
        return 1;
    }

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(Commands.literal("contract").executes(c -> player(c, ContractMenu::open)));

            dispatcher.register(Commands.literal("shop").executes(c -> player(c, Progression::shop)));
            dispatcher.register(Commands.literal("perks").executes(c -> player(c, Perks::open)));
            dispatcher.register(Commands.literal("crafts").executes(c -> player(c, Crafts::open)));
            dispatcher.register(Commands.literal("campaign").executes(c -> player(c, Campaign::show))
                    .then(Commands.literal("siege").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                            .executes(c -> player(c, Campaign::force)))
                    .then(Commands.literal("restart").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                            .executes(c -> player(c, Campaign::restart))));
            dispatcher.register(Commands.literal("tactics").executes(c -> player(c, Tactics::show)));
            dispatcher.register(Commands.literal("defense").executes(c -> player(c, Defense::open)));
            dispatcher.register(Commands.literal("threat").executes(c -> player(c, Threat::show)));
            dispatcher.register(Commands.literal("hunter").executes(c -> player(c, Progression::hunter)));
            dispatcher.register(Commands.literal("bestiary").executes(c -> player(c, Bestiary::open)));

            dispatcher.register(Commands.literal("tmsettings")
                    .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                    .executes(c -> player(c, SettingsMenu::open)));
            var foe = Commands.literal("foe").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS));
            for (Roles.Role role : Foes.all()) {
                foe.then(Commands.literal(role.key()).executes(c -> player(c, p -> Foes.summon(p, role))));
            }
            dispatcher.register(foe);

            var meteor = Commands.literal("meteor").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS));
            for (int size = 1; size <= 10; size++) {
                int number = size;
                var node = Commands.literal(Integer.toString(size));
                for (int speed = 0; speed < MeteorFall.SPEED_NAMES.length; speed++) {
                    int tier = speed;
                    node.then(Commands.literal(MeteorFall.SPEED_NAMES[speed])
                            .executes(c -> player(c, p -> MeteorFall.command(p, number, tier))));
                }
                meteor.then(node);
            }
            dispatcher.register(meteor);
            dispatcher.register(Commands.literal("camp").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                    .executes(c -> player(c, Camps::command)));

            dispatcher.register(Commands.literal("combo").then(Commands.literal("top").executes(ContentCommands::top)));

            var night = Commands.literal("night").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS));
            for (Nights.Kind kind : Nights.Kind.values()) {
                String name = kind == Nights.Kind.NONE ? "stop" : kind.name().toLowerCase(java.util.Locale.ROOT);
                night.then(Commands.literal(name).executes(c -> {
                    Nights.force(c.getSource().getServer(), kind);
                    c.getSource().sendSuccess(() -> Component.translatable("Особая ночь: %s", name), true);
                    return 1;
                }));
            }
            dispatcher.register(night);

            var unique = Commands.literal("unique").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS));
            for (Roles.Role role : Uniques.roles()) {
                unique.then(Commands.literal(role.key()).executes(c -> player(c, p -> Uniques.summon(p, role))));
            }
            dispatcher.register(unique);
        });
    }

    private static int top(CommandContext<CommandSourceStack> ctx) {
        board(ctx, Component.translatable("Лучшая серия"), "combo");
        board(ctx, Component.translatable("Убито боссов"), "boss");
        board(ctx, Component.translatable("Выполнено контрактов"), "done");
        return 1;
    }

    private static void board(CommandContext<CommandSourceStack> ctx, Component title, String field) {
        ctx.getSource().sendSuccess(() -> Component.empty().append(title).append(":").withStyle(net.minecraft.ChatFormatting.GOLD), false);
        var rows = Store.keys("rec.").stream()
                .filter(k -> k.endsWith("." + field))
                .sorted(Comparator.comparingInt((String k) -> Store.getInt(k)).reversed())
                .limit(5).toList();
        if (rows.isEmpty()) ctx.getSource().sendSuccess(() -> Component.translatable("  пока пусто"), false);
        int place = 1;
        for (String k : rows) {
            String name = Store.get(k.substring(0, k.length() - field.length()) + "name", "?");
            String line = "  " + place++ + ". " + name + " — " + Store.getInt(k);
            ctx.getSource().sendSuccess(() -> Component.literal(line), false);
        }
    }
}
