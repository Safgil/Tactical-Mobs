package dev.tacticalmobs.content;

import dev.tacticalmobs.util.Ids;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

/** Выдача наград по строке "minecraft:diamond:3" списком через запятую. */
public final class Loot {
    private Loot() {}

    public static Item item(String id) {
        return BuiltInRegistries.ITEM.getOptional(Ids.parse(id)).orElse(null);
    }

    /** Зелье по записи "potion/healing" или "splash/healing"; null, если это не зелье или такого нет. */
    static ItemStack potion(String name) {
        int slash = name.indexOf('/');
        if (slash < 0) return null;
        Item base = name.startsWith("splash/") ? Items.SPLASH_POTION : Items.POTION;
        return BuiltInRegistries.POTION.get(Ids.parse("minecraft:" + name.substring(slash + 1)))
                .map(holder -> PotionContents.createItemStack(base, holder)).orElse(null);
    }

    /** Все ли предметы из записи есть в игре (проверяется до списания жетонов). */
    static boolean exists(String spec) {
        for (String part : spec.split(",")) {
            String name = part.substring(0, part.lastIndexOf(':')).trim();
            if (name.startsWith("*")) name = name.substring(1);
            if (name.contains("/") ? potion(name) == null : item("minecraft:" + name) == null) return false;
        }
        return true;
    }

    public static void giveAll(ServerPlayer p, String spec) {
        for (String part : spec.split(",")) {
            int cut = part.lastIndexOf(':');
            if (cut <= 0) continue;
            String name = part.substring(0, cut).trim();
            int count = Integer.parseInt(part.substring(cut + 1).trim());
            if (name.contains("/")) {
                for (int i = 0; i < count; i++) {
                    ItemStack stack = potion(name);
                    if (stack == null) break;
                    p.sendSystemMessage(Component.literal("§a  + ").append(stack.getHoverName()));
                    if (!p.getInventory().add(stack)) p.drop(stack, false);
                }
            } else if (name.startsWith("*")) giveEnchanted(p, "minecraft:" + name.substring(1));
            else give(p, "minecraft:" + name, count);
        }
    }

    private static void giveEnchanted(ServerPlayer p, String id) {
        Item item = item(id);
        if (item == null) return;
        var access = p.level().registryAccess();
        var pool = access.lookupOrThrow(Registries.ENCHANTMENT).get(EnchantmentTags.ON_RANDOM_LOOT);
        ItemStack stack = EnchantmentHelper.enchantItem(p.getRandom(), new ItemStack(item), 25, access, pool);
        p.sendSystemMessage(Component.literal("§b  + ").append(stack.getHoverName()).append(Component.translatable(" (с чарами)")));
        if (!p.getInventory().add(stack)) p.drop(stack, false);
    }

    /** Случайный набор из перечисленных. */
    public static void giveOneOf(ServerPlayer p, String... specs) {
        giveAll(p, specs[p.getRandom().nextInt(specs.length)]);
    }

    public static void give(ServerPlayer p, String id, int count) {
        Item item = item(id);
        if (item == null || count <= 0) return;
        p.sendSystemMessage(Component.literal("§a  + ").append(new ItemStack(item).getHoverName()).append(" x" + count));
        while (count > 0) {
            ItemStack stack;
            if (item == Items.ENCHANTED_BOOK) {
                var access = p.level().registryAccess();
                var pool = access.lookupOrThrow(Registries.ENCHANTMENT).get(EnchantmentTags.ON_RANDOM_LOOT);
                stack = EnchantmentHelper.enchantItem(p.getRandom(), new ItemStack(Items.BOOK), 30, access, pool);
            } else {
                stack = new ItemStack(item, Math.min(count, new ItemStack(item).getMaxStackSize()));
            }
            count -= stack.getCount();
            if (!p.getInventory().add(stack)) p.drop(stack, false);
        }
    }
}
