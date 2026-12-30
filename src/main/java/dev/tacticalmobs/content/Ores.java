package dev.tacticalmobs.content;

import dev.tacticalmobs.TacticalMobs;
import dev.tacticalmobs.util.Ids;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.GenerationStep;

/** Шесть руд для крафта уникальных предметов. Генерация описана в data/.../worldgen. */
public final class Ores {
    private static final String[][] ORES = {
            {"lunar_ore", "lunar_shard"},
            {"ruby_ore", "ember_ruby"},
            {"storm_ore", "storm_crystal"},
            {"sapphire_ore", "frost_sapphire"},
            {"void_ore", "void_core"},
            {"amber_ore", "life_amber"}
    };

    private Ores() {}

    public static void register() {
        for (String[] ore : ORES) {
            var id = Ids.of(TacticalMobs.MOD_ID, ore[0]);
            ResourceKey<Block> blockKey = ResourceKey.create(Registries.BLOCK, id);
            ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, id);
            Block block = Registry.register(BuiltInRegistries.BLOCK, blockKey, new Block(BlockBehaviour.Properties.of()
                    .setId(blockKey).strength(3.0F, 3.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
            Registry.register(BuiltInRegistries.ITEM, itemKey,
                    new BlockItem(block, new Item.Properties().setId(itemKey).useBlockDescriptionPrefix()));
            ResourceKey<Item> gemKey = ResourceKey.create(Registries.ITEM, Ids.of(TacticalMobs.MOD_ID, ore[1]));
            Registry.register(BuiltInRegistries.ITEM, gemKey, new Item(new Item.Properties().setId(gemKey)));

            BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.UNDERGROUND_ORES,
                    ResourceKey.create(Registries.PLACED_FEATURE, id));
        }
    }
}
