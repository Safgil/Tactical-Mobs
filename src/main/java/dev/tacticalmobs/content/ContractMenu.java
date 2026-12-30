package dev.tacticalmobs.content;

import net.minecraft.ChatFormatting;
import dev.tacticalmobs.config.TacticalConfig;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

/** Окно /contract: обычные, трёхдневные и семидневные контракты, цепочки и квесты жителей. */
final class ContractMenu {
    private static final int[] OFFER_SLOTS = {19, 20, 21, 23, 24, 25};
    private static final int[] ACTIVE_SLOTS = {38, 42};
    private static final String[] TABS = {"tacticalmobs.tab.daily", "tacticalmobs.tab.three", "tacticalmobs.tab.seven", "tacticalmobs.tab.chains", "tacticalmobs.tab.villagers"};
    private static final String[] ICONS = {"paper", "clock", "writable_book", "lead", "emerald"};

    private ContractMenu() {}

    static void open(ServerPlayer p) {
        if (!TacticalConfig.get().content.contracts) {
            p.sendSystemMessage(Component.translatable("tacticalmobs.contracts.disabled"));
            return;
        }
        int[] tab = {0};
        String[] confirm = {""}; // отмена срабатывает со второго нажатия
        Gui.open(p, Component.translatable("tacticalmobs.contracts.title"), gui -> {
            Contracts.expire(p);
            LongContracts.expire(p);
            for (int i = 0; i < TABS.length; i++) {
                int index = i;
                gui.button(i, Gui.icon(ICONS[i], tab[0] == i
                        ? Gui.tr(ChatFormatting.GREEN, "tacticalmobs.tab.selected", Component.translatable(TABS[i]))
                        : Gui.tr(ChatFormatting.WHITE, TABS[i]), Gui.tr(ChatFormatting.GRAY, "tacticalmobs.tab.hint")), () -> {
                    tab[0] = index;
                    confirm[0] = "";
                });
            }
            switch (tab[0]) {
                case 0 -> daily(gui, p, confirm);
                case 1 -> longTab(gui, p, 3, confirm);
                case 2 -> longTab(gui, p, 7, confirm);
                case 3 -> chains(gui, p);
                default -> {
                    gui.put(13, Gui.icon("bell", Gui.tr(ChatFormatting.YELLOW, "tacticalmobs.villagers.title"), Gui.tr(ChatFormatting.GRAY, "tacticalmobs.villagers.line1"),
                            Gui.tr(ChatFormatting.GRAY, "tacticalmobs.villagers.line2")));
                    Quests.overview(gui, p, 19);
                }
            }
        });
    }

    private static void turnInButton(Gui gui, ServerPlayer p) {
        gui.button(49, Gui.icon("chest", Gui.tr(ChatFormatting.GREEN, "tacticalmobs.turnin"), Gui.tr(ChatFormatting.GRAY, "tacticalmobs.turnin.hint")),
                () -> Contracts.turnIn(p));
    }

    private static void daily(Gui gui, ServerPlayer p, String[] confirm) {
        List<String> taken = Contracts.taken(p);
        gui.put(13, Gui.icon("book", Gui.tr(ChatFormatting.YELLOW, "tacticalmobs.taken.shift", taken.size(), Contracts.SLOTS),
                Gui.tr(ChatFormatting.GRAY, "tacticalmobs.offers.daily")));
        List<Contracts.Contract> offers = Contracts.offers(p);
        for (int i = 0; i < Math.min(OFFER_SLOTS.length, offers.size()); i++) {
            Contracts.Contract c = offers.get(i);
            boolean used = taken.contains(c.id());
            Component state = used ? Gui.tr(ChatFormatting.GRAY, "tacticalmobs.used") : taken.size() >= Contracts.SLOTS ? Gui.tr(ChatFormatting.RED, "tacticalmobs.limit.shift") : Gui.tr(ChatFormatting.GREEN, "tacticalmobs.take");
            gui.button(OFFER_SLOTS[i], Gui.icon(used ? "gray_dye" : "paper", Gui.tr(ChatFormatting.WHITE, c.title()),
                    "§6" + "★".repeat(c.difficulty()), Gui.tr(ChatFormatting.GRAY, "tacticalmobs.need", c.count()), state), () -> {
                confirm[0] = "";
                Contracts.take(p, c.id());
            });
        }
        for (int slot = 0; slot < Contracts.SLOTS; slot++) {
            Contracts.Contract c = Contracts.current(p, slot);
            if (c == null) {
                gui.put(ACTIVE_SLOTS[slot], Gui.icon("light_gray_stained_glass_pane", Gui.tr(ChatFormatting.GRAY, "tacticalmobs.free")));
                continue;
            }
            int index = slot;
            String mark = "d" + slot;
            gui.button(ACTIVE_SLOTS[slot], Gui.icon("filled_map", Gui.tr(ChatFormatting.YELLOW, c.title()),
                    Gui.tr(ChatFormatting.WHITE, "tacticalmobs.progress", Contracts.progress(p, slot), c.count()),
                    confirm[0].equals(mark) ? Gui.tr(ChatFormatting.RED, "tacticalmobs.cancel.confirm") : Gui.tr(ChatFormatting.GRAY, "tacticalmobs.cancel")), () -> {
                if (!confirm[0].equals(mark)) {
                    confirm[0] = mark;
                    return;
                }
                confirm[0] = "";
                Contracts.abandon(p, index);
            });
        }
        turnInButton(gui, p);
        gui.button(53, Gui.icon("compass", Gui.tr(ChatFormatting.AQUA, "tacticalmobs.reroll"), Gui.tr(ChatFormatting.GRAY, "tacticalmobs.reroll.left", Contracts.rerollsLeft(p)),
                Gui.tr(ChatFormatting.GRAY, "tacticalmobs.reroll.hint")), () -> {
            confirm[0] = "";
            Contracts.reroll(p);
        });
    }

