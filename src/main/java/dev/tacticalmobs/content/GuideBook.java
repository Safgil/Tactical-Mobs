package dev.tacticalmobs.content;

import dev.tacticalmobs.config.TacticalConfig;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;

import java.util.List;

/** Памятка с командами: выдаётся при входе и после смерти, по клику команда выполняется. */
public final class GuideBook {
    private static final String AUTHOR = "Tactical Mobs";

    private GuideBook() {}

    public static void register() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                server.execute(() -> give(handler.player))); // после того как игрок загружен в мир
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> give(newPlayer));
        // перед смертью убираем книгу, чтобы копии не копились на местах гибели
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
            if (entity instanceof ServerPlayer p) {
                var inv = p.getInventory();
                for (int i = 0; i < inv.getContainerSize(); i++) {
                    if (isGuide(inv.getItem(i))) inv.setItem(i, ItemStack.EMPTY);
                }
            }
            return true;
        });
    }

    private static boolean isGuide(ItemStack stack) {
        WrittenBookContent content = stack.get(DataComponents.WRITTEN_BOOK_CONTENT);
        return content != null && content.author().equals(AUTHOR);
    }

    /** Книгу из инвентаря заменяет свежей: после обновления мода в ней могли появиться команды. */
    private static void give(ServerPlayer p) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (isGuide(inv.getItem(i))) {
                inv.setItem(i, create());
                return;
            }
        }
        ItemStack book = create();
        if (!inv.add(book)) p.drop(book, false);
    }

    private static ItemStack create() {
        int days = Math.max(2, TacticalConfig.get().content.campaignDays);
        List<Filterable<Component>> pages = List.of(
                page(Component.translatable("tacticalmobs.book.campaign", days), "/campaign", "tacticalmobs.book.seals"),
                page(Component.translatable("tacticalmobs.book.commands"), "/shop", "tacticalmobs.book.shop", "/perks", "tacticalmobs.book.perks", "/hunter", "tacticalmobs.book.hunter", "/bestiary", "tacticalmobs.book.bestiary"),
                page(Component.translatable("tacticalmobs.book.contracts"), "/contract", "tacticalmobs.book.open", "/crafts", "tacticalmobs.book.items"),
                page(Component.translatable("tacticalmobs.book.survival"), "/threat", "tacticalmobs.book.threat", "/defense", "tacticalmobs.book.defense", "/tactics", "tacticalmobs.book.tactics"),
                page(Component.translatable("tacticalmobs.book.other"), "/crafts", "tacticalmobs.book.crafts", "/combo top", "tacticalmobs.book.records", "/nextbloodmoon", "tacticalmobs.book.moon"),
                page(Component.translatable("tacticalmobs.book.operator"), "/tmsettings", "tacticalmobs.book.settings", "/campaign siege", "tacticalmobs.book.siege", "/camp", "tacticalmobs.book.camp", "/night stop", "tacticalmobs.book.stop"),
                Filterable.passThrough(Component.translatable("tacticalmobs.book.hud", Component.keybind("key.tacticalmobs.hud_settings"))),
                Filterable.passThrough(Component.translatable("tacticalmobs.book.manual")));
        ItemStack stack = new ItemStack(Items.WRITTEN_BOOK);
        stack.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(
                Filterable.passThrough("Hunter's Handbook"), AUTHOR, 0, pages, true));
        stack.set(DataComponents.CUSTOM_NAME, Component.translatable("Памятка охотника")
                .withStyle(style -> style.withItalic(false)));
        return stack;
    }

    /** commands: пары "команда", "пояснение". */
    private static Filterable<Component> page(Component header, String... commands) {
        MutableComponent page = Component.empty().append(header).append("\n\n");
        for (int i = 0; i < commands.length; i += 2) {
            String command = commands[i];
            page.append(Component.literal("§1§n" + command)
                            .withStyle(style -> style.withClickEvent(new ClickEvent.RunCommand(command))))
                    .append(Component.literal("\n§8").append(Component.translatable(commands[i + 1])).append("\n"));
        }
        return Filterable.passThrough(page);
    }
}
