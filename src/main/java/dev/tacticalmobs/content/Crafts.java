package dev.tacticalmobs.content;

import dev.tacticalmobs.util.Lang;
import net.minecraft.ChatFormatting;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.tacticalmobs.TacticalMobs;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Меню /crafts. Читает те же JSON-рецепты, что и верстак, поэтому список не расходится с ними.
 * Клик по предмету собирает его из инвентаря.
 */
final class Crafts {
    /** need: ингредиент ("minecraft:x" или "#minecraft:logs") и сколько штук. */
    private record Recipe(String id, JsonObject json, Map<String, Integer> need) {}

    private static final int PER_PAGE = 36;
    /** Вкладки: значок и название. Номер вкладки 0 показывает всё. */
    private static final String[][] TABS = {
            {"chest", "Всё"}, {"iron_sword", "Оружие"}, {"iron_chestplate", "Броня"}, {"iron_pickaxe", "Инструменты"},
            {"totem_of_undying", "Талисманы"}, {"glass_bottle", "Зелья и гранаты"}, {"ender_eye", "Артефакты"}};
    private static final List<Recipe> ALL = load();

    private Crafts() {}

    private static String read(String path) {
        try (var in = Crafts.class.getResourceAsStream(path)) {
            return in == null ? null : new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            return null;
        }
    }

    private static List<Recipe> load() {
        List<Recipe> out = new ArrayList<>();
        String list = read("/tacticalmobs/craftlist.txt");
        if (list == null) return out;
        for (String id : list.split("\\s+")) {
            String text = read("/data/tacticalmobs/recipe/" + id + ".json");
            if (text == null) continue;
            JsonObject json = JsonParser.parseString(text).getAsJsonObject();
            Map<String, Integer> need = new LinkedHashMap<>();
            for (var e : json.getAsJsonArray("ingredients")) need.merge(e.getAsString(), 1, Integer::sum);
            out.add(new Recipe(id, json, need));
        }
        return out;
    }

    /** Готовый предмет рецепта; null, если игра не смогла его разобрать (причина пишется в лог). */
    private static ItemStack result(ServerPlayer p, Recipe r) {
        var ops = p.level().registryAccess().createSerializationContext(JsonOps.INSTANCE);
        return ItemStack.CODEC.parse(ops, r.json().get("result"))
                .resultOrPartial(error -> TacticalMobs.LOGGER.error(Lang.t("Рецепт %s: %s", r.id(), error)))
                .orElse(null);
    }

    /** Выдаёт предмет без ингредиентов (награда за квесты). */
    static void reward(ServerPlayer p, String id) {
        for (Recipe r : ALL) {
            if (!r.id().equals(id)) continue;
            ItemStack stack = result(p, r);
            if (stack != null) give(p, stack);
        }
    }

    private static void give(ServerPlayer p, ItemStack stack) {
        p.sendSystemMessage(Component.literal("§d  + ").append(stack.getHoverName()));
        if (!p.getInventory().add(stack)) p.drop(stack, false);
    }

    private static boolean fits(ItemStack stack, String ingredient) {
        // цепочки: нужен именно этот предмет мода, чары на нём не мешают
        if (ingredient.startsWith("unique:")) return Artifacts.id(stack).equals(ingredient.substring(7));
        if (stack.isEmpty() || stack.isEnchanted() || !Artifacts.id(stack).isEmpty()) return false;
        if (ingredient.equals("#minecraft:logs")) return stack.is(ItemTags.LOGS);
        Item item = Loot.item(ingredient);
        return item != null && stack.getItem() == item;
    }

