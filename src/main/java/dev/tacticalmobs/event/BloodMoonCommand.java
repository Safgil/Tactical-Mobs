package dev.tacticalmobs.event;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.context.CommandContext;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.util.Ids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

/**
 * /nextbloodmoon: говорит, будет ли ближайшая ночь кровавой и через сколько реального времени.
 * Доступна всем игрокам; отключается настройкой bloodMoon.nextCommand.
 * Ночь определяется по сиду мира и номеру дня, поэтому ответ можно посчитать заранее.
 */
public final class BloodMoonCommand {
    private BloodMoonCommand() {}

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(Commands.literal("nextbloodmoon").executes(BloodMoonCommand::run));
            dispatcher.register(Commands.literal("juggernaut")
                    .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                    .executes(BloodMoonCommand::spawnJuggernaut));
            dispatcher.register(Commands.literal("nightmare")
                    .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                    .executes(ctx -> reply(ctx, BloodMoon.startNightmare(ctx.getSource().getServer()), Component.translatable("Кошмарная луна запущена. Остановить: /nightmare stop"), Component.translatable("Луна отключена в конфиге (features.bloodMoon).")))
                    .then(Commands.literal("stop")
                            .executes(ctx -> reply(ctx, BloodMoon.stopNow(ctx.getSource().getServer()), Component.translatable("Луна остановлена."), Component.translatable("Сейчас нет активной луны.")))));
        });
    }

    private static int spawnJuggernaut(CommandContext<CommandSourceStack> ctx) {
        ServerLevel level = ctx.getSource().getLevel();
        var type = BuiltInRegistries.ENTITY_TYPE.getOptional(Ids.parse("minecraft:zombie")).orElse(null);
        if (type == null) return 0;
        var e = type.spawn(level, BlockPos.containing(ctx.getSource().getPosition()), EntitySpawnReason.COMMAND);
        if (!(e instanceof Mob mob)) return 0;
        HardMechanics.makeJuggernaut(mob);
        return reply(ctx, true, Component.translatable("Джаггернаут появился."), Component.literal(""));
    }

    private static int reply(CommandContext<CommandSourceStack> ctx, boolean ok, Component yes, Component no) {
        ctx.getSource().sendSuccess(() -> ok ? yes : no, true);
        return ok ? Command.SINGLE_SUCCESS : 0;
    }

    private static int run(CommandContext<CommandSourceStack> ctx) {
        var cfg = TacticalConfig.get();
        Component msg = describe(ctx.getSource().getServer().overworld(), cfg);
        ctx.getSource().sendSuccess(() -> msg, false);
        return Command.SINGLE_SUCCESS;
    }

    private static Component describe(ServerLevel level, TacticalConfig.Data cfg) {
        if (!cfg.features.bloodMoon || !cfg.bloodMoon.nextCommand) return Component.translatable("Кровавая луна на этом сервере отключена.");
        // идущая луна, включая запущенную командой /nightmare (по сиду её не предсказать)
        if (BloodMoon.active()) {
            return Component.translatable("Сейчас идёт %s луна. До конца примерно %s.", moon(BloodMoon.nightmare()), fmt(BloodMoon.ticksLeft(level)));
        }
        long[] n = BloodMoon.findNextBloodNight(level);
        if (n == null) return Component.translatable("В ближайшие 400 игровых суток кровавых ночей не будет.");

        Component moon = moon(BloodMoon.isNightmareNight(level, n[0]));
        long untilStart = n[1];
        long untilEnd = n[2];
        long days = n[0] - n[3];
        if (untilStart <= 0) {
            return Component.translatable("Сейчас идёт %s луна. До рассвета примерно %s.", moon, fmt(untilEnd));
        }
        Component when;
        if (days == 0) when = Component.translatable("сегодня ночью");
        else if (days == 1) when = Component.translatable("завтра ночью");
        else when = Component.translatable("через %s игровых суток", days);
        var text = Component.translatable("Следующая луна (%s): %s, ночь наступит через %s реального времени.", moon, when, fmt(untilStart));
        int nights = BloodNightExtras.nights();
        if (cfg.bloodMoon.escalate && nights > 0) {
            int pct = (int) Math.round((BloodNightExtras.factor() - 1.0) * 100.0);
            text.append(" ").append(Component.translatable("Пережито кровавых ночей: %s, сила ночи +%s%%.", nights, pct));
        }
        return text;
    }

    private static Component moon(boolean nightmare) {
        return nightmare ? Component.translatable("кошмарная") : Component.translatable("кровавая");
    }

    /** Тики -> "мин:сек" (20 тиков в секунду). */
    private static Component fmt(long ticks) {
        long sec = Math.max(0, ticks / 20);
        return Component.translatable("%s мин %s с", sec / 60, sec % 60);
    }
}
