package dev.tacticalmobs.util;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Поиск укрытия: точки рядом с мобом, которую не видно с позиции угрозы. */
public final class CoverFinder {
    private CoverFinder() {}

    public static BlockPos find(PathfinderMob mob, Entity threat, int radius) {
        ServerLevel level = MobUtil.level(mob);
        RandomSource r = mob.getRandom();
        BlockPos origin = mob.blockPosition();
        Vec3 eye = threat.getEyePosition();
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;

        for (int i = 0; i < 20; i++) {
            BlockPos pos = origin.offset(r.nextInt(radius * 2 + 1) - radius, r.nextInt(5) - 2, r.nextInt(radius * 2 + 1) - radius);
            if (!isStandable(level, pos)) continue;
            Vec3 head = Vec3.atBottomCenterOf(pos).add(0, 1.5, 0);
            if (VisionUtil.canSee(level, eye, head)) continue; // видно с позиции угрозы, не укрытие
            double d = origin.distSqr(pos);
            if (d < bestDist) {
                Path path = mob.getNavigation().createPath(pos, 0);
                if (path != null && path.canReach()) {
                    best = pos;
                    bestDist = d;
                }
            }
        }
        return best;
    }

    /** Ближайшая точка, где можно стоять, около (x, y, z): ищем от +3 до -4 блоков по вертикали. */
    public static BlockPos groundNear(ServerLevel level, double x, double y, double z) {
        BlockPos base = BlockPos.containing(x, y, z);
        for (int dy = 3; dy >= -4; dy--) {
            BlockPos p = base.offset(0, dy, 0);
            if (isStandable(level, p)) return p;
        }
        return null;
    }

    /** Можно ли встать в точку: свободно на уровне ног и головы, снизу твёрдый блок. */
    public static boolean isStandable(ServerLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) return false;
        BlockState feet = level.getBlockState(pos);
        BlockState head = level.getBlockState(pos.above());
        BlockState below = level.getBlockState(pos.below());
        return feet.getCollisionShape(level, pos).isEmpty()
                && head.getCollisionShape(level, pos.above()).isEmpty()
                && below.isFaceSturdy(level, pos.below(), Direction.UP);
    }
}
