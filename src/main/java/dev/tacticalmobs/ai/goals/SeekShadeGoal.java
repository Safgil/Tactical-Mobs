package dev.tacticalmobs.ai.goals;

import dev.tacticalmobs.util.CoverFinder;
import dev.tacticalmobs.util.MobUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** Горящий под открытым небом моб без цели бежит в ближайшую тень, а не стоит и горит. */
public class SeekShadeGoal extends Goal {
    private final PathfinderMob mob;
    private Vec3 dest;
    private int cooldown;
    private int ticks;

    public SeekShadeGoal(PathfinderMob mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        if (mob.getTarget() != null || !mob.isOnFire()) return false;
        if (--cooldown > 0) return false;
        cooldown = 20;
        ServerLevel level = MobUtil.level(mob);
        if (!level.canSeeSky(mob.blockPosition())) return false;

        RandomSource r = mob.getRandom();
        BlockPos origin = mob.blockPosition();
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        for (int i = 0; i < 24; i++) {
            BlockPos p = origin.offset(r.nextInt(29) - 14, r.nextInt(5) - 2, r.nextInt(29) - 14);
            if (!CoverFinder.isStandable(level, p) || level.canSeeSky(p)) continue;
            double d = origin.distSqr(p);
            if (d < bestD) {
                Path path = mob.getNavigation().createPath(p, 0);
                if (path != null && path.canReach()) {
                    best = p;
                    bestD = d;
                }
            }
        }
        if (best == null) return false;
        dest = Vec3.atBottomCenterOf(best);
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return ticks < 200 && mob.getTarget() == null && !mob.getNavigation().isDone();
    }

    @Override
    public void start() {
        ticks = 0;
        mob.getNavigation().moveTo(dest.x, dest.y, dest.z, 1.2);
    }

    @Override
    public void tick() {
        ticks++;
    }
}