    private static void longTab(Gui gui, ServerPlayer p, int days, String[] confirm) {
        List<String> taken = LongContracts.taken(p, days);
        long left = days - Math.floorMod(Contracts.day(), days);
        gui.put(13, Gui.icon("book", Gui.tr(ChatFormatting.YELLOW, "tacticalmobs.taken.period", taken.size(), LongContracts.SLOTS),
                Gui.tr(ChatFormatting.GRAY, "tacticalmobs.offers.in", left)));
        List<LongContracts.Deal> offers = LongContracts.offers(p, days);
        for (int i = 0; i < Math.min(OFFER_SLOTS.length, offers.size()); i++) {
            LongContracts.Deal c = offers.get(i);
            boolean used = taken.contains(c.id());
            List<Object> lore = new ArrayList<>();
            for (LongContracts.Goal g : c.goals()) lore.add(Component.translatable(g.title()).append(": " + g.count()).withStyle(ChatFormatting.GRAY));
            lore.add(used ? Gui.tr(ChatFormatting.GRAY, "tacticalmobs.used") : taken.size() >= LongContracts.SLOTS ? Gui.tr(ChatFormatting.RED, "tacticalmobs.limit.period") : Gui.tr(ChatFormatting.GREEN, "tacticalmobs.take"));
            gui.button(OFFER_SLOTS[i], Gui.icon(used ? "gray_dye" : "paper", Gui.tr(ChatFormatting.WHITE, c.title()), lore.toArray()),
                    () -> {
                        confirm[0] = "";
                        LongContracts.take(p, days, c.id());
                    });
        }
        for (int slot = 0; slot < LongContracts.SLOTS; slot++) {
            LongContracts.Deal c = LongContracts.current(p, days, slot);
            if (c == null) {
                gui.put(ACTIVE_SLOTS[slot], Gui.icon("light_gray_stained_glass_pane", Gui.tr(ChatFormatting.GRAY, "tacticalmobs.free")));
                continue;
            }
            int index = slot;
            String mark = days + "." + slot;
            List<Object> lore = new ArrayList<>();
            for (int i = 0; i < c.goals().size(); i++) {
                LongContracts.Goal g = c.goals().get(i);
                int have = LongContracts.progress(p, days, slot, i);
                lore.add(Component.literal(have >= g.count() ? "✔ " : "• ").append(Component.translatable(g.title()))
                        .append(" " + have + "/" + g.count())
                        .withStyle(have >= g.count() ? ChatFormatting.GREEN : ChatFormatting.WHITE));
            }
            lore.add(Gui.tr(ChatFormatting.GRAY, "tacticalmobs.days.left", LongContracts.daysLeft(p, days, slot)));
            lore.add(confirm[0].equals(mark) ? Gui.tr(ChatFormatting.RED, "tacticalmobs.cancel.confirm") : Gui.tr(ChatFormatting.GRAY, "tacticalmobs.cancel"));
            gui.button(ACTIVE_SLOTS[slot], Gui.icon("filled_map", Gui.tr(ChatFormatting.YELLOW, c.title()), lore.toArray()), () -> {
                if (!confirm[0].equals(mark)) {
                    confirm[0] = mark;
                    return;
                }
                confirm[0] = "";
                LongContracts.abandon(p, days, index);
            });
        }
        turnInButton(gui, p);
    }

    private static void chains(Gui gui, ServerPlayer p) {
        gui.put(13, Gui.icon("beacon", Gui.tr(ChatFormatting.YELLOW, "tacticalmobs.community"), Community.info(p)));
        List<String> ids = Contracts.chainIds();
        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i);
            boolean on = Contracts.chainSelected(p, id);
            gui.button(20 + i, Gui.icon(on ? "lime_dye" : "lead", Gui.tr(on ? ChatFormatting.GREEN : ChatFormatting.WHITE, Contracts.chainTitle(id)),
                    Contracts.chainStep(p, id), on ? Gui.tr(ChatFormatting.GREEN, "tacticalmobs.selected") : Gui.tr(ChatFormatting.YELLOW, "tacticalmobs.select")), () -> Contracts.chain(p, id));
        }
    }
}
