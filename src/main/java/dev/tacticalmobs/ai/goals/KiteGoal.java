package dev.tacticalmobs.ai.goals;

import dev.tacticalmobs.ai.MobBrain;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.util.MobUtil;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * Стрелок (скелет, разбойник) не даёт подойти вплотную:
 * если игрок ближе порога, делает рывок назад (со спринтом), а потом снова стреляет.
 */
public class KiteGoal extends Goal {
    private final PathfinderMob mob;
    private Vec3 dest;
    private int ticks;

    public KiteGoal(PathfinderMob mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        var t = TacticalConfig.get().tactics;
        if (!MobUtil.isRanged(mob)) return false;
        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive()) return false;
        if (mob.level().getGameTime() < MobBrain.of(mob).nextKiteTime) return false;
        if (mob.distanceToSqr(target) > t.kiteTriggerDistance * t.kiteTriggerDistance) return false;

        dest = DefaultRandomPos.getPosAway(mob, (int) t.kiteRetreatDistance, 7, target.position());
        return dest != null;
    }

    @Override
    public boolean canContinueToUse() {
        return ticks < 40 && mob.getTarget() != null && !mob.getNavigation().isDone();
    }

    @Override
    public void start() {
        ticks = 0;
        MobBrain.of(mob).forceSprintUntil = mob.level().getGameTime() + 30;
        mob.getNavigation().moveTo(dest.x, dest.y, dest.z, 1.25);
    }

    @Override
    public void tick() {
        ticks++;
    }

    @Override
    public void stop() {
        MobBrain.of(mob).nextKiteTime = mob.level().getGameTime() + TacticalConfig.get().tactics.kiteCooldownTicks;
    }
}
