package dev.tacticalmobs.util;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Учёт блоков, которые мобы сами поставили (пиллар, мосты).
 * Нужен, чтобы моб не раскапывал только что поставленный блок: иначе получается цикл
 * «добыл, поставил, блоки кончились, раскопал свой же блок» и башня не растёт.
 * Всё работает только в серверном потоке, поэтому обычные HashMap.
 */
public final class PlacedBlocks {
    private PlacedBlocks() {}

    /** Сколько тиков блок считается «своим» (10 минут). */
    private static final long TTL = 12000L;
    private static final Map<ResourceKey<Level>, Map<Long, Long>> PLACED = new HashMap<>();
    private static final Map<UUID, Long> LAST_PLACE = new HashMap<>();

    public static void mark(ServerLevel level, BlockPos pos, Mob mob) {
        long now = level.getGameTime();
        Map<Long, Long> m = PLACED.computeIfAbsent(level.dimension(), k -> new HashMap<>());
        m.put(pos.asLong(), now + TTL);
        LAST_PLACE.put(mob.getUUID(), now);
        if (m.size() > 2048) cleanup(now);
    }

    public static boolean isPlaced(ServerLevel level, BlockPos pos) {
        Map<Long, Long> m = PLACED.get(level.dimension());
        if (m == null) return false;
        Long until = m.get(pos.asLong());
        if (until == null) return false;
        if (until < level.getGameTime()) {
            m.remove(pos.asLong());
            return false;
        }
        return true;
    }

    public static void forget(ServerLevel level, BlockPos pos) {
        Map<Long, Long> m = PLACED.get(level.dimension());
        if (m != null) m.remove(pos.asLong());
    }

    /** Моб ставил блок за последние ticks тиков, то есть, скорее всего, стоит на своей башне. */
    public static boolean recentlyBuilt(ServerLevel level, Mob mob, long ticks) {
        Long t = LAST_PLACE.get(mob.getUUID());
        return t != null && level.getGameTime() - t <= ticks;
    }

    public static void clear() {
        PLACED.clear();
        LAST_PLACE.clear();
    }

    private static void cleanup(long now) {
        for (Map<Long, Long> m : PLACED.values()) m.values().removeIf(until -> until < now);
        for (Iterator<Map.Entry<UUID, Long>> it = LAST_PLACE.entrySet().iterator(); it.hasNext(); ) {
            if (now - it.next().getValue() > TTL) it.remove();
        }
    }
}
