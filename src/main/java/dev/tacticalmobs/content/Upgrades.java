package dev.tacticalmobs.content;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.Set;

/** Улучшение активных предметов за жетоны и алмазы: каждый уровень сокращает перезарядку на 10%, всего с бронёй мага не больше 40%. */
final class Upgrades {
    static final int MAX = 3;
    private static final Set<String> ACTIVE = Set.of("grapple", "freeze_staff", "golem_horn", "blink_fang", "flame_staff",
            "storm_rod", "healer_censer", "gravity_orb", "war_drum", "shadow_cloak", "ore_rod", "phoenix_feather",
            "death_compass", "endless_loaf");

    private Upgrades() {}

    static int level(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? 0 : Math.max(0, Math.min(MAX, data.copyTag().getIntOr("tm_level", 0)));
    }

    /** Перезарядка с учётом уровня предмета, который сейчас в руках. */
    static int cooldown(ServerPlayer p, String what, int seconds) {
        ItemStack stack = Artifacts.id(p.getMainHandItem()).equals(what) ? p.getMainHandItem() : p.getOffhandItem();
        if (!Artifacts.id(stack).equals(what)) return seconds;
        float factor = (100 - 10 * level(stack)) / 100.0F * Crafts100.cooldownFactor(p);
        return Math.max(1, Math.round(seconds * Math.max(0.6F, factor)));
    }

    private static int tokenCost(int next) { return 15 * next; }

    private static int diamondCost(int next) { return 2 * next; }

    /** Строки подсказки для кнопки в /crafts. */
    static Object[] info(ServerPlayer p) {
        ItemStack stack = p.getMainHandItem();
        if (!ACTIVE.contains(Artifacts.id(stack))) return new Object[]{Component.translatable("Возьми в руку предмет с перезарядкой").withStyle(ChatFormatting.GRAY)};
        int now = level(stack);
        if (now >= MAX) return new Object[]{Component.translatable("Улучшен полностью").withStyle(ChatFormatting.GREEN)};
        return new Object[]{Component.translatable("Уровень %s из %s", now, MAX).withStyle(ChatFormatting.GRAY),
                Component.translatable("Перезарядка -10%% за уровень").withStyle(ChatFormatting.GRAY), Component.translatable("С бронёй мага не больше -40%%").withStyle(ChatFormatting.DARK_GRAY),
                Component.translatable("Цена: %s жет. и алмазов: %s", tokenCost(now + 1), diamondCost(now + 1)).withStyle(ChatFormatting.GOLD), Component.translatable("Нажми, чтобы улучшить").withStyle(ChatFormatting.YELLOW)};
    }

    static void apply(ServerPlayer p) {
        ItemStack stack = p.getMainHandItem();
        if (!ACTIVE.contains(Artifacts.id(stack))) return;
        int next = level(stack) + 1;
        if (next > MAX) return;
        var diamond = Loot.item("minecraft:diamond");
        var inv = p.getInventory();
        int have = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.getItem() == diamond && Artifacts.id(s).isEmpty()) have += s.getCount();
        }
        if (Progression.tokens(p) < tokenCost(next) || have < diamondCost(next)) {
            p.sendSystemMessage(Component.translatable("Не хватает жетонов или алмазов.").withStyle(ChatFormatting.RED));
            return;
        }
        int left = diamondCost(next);
        for (int i = 0; i < inv.getContainerSize() && left > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (s.getItem() != diamond || !Artifacts.id(s).isEmpty()) continue;
            int n = Math.min(left, s.getCount());
            s.shrink(n);
            left -= n;
        }
        Progression.addTokens(p, -tokenCost(next));
        CompoundTag tag = stack.get(DataComponents.CUSTOM_DATA).copyTag();
        tag.putInt("tm_level", next);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        p.sendSystemMessage(Component.translatable("Предмет улучшен до уровня %s.", next).withStyle(ChatFormatting.GOLD));
    }
}
