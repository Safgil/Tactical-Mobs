package dev.tacticalmobs.content;

import net.minecraft.ChatFormatting;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.util.Matchers;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** /tmsettings: основные переключатели конфига в окне-сундуке. */
final class SettingsMenu {
    private record Toggle(String name, Predicate<TacticalConfig.Data> get, Consumer<TacticalConfig.Data> flip) {}

    private static final List<Toggle> TOGGLES = List.of(
            new Toggle("tacticalmobs.toggle.0", d -> d.features.breakBarriers, d -> d.features.breakBarriers ^= true),
            new Toggle("tacticalmobs.toggle.1", d -> d.features.digToTarget, d -> d.features.digToTarget ^= true),
            new Toggle("tacticalmobs.toggle.2", d -> d.features.pillaring, d -> d.features.pillaring ^= true),
            new Toggle("tacticalmobs.toggle.3", d -> d.features.bridging, d -> d.features.bridging ^= true),
            new Toggle("tacticalmobs.toggle.4", d -> d.features.rampage, d -> d.features.rampage ^= true),
            new Toggle("tacticalmobs.toggle.5", d -> d.features.lightSabotage, d -> d.features.lightSabotage ^= true),
            new Toggle("tacticalmobs.toggle.6", d -> d.features.creeperBreach, d -> d.features.creeperBreach ^= true),
            new Toggle("tacticalmobs.toggle.7", d -> d.features.soundTracking, d -> d.features.soundTracking ^= true),
            new Toggle("tacticalmobs.toggle.8", d -> d.features.voiceChat, d -> d.features.voiceChat ^= true),
            new Toggle("tacticalmobs.toggle.9", d -> d.features.aggression, d -> d.features.aggression ^= true),
            new Toggle("tacticalmobs.toggle.10", d -> d.features.respectMobGriefing, d -> d.features.respectMobGriefing ^= true),
            new Toggle("tacticalmobs.toggle.11", d -> d.features.bloodMoon, d -> d.features.bloodMoon ^= true),
            new Toggle("tacticalmobs.toggle.12", d -> d.content.specialNights, d -> d.content.specialNights ^= true),
            new Toggle("tacticalmobs.toggle.13", d -> d.content.nightBosses, d -> d.content.nightBosses ^= true),
            new Toggle("tacticalmobs.toggle.14", d -> d.nightmare.boss, d -> d.nightmare.boss ^= true),
            new Toggle("tacticalmobs.toggle.15", d -> d.content.specialMobs, d -> d.content.specialMobs ^= true),
            new Toggle("tacticalmobs.toggle.16", d -> d.content.uniqueMobs, d -> d.content.uniqueMobs ^= true),
            new Toggle("tacticalmobs.toggle.17", d -> d.content.revive, d -> d.content.revive ^= true),
            new Toggle("tacticalmobs.toggle.18", d -> d.content.netherHunt, d -> d.content.netherHunt ^= true),
            new Toggle("tacticalmobs.toggle.19", d -> d.content.dawnReport, d -> d.content.dawnReport ^= true),
            new Toggle("tacticalmobs.toggle.20", d -> d.content.achievements, d -> d.content.achievements ^= true),
            new Toggle("tacticalmobs.toggle.21", d -> d.content.nemesis, d -> d.content.nemesis ^= true),
            new Toggle("tacticalmobs.toggle.22", d -> d.content.villageRaid, d -> d.content.villageRaid ^= true),
            new Toggle("tacticalmobs.toggle.23", d -> d.content.meteorCraters, d -> d.content.meteorCraters ^= true),
            new Toggle("tacticalmobs.toggle.24", d -> d.content.camps, d -> d.content.camps ^= true));

    private static final List<String> PRESETS = List.of("easy", "normal", "hardcore");

    private SettingsMenu() {}

    static void open(ServerPlayer p) {
        refresh();
        Gui.open(p, Component.translatable("tacticalmobs.settings.title"), gui -> {
            var data = TacticalConfig.get();
            for (int i = 0; i < TOGGLES.size(); i++) {
                Toggle t = TOGGLES.get(i);
                boolean on = t.get().test(data);
                gui.button(i, Gui.icon(on ? "lime_dye" : "gray_dye", Gui.tr(ChatFormatting.WHITE, t.name()),
                        on ? Gui.tr(ChatFormatting.GREEN, "tacticalmobs.on") : Gui.tr(ChatFormatting.RED, "tacticalmobs.off"),
                        Gui.tr(ChatFormatting.GRAY, "tacticalmobs.toggle.hint")), () -> change(p, t.flip()));
            }
            gui.button(49, Gui.icon("nether_star", Gui.tr(ChatFormatting.YELLOW, "tacticalmobs.preset", data.preset), "§7easy, normal, hardcore"),
                    () -> change(p, d -> d.preset = PRESETS.get((PRESETS.indexOf(d.preset) + 1) % PRESETS.size())));
        });
    }

    /** Подхватывает ручные правки файла, чтобы сохранение их не затёрло. */
    private static void refresh() {
        if (TacticalConfig.reloadIfChanged()) Matchers.init();
    }

    private static void change(ServerPlayer p, Consumer<TacticalConfig.Data> edit) {
        refresh();
        edit.accept(TacticalConfig.get());
        if (!TacticalConfig.save()) p.sendSystemMessage(Component.translatable("tacticalmobs.save.fail").withStyle(ChatFormatting.RED));
    }
}
