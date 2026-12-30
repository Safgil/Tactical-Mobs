package dev.tacticalmobs.util;

import dev.tacticalmobs.util.Lang;
import dev.tacticalmobs.TacticalMobs;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/** Сопоставление блока со списком из конфига: "minecraft:torch" или тег "#c:glass_blocks". */
public final class BlockMatcher {
    private final List<Predicate<BlockState>> predicates = new ArrayList<>();

    public BlockMatcher(List<String> entries) {
        for (String raw : entries) {
            String e = raw.trim();
            if (e.isEmpty()) continue;
            try {
                if (e.startsWith("#")) {
                    TagKey<Block> tag = TagKey.create(Registries.BLOCK, Ids.parse(e.substring(1)));
                    predicates.add(s -> s.is(tag));
                } else {
                    Optional<Block> block = BuiltInRegistries.BLOCK.getOptional(Ids.parse(e));
                    if (block.isPresent()) {
                        Block b = block.get();
                        predicates.add(s -> s.is(b));
                    } else {
                        TacticalMobs.LOGGER.warn(Lang.t("Неизвестный блок в конфиге: %s", e));
                    }
                }
            } catch (Exception ex) {
                TacticalMobs.LOGGER.warn(Lang.t("Не удалось разобрать запись конфига '%s': %s", e, ex.toString()));
            }
        }
    }

    public boolean matches(BlockState state) {
        for (Predicate<BlockState> p : predicates) {
            if (p.test(state)) return true;
        }
        return false;
    }
}
