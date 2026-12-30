package dev.tacticalmobs.content;

import dev.tacticalmobs.util.Lang;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.tacticalmobs.TacticalMobs;
import dev.tacticalmobs.util.Ids;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Вкладка творческого режима: всё из /crafts и предметы самого мода. JEI берёт свой список отсюда же. */
public final class CreativeTab {
    private CreativeTab() {}

    public static void register() {
        var key = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Ids.of(TacticalMobs.MOD_ID, "items"));
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, key, FabricCreativeModeTab.builder()
                .title(Component.literal("Tactical Mobs"))
                .icon(() -> new ItemStack(Loot.item("tacticalmobs:lunar_shard")))
                .displayItems((parameters, output) -> {
                    List<ItemStack> stacks = new ArrayList<>(crafted(parameters.holders()));
                    stacks.addAll(Parts.all());
                    // руды, самоцветы, оберег: всё, что мод регистрирует как отдельный предмет
                    for (var item : BuiltInRegistries.ITEM) {
                        if (BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(TacticalMobs.MOD_ID)) {
                            stacks.add(new ItemStack(item));
                        }
                    }
                    // одинаковый предмет дважды вкладка не принимает (оберег есть и в рецептах, и в реестре)
                    List<ItemStack> added = new ArrayList<>();
                    for (ItemStack stack : stacks) {
                        if (added.stream().anyMatch(a -> ItemStack.isSameItemSameComponents(a, stack))) continue;
                        added.add(stack);
                        output.accept(stack);
                    }
                })
                .build());
    }

    /** Результаты рецептов из craftlist.txt, по одной штуке. */
    private static List<ItemStack> crafted(HolderLookup.Provider holders) {
        List<ItemStack> out = new ArrayList<>();
        var ops = holders.createSerializationContext(JsonOps.INSTANCE);
        String list = read("/tacticalmobs/craftlist.txt");
        if (list == null) return out;
        for (String id : list.trim().split("\\s+")) {
            String text = read("/data/tacticalmobs/recipe/" + id + ".json");
            if (text == null) continue;
            var result = JsonParser.parseString(text).getAsJsonObject().get("result");
            ItemStack.CODEC.parse(ops, result)
                    .resultOrPartial(error -> TacticalMobs.LOGGER.error(Lang.t("Рецепт %s: %s", id, error)))
                    .ifPresent(stack -> {
                        stack.setCount(1); // вкладка принимает только по одной штуке
                        out.add(stack);
                    });
        }
        return out;
    }

    private static String read(String path) {
        try (var in = CreativeTab.class.getResourceAsStream(path)) {
            return in == null ? null : new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            return null;
        }
    }
}
