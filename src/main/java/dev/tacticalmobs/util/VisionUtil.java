package dev.tacticalmobs.util;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/** Собственная трассировка взгляда, понимающая «прозрачные» блоки из конфига. */
public final class VisionUtil {
    private static final double STEP = 0.25;

    private VisionUtil() {}

    /** Можно ли смотреть сквозь этот блок (воздух, без коллизии, стекло из конфига, открытые двери). */
    public static boolean isSeeThrough(BlockState s, Level level, BlockPos pos) {
        if (s.isAir()) return true;
        if (s.getCollisionShape(level, pos).isEmpty()) return true;
        if (s.hasProperty(BlockStateProperties.OPEN) && s.getValue(BlockStateProperties.OPEN)) {
            // открытые двери, люки, калитки
            return true;
        }
        return Matchers.SEE_THROUGH.matches(s);
    }

    /** Есть ли прямая видимость между точками с учётом прозрачных блоков. */
    public static boolean canSee(Level level, Vec3 from, Vec3 to) {
        Vec3 d = to.subtract(from);
        double len = d.length();
        if (len < 1.0E-4) return true;
        int steps = (int) Math.ceil(len / STEP);
        Vec3 step = d.scale(1.0 / steps);
        Vec3 p = from;
        BlockPos last = null;
        for (int i = 0; i <= steps; i++) {
            BlockPos bp = BlockPos.containing(p);
            if (!bp.equals(last)) {
                last = bp;
                if (!level.hasChunkAt(bp)) return false; // не подгружаем чанки ради зрения
                if (!isSeeThrough(level.getBlockState(bp), level, bp)) return false;
            }
            p = p.add(step);
        }
        return true;
    }

    /** Первый блок на линии, имеющий коллизию (то, что реально мешает пройти). */
    public static BlockPos findBarrier(Level level, Vec3 from, Vec3 to) {
        Vec3 d = to.subtract(from);
        double len = d.length();
        if (len < 1.0E-4) return null;
        int steps = (int) Math.ceil(len / STEP);
        Vec3 step = d.scale(1.0 / steps);
        Vec3 p = from;
        BlockPos last = null;
        for (int i = 0; i <= steps; i++) {
            BlockPos bp = BlockPos.containing(p);
            if (!bp.equals(last)) {
                last = bp;
                if (!level.hasChunkAt(bp)) return null;
                BlockState s = level.getBlockState(bp);
                if (!s.isAir() && !s.getCollisionShape(level, bp).isEmpty()) return bp;
            }
            p = p.add(step);
        }
        return null;
    }
}