    private static int count(ServerPlayer p, String ingredient) {
        var inv = p.getInventory();
        int n = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (fits(inv.getItem(i), ingredient)) n += inv.getItem(i).getCount();
        }
        return n;
    }

    private static Component name(String ingredient) {
        if (ingredient.startsWith("#")) return Component.translatable("любое бревно");
        if (ingredient.startsWith("unique:")) return uniqueName(ingredient.substring(7));
        Item item = Loot.item(ingredient);
        return item == null ? Component.literal(ingredient) : new ItemStack(item).getHoverName();
    }

    private static Component uniqueName(String id) {
        Component part = Parts.name(id);
        if (part != null) return part;
        for (Recipe r : ALL) {
            if (!r.id().equals(id)) continue;
            var components = r.json().getAsJsonObject("result").getAsJsonObject("components");
            var custom = components == null ? null : components.getAsJsonObject("minecraft:custom_name");
            if (custom != null) return custom.has("translate") ? Component.translatable(custom.get("translate").getAsString())
                    : Component.literal(custom.get("text").getAsString());
        }
        return Component.literal(id);
    }

    private static int category(Recipe r) {
        String id = r.id();
        String item = r.json().getAsJsonObject("result").get("id").getAsString();
        if (item.equals("minecraft:potion") || id.endsWith("_potion") || id.endsWith("_grenade")
                || id.endsWith("_bomb")) return 5;
        if (id.contains("totem") || id.contains("amulet") || id.equals("lucky_coin") || id.equals("lava_charm")) return 4;
        if (item.matches(".*(_helmet|_chestplate|_leggings|_boots|elytra)")) return 2;
        if (item.matches(".*(_pickaxe|_shovel|fishing_rod)") || id.equals("lumber_axe")) return 3;
        if (item.matches(".*(_sword|_axe|_hoe|bow|mace|trident|shield)")) return 1;
        return 6;
    }

    private static boolean affordable(ServerPlayer p, Recipe r) {
        for (var e : r.need().entrySet()) {
            if (count(p, e.getKey()) < e.getValue()) return false;
        }
        return true;
    }

    /** Чары с исходного предмета цепочки переходят на новый, если подходят ему и не конфликтуют. */
    private static void inherit(ItemStack from, ItemStack to) {
        for (var e : from.getEnchantments().entrySet()) {
            var enchantment = e.getKey();
            int level = e.getIntValue();
            int now = to.getEnchantments().getLevel(enchantment);
            if (level <= now || !enchantment.value().canEnchant(to)) continue;
            if (now == 0 && !to.getEnchantments().keySet().stream()
                    .allMatch(other -> Enchantment.areCompatible(enchantment, other))) continue;
            to.enchant(enchantment, level);
        }
    }

    private static void craft(ServerPlayer p, Recipe r) {
        if (!p.isCreative()) {
            for (var e : r.need().entrySet()) {
                if (count(p, e.getKey()) < e.getValue()) {
                    p.sendSystemMessage(Component.translatable("Не хватает: ").withStyle(ChatFormatting.RED).append(name(e.getKey())));
                    return;
                }
            }
        }
        ItemStack stack = result(p, r); // сначала проверяем результат, потом тратим ингредиенты
        if (stack == null) {
            p.sendSystemMessage(Component.translatable("Рецепт «%s» не читается игрой, подробности в логе.", r.id()).withStyle(ChatFormatting.RED));
            return;
        }
        if (!p.isCreative()) {
            var inv = p.getInventory();
            for (var e : r.need().entrySet()) {
                int left = e.getValue();
                for (int i = 0; i < inv.getContainerSize() && left > 0; i++) {
                    ItemStack in = inv.getItem(i);
                    if (!fits(in, e.getKey())) continue;
                    if (e.getKey().startsWith("unique:")) inherit(in, stack);
                    int n = Math.min(left, in.getCount());
                    in.shrink(n);
                    left -= n;
                }
            }
        }
        // как на верстаке: пустые вёдра и бутылки возвращаются
        if (!p.isCreative()) {
            for (var e : r.need().entrySet()) {
                if (e.getKey().endsWith("_bucket")) Loot.give(p, "minecraft:bucket", e.getValue());
                if (e.getKey().equals("minecraft:honey_bottle")) Loot.give(p, "minecraft:glass_bottle", e.getValue());
            }
        }
        give(p, stack);
    }

    static void open(ServerPlayer p) {
        int[] page = {0};
        int[] tab = {0};
        boolean[] ready = {false};
        boolean[] exchange = {false};
        Gui.open(p, Component.translatable("Крафты"), gui -> {
            if (exchange[0]) {
                gui.button(45, Gui.icon("arrow", Component.translatable("К рецептам").withStyle(ChatFormatting.WHITE)), () -> exchange[0] = false);
                gui.put(4, Gui.icon("emerald", Component.translatable("Обмен трофеев").withStyle(ChatFormatting.YELLOW), Component.translatable("%s любые другие детали", Parts.PRICE).withStyle(ChatFormatting.GRAY),
                        Component.translatable("на одну выбранную.").withStyle(ChatFormatting.GRAY)));
                Parts.exchangeMenu(p, gui);
                return;
            }
            gui.button(48, Gui.icon("emerald", Component.translatable("Обмен трофеев").withStyle(ChatFormatting.AQUA),
                    Component.translatable("%s детали редких мобов на нужную", Parts.PRICE).withStyle(ChatFormatting.GRAY)), () -> exchange[0] = true);
            List<Recipe> shown = ALL.stream()
                    .filter(r -> tab[0] == 0 || category(r) == tab[0])
                    .filter(r -> !ready[0] || affordable(p, r))
                    .toList();
            int pages = Math.max(1, (shown.size() + PER_PAGE - 1) / PER_PAGE);
            page[0] = Math.min(page[0], pages - 1);
            for (int i = 0; i < TABS.length; i++) {
                int index = i;
                gui.button(1 + i, Gui.icon(TABS[i][0], tab[0] == i
                        ? Component.literal("▶ ").append(Component.translatable(TABS[i][1])).withStyle(ChatFormatting.GREEN)
                        : Component.translatable(TABS[i][1]).withStyle(ChatFormatting.WHITE)), () -> {
                    tab[0] = index;
                    page[0] = 0;
                });
            }
            if (page[0] > 0) gui.button(45, Gui.icon("arrow", Component.translatable("Назад").withStyle(ChatFormatting.WHITE)), () -> page[0]--);
            if (page[0] < pages - 1) gui.button(53, Gui.icon("arrow", Component.translatable("Дальше").withStyle(ChatFormatting.WHITE)), () -> page[0]++);
            gui.button(47, Gui.icon(ready[0] ? "lime_dye" : "gray_dye",
                    ready[0] ? Component.translatable("Только то, что могу собрать").withStyle(ChatFormatting.GREEN) : Component.translatable("Показаны все рецепты").withStyle(ChatFormatting.GRAY),
                    Component.translatable("Нажми, чтобы переключить").withStyle(ChatFormatting.GRAY)), () -> {
                ready[0] = !ready[0];
                page[0] = 0;
            });
            gui.put(49, Gui.icon("crafting_table", Component.translatable("Уникальные предметы").withStyle(ChatFormatting.YELLOW), Component.translatable("Нажми на предмет, чтобы собрать").withStyle(ChatFormatting.GRAY),
                    Component.translatable("из инвентаря.").withStyle(ChatFormatting.GRAY), Component.translatable("Страница %s из %s", page[0] + 1, pages).withStyle(ChatFormatting.WHITE)));
            gui.button(51, Gui.icon("anvil", Component.translatable("Улучшить предмет в руке").withStyle(ChatFormatting.AQUA), Upgrades.info(p)), () -> Upgrades.apply(p));
            if (shown.isEmpty()) gui.put(22, Gui.icon("barrier", Component.translatable("Здесь пока нечего собрать").withStyle(ChatFormatting.GRAY)));
            int from = page[0] * PER_PAGE;
            for (int i = 0; i < Math.min(PER_PAGE, shown.size() - from); i++) {
                Recipe r = shown.get(from + i);
                ItemStack icon = result(p, r);
                if (icon == null) icon = Gui.icon("barrier", "§c" + r.id());
                List<Component> lore = new ArrayList<>();
                var old = icon.get(net.minecraft.core.component.DataComponents.LORE);
                if (old != null) lore.addAll(old.lines());
                for (var e : r.need().entrySet()) {
                    int have = count(p, e.getKey());
                    lore.add(Component.literal(have >= e.getValue() ? "✔ " : "✘ ").append(name(e.getKey()))
                            .append(" ×" + e.getValue()).withStyle(have >= e.getValue() ? ChatFormatting.GREEN : ChatFormatting.RED));
                }
                if (r.need().keySet().stream().anyMatch(k -> k.startsWith("unique:"))) {
                    lore.add(Component.translatable("Собирается только здесь. Чары исходника переносятся.").withStyle(ChatFormatting.LIGHT_PURPLE));
                }
                lore.add(affordable(p, r) || p.isCreative()
                        ? Component.translatable("Нажми, чтобы собрать").withStyle(ChatFormatting.YELLOW) : Component.translatable("Не хватает ингредиентов").withStyle(ChatFormatting.GRAY));
                icon.set(net.minecraft.core.component.DataComponents.LORE,
                        new net.minecraft.world.item.component.ItemLore(lore));
                gui.button(9 + i, icon, () -> craft(p, r));
            }
        });
    }
}
