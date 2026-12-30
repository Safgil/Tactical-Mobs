package dev.tacticalmobs.content;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Руда, поставленная руками: бонусные кирки за неё ничего не дают. Хранится в данных мира.
 * Отметка не снимается: природная руда на этом месте заново не появится. Сдвиг поршнем не отслеживается.
 */
public final class PlacedOres {
    private PlacedOres() {}

    private static String key(Level level, BlockPos pos) {
        return "ore." + level.dimension() + "." + pos.asLong();
    }

    public static void mark(Level level, BlockPos pos, BlockState state) {
        String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        if (path.endsWith("_ore") || path.equals("ancient_debris")) Store.set(key(level, pos), 1);
    }

    static boolean placed(Level level, BlockPos pos) {
        return !Store.get(key(level, pos), "").isEmpty();
    }
}
