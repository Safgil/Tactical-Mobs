package dev.tacticalmobs.ai.goals;

import dev.tacticalmobs.ai.MobBrain;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** Принудительное движение: приманка (к точке) или паника и бегство (от точки). */
public class ForcedMoveGoal extends Goal {
    private final PathfinderMob mob;
    private int ticks;

    public ForcedMoveGoal(PathfinderMob mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        MobBrain.State st = MobBrain.of(mob);
        return st.forcedPos != null && mob.level().getGameTime() < st.forcedUntil;
    }

    @Override
    public void start() {
        ticks = 0;
    }

    @Override
    public void tick() {
        if (ticks++ % 5 != 0) return;
        MobBrain.State st = MobBrain.of(mob);
        if (st.forcedPos == null) return;
        Vec3 dest = st.forcedPos;
        if (st.forcedAway) {
            if (!mob.getNavigation().isDone()) return;
            dest = DefaultRandomPos.getPosAway(mob, 16, 7, st.forcedPos);
            if (dest == null) return;
        }
        mob.getNavigation().moveTo(dest.x, dest.y, dest.z, 1.25);
    }

    @Override
    public void stop() {
        mob.getNavigation().stop();
    }
}
