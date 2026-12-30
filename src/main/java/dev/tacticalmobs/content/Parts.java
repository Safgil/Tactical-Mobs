package dev.tacticalmobs.content;

import net.minecraft.ChatFormatting;
import dev.tacticalmobs.config.TacticalConfig;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

import java.util.List;

/** Детали с редких мобов для лучших предметов /crafts. Обычный предмет с tm_unique: верстак его не тратит. */
final class Parts {
    private record Part(Roles.Role role, String id, String item, String name) {}

    private static final List<Part> ALL = List.of(
            new Part(Roles.Role.BELLRINGER, "part_bellringer", "disc_fragment_5", "Язык колокола"),
            new Part(Roles.Role.THIEF, "part_thief", "iron_nugget", "Воровская отмычка"),
            new Part(Roles.Role.DOUBLE, "part_double", "prismarine_shard", "Осколок двойника"),
            new Part(Roles.Role.BOMBER, "part_bomber", "nether_brick", "Запал подрывника"),
            new Part(Roles.Role.NECRO, "part_necro", "resin_brick", "Печать некроманта"),
            new Part(Roles.Role.HUNTER, "part_hunter", "slime_ball", "Паучья железа"),
            new Part(Roles.Role.GUARDIAN, "part_guardian", "amethyst_shard", "Око стража"),
            new Part(Roles.Role.RIDER, "part_rider", "gold_nugget", "Шпора наездника"));

    private Parts() {}

    private static ItemStack stack(Part part) {
        ItemStack stack = new ItemStack(Loot.item("minecraft:" + part.item()));
        CompoundTag tag = new CompoundTag();
        tag.putString("tm_unique", part.id());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        stack.set(DataComponents.CUSTOM_NAME, Component.translatable(part.name()).withStyle(ChatFormatting.LIGHT_PURPLE));
        stack.set(DataComponents.LORE, new ItemLore(List.of(
                Component.translatable("Трофей редкого моба: %s", Component.translatable(part.role().title)).withStyle(ChatFormatting.GRAY),
                Component.translatable("Нужна для рецептов в /crafts").withStyle(ChatFormatting.DARK_GRAY))));
        stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        return stack;
    }

    static List<ItemStack> all() {
        return ALL.stream().map(Parts::stack).toList();
    }

    /** Название детали вместе с тем, с кого она падает; null, если это не деталь. */
    static Component name(String id) {
        for (Part part : ALL) {
            if (part.id().equals(id)) {
                return Component.translatable(part.name()).append(" (").append(Component.translatable(part.role().title)).append(")");
            }
        }
        return null;
    }

    static final int PRICE = 3;

    private static int held(ServerPlayer p, java.util.function.Predicate<String> match) {
        var inv = p.getInventory();
        int n = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (match.test(Artifacts.id(inv.getItem(i)))) n += inv.getItem(i).getCount();
        }
        return n;
    }

    /** Меню обмена: три любые другие детали на одну выбранную. Кнопки занимают слоты 18–25. */
    static void exchangeMenu(ServerPlayer p, Gui gui) {
        for (int i = 0; i < ALL.size(); i++) {
            Part part = ALL.get(i);
            int own = held(p, id -> id.equals(part.id()));
            int other = held(p, id -> id.startsWith("part_") && !id.equals(part.id()));
            ItemStack icon = stack(part);
            icon.set(DataComponents.LORE, new ItemLore(List.of(
                    Component.translatable("Падает с: %s", Component.translatable(part.role().title)).withStyle(ChatFormatting.GRAY),
                    Component.translatable("У тебя таких: %s", own).withStyle(ChatFormatting.GRAY),
                    Component.literal(other >= PRICE ? "✔ " : "✘ ").append(Component.translatable("Других деталей: %s из %s", other, PRICE)).withStyle(other >= PRICE ? ChatFormatting.GREEN : ChatFormatting.RED),
                    other >= PRICE || p.isCreative() ? Component.translatable("Нажми, чтобы обменять").withStyle(ChatFormatting.YELLOW) : Component.translatable("Не хватает деталей").withStyle(ChatFormatting.GRAY))));
            gui.button(18 + i, icon, () -> exchange(p, part));
        }
    }

    private static void exchange(ServerPlayer p, Part target) {
        if (!p.isCreative()) {
            if (held(p, id -> id.startsWith("part_") && !id.equals(target.id())) < PRICE) {
                p.sendSystemMessage(Component.translatable("Нужно %s другие детали.", PRICE).withStyle(ChatFormatting.RED));
                return;
            }
            var inv = p.getInventory();
            for (int n = 0; n < PRICE; n++) {
                // каждый раз берём деталь, которых больше всего, чтобы не забрать единственную редкую
                ItemStack best = null;
                int most = 0;
                for (int i = 0; i < inv.getContainerSize(); i++) {
                    ItemStack s = inv.getItem(i);
                    String id = Artifacts.id(s);
                    if (!id.startsWith("part_") || id.equals(target.id())) continue;
                    int total = held(p, id::equals);
                    if (total > most) {
                        best = s;
                        most = total;
                    }
                }
                if (best == null) return;
                best.shrink(1);
            }
        }
        give(p, target);
    }

    private static void give(ServerPlayer p, Part part) {
        ItemStack stack = stack(part);
        p.sendSystemMessage(Component.literal("§d  + ").append(stack.getHoverName()));
        if (!p.getInventory().add(stack)) p.drop(stack, false);
    }

    static void drop(ServerPlayer p, Roles.Role role) {
        if (!TacticalConfig.get().content.artifacts) return;
        for (Part part : ALL) {
            if (part.role() == role) give(p, part);
        }
    }
}
