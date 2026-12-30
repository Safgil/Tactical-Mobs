package dev.tacticalmobs.content;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToDoubleFunction;

/**
 * База игрока: кровать, а без неё самое посещаемое место. Сундуки и бочки в 25 блоках от неё
 * входят в богатство. Пока база не загружена, действует последний подсчёт.
 */
final class BaseStorage {
    private static final int RADIUS = 25;
    private static final int MAX_PLACES = 16;

    private BaseStorage() {}

    /** Раз в 10 секунд: запоминает, где бывает игрок. Места — квадраты 16x16, записи "x:y:z:счёт". */
    static void visit(ServerPlayer p) {
        BlockPos at = p.blockPosition();
        int cx = at.getX() >> 4, cz = at.getZ() >> 4;
        List<int[]> places = places(p);
        int[] found = null, weakest = null;
        for (int[] place : places) {
            if (place[0] >> 4 == cx && place[2] >> 4 == cz) found = place;
            if (weakest == null || place[3] < weakest[3]) weakest = place;
        }
        if (found != null) {
            found[1] = at.getY();
            found[3]++;
        } else {
            if (places.size() >= MAX_PLACES) places.remove(weakest);
            places.add(new int[]{(cx << 4) + 8, at.getY(), (cz << 4) + 8, 1});
        }
        StringBuilder out = new StringBuilder();
        for (int[] q : places) out.append(q[0]).append(':').append(q[1]).append(':').append(q[2]).append(':').append(q[3]).append(';');
        Store.set("visit." + p.getUUID(), out);
    }

    private static List<int[]> places(ServerPlayer p) {
        List<int[]> out = new ArrayList<>();
        for (String part : Store.get("visit." + p.getUUID(), "").split(";")) {
            String[] a = part.split(":");
            if (a.length != 4) continue;
            try {
                out.add(new int[]{Integer.parseInt(a[0]), Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3])});
            } catch (NumberFormatException ignored) {
                // испорченную запись пропускаем
            }
        }
        return out;
    }

    static BlockPos center(ServerPlayer p, ServerLevel level) {
        BlockPos bed = Store.parsePos(Store.get("bed." + p.getUUID(), ""));
        if (bed != null && (!level.hasChunkAt(bed) || level.getBlockState(bed).getBlock() instanceof BedBlock)) return bed;
        int[] best = null;
        for (int[] place : places(p)) if (best == null || place[3] > best[3]) best = place;
        return best == null ? null : new BlockPos(best[0], best[1], best[2]);
    }

    /** Пересчитывает сундуки, если вся область базы загружена. */
    static void scan(ServerPlayer p, ServerLevel level, ToDoubleFunction<Container> value) {
        BlockPos c = center(p, level);
        if (c == null) return;
        int x0 = (c.getX() - RADIUS) >> 4, x1 = (c.getX() + RADIUS) >> 4;
        int z0 = (c.getZ() - RADIUS) >> 4, z1 = (c.getZ() + RADIUS) >> 4;
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) if (!level.hasChunk(x, z)) return;
        }
        double sum = 0;
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                for (var be : level.getChunk(x, z).getBlockEntities().values()) {
                    if (!(be instanceof ChestBlockEntity || be instanceof BarrelBlockEntity)) continue;
                    if (be.getBlockPos().distSqr(c) > RADIUS * RADIUS) continue;
                    // нетронутый сундук из постройки: заглянув в него, мы бы создали лут
                    if (be instanceof RandomizableContainer loot && loot.getLootTable() != null) continue;
                    sum += value.applyAsDouble((Container) be);
                }
            }
        }
        Store.set("chestval." + p.getUUID(), (int) Math.min(100000, sum));
    }

    static int chestValue(ServerPlayer p) {
        return Store.getInt("chestval." + p.getUUID());
    }
}
