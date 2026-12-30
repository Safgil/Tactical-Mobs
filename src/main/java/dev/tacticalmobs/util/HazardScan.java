package dev.tacticalmobs.util;

import dev.tacticalmobs.config.TacticalConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

/** Разведка: лежит ли между мобом и целью лава или вода и нужен ли через неё мост. */
public final class HazardScan {
    /** На сколько блоков ниже берега ищем дно или поверхность жидкости. */
    private static final int DEPTH = 4;

    private HazardScan() {}

    /**
     * Переправа, ради которой мобу стоит строить мост, или null.
     * Лава: только если обычного пути к цели нет. Вода: мобы могут пройти и так, поэтому только широкая (bridge.minWaterWidth).
     */
    public static HazardLine.Crossing needed(PathfinderMob mob, LivingEntity target) {
        var cfg = TacticalConfig.get();
        var b = cfg.bridge;
        if (!b.enabled || !cfg.features.bridging || target == null || !target.isAlive()) return null;
        if (!Matchers.isBuilder(mob)) return null;
        // стрелку, который видит цель, переправляться незачем
        if (MobUtil.isRanged(mob) && mob.hasLineOfSight(target)) return null;
        if (mob.isInWater() || mob.isInLava()) return null;
        if (Math.abs(target.getY() - mob.getY()) > 4.0) return null;
        if (MobUtil.horizontalDistance(mob, target.position()) > b.maxScan) return null;

        ServerLevel level = MobUtil.level(mob);
        BlockPos floor = floorUnder(level, mob);
        if (floor == null) return null;
        BlockPos goal = target.blockPosition();
        HazardLine.Crossing c = HazardLine.find((x, z, y) -> probe(level, x, z, y),
                floor.getX(), floor.getY(), floor.getZ(), goal.getX(), goal.getZ(), Math.min(b.maxWidth, 62));
        if (c == null) return null;
        if (c.type() == HazardLine.Type.WATER) {
            return b.overWater && c.width() >= b.minWaterWidth ? c : null;
        }
        return MobUtil.unreachable(mob, target) ? c : null;
    }

    /** Блок, на котором стоит моб. На краю обрыва клетка под центром бывает пустой, тогда берём соседнюю. */
    private static BlockPos floorUnder(ServerLevel level, PathfinderMob mob) {
        BlockPos under = mob.blockPosition().below();
        if (solid(level, under)) return under;
        BlockPos best = null;
        double bestD = 1.0;
        for (BlockPos p : new BlockPos[]{under.north(), under.south(), under.east(), under.west()}) {
            double d = Math.hypot(mob.getX() - (p.getX() + 0.5), mob.getZ() - (p.getZ() + 0.5));
            if (d < bestD && solid(level, p)) {
                best = p;
                bestD = d;
            }
        }
        return best;
    }

    private static boolean solid(ServerLevel level, BlockPos p) {
        return !level.getBlockState(p).getCollisionShape(level, p).isEmpty();
    }

    private static HazardLine.Probe probe(ServerLevel level, int x, int z, int floorY) {
        BlockPos floor = new BlockPos(x, floorY, z);
        if (!level.hasChunkAt(floor)) return new HazardLine.Probe(HazardLine.Cell.WALL, floorY, false);

        BlockPos feet = floor.above();
        if (level.getBlockState(feet).getFluidState().is(FluidTags.LAVA)) {
            // настил придётся поднять на блок: над ним нужно два свободных
            boolean room = !solid(level, floor.above(2)) && !solid(level, floor.above(3));
            return new HazardLine.Probe(room ? HazardLine.Cell.LAVA : HazardLine.Cell.WALL, floorY, true);
        }
        if (solid(level, feet)) { // ступенька вверх или стена
            boolean step = !solid(level, floor.above(2)) && !solid(level, floor.above(3));
            return new HazardLine.Probe(step ? HazardLine.Cell.SOLID : HazardLine.Cell.WALL, floorY + 1, false);
        }
        if (solid(level, floor.above(2))) return new HazardLine.Probe(HazardLine.Cell.WALL, floorY, false);

        for (int depth = 0; depth <= DEPTH; depth++) {
            BlockPos p = floor.below(depth);
            BlockState s = level.getBlockState(p);
            if (!s.getCollisionShape(level, p).isEmpty()) {
                return new HazardLine.Probe(depth <= 1 ? HazardLine.Cell.SOLID : HazardLine.Cell.GAP, floorY - depth, false);
            }
            FluidState f = s.getFluidState();
            if (f.is(FluidTags.LAVA)) return new HazardLine.Probe(HazardLine.Cell.LAVA, floorY, false);
            if (f.is(FluidTags.WATER)) return new HazardLine.Probe(HazardLine.Cell.WATER, floorY, false);
        }
        return new HazardLine.Probe(HazardLine.Cell.GAP, floorY, false);
    }
}
