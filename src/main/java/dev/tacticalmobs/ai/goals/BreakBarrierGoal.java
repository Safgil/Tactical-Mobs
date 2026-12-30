package dev.tacticalmobs.ai.goals;

import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.util.BlockBreaker;
import dev.tacticalmobs.util.Griefing;
import dev.tacticalmobs.util.MobUtil;
import dev.tacticalmobs.util.Matchers;
import dev.tacticalmobs.util.VisionUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * Ближний бой: если игрока видно, но дойти нельзя из-за стекла/двери/забора/листвы,
 * моб подходит и ломает преграду (с анимацией трещин).
 */
public class BreakBarrierGoal extends Goal {
    private final PathfinderMob mob;
    private final BlockBreaker breaker = new BlockBreaker();
    private BlockPos barrier;
    private int recheck;
    private long giveUpAt;
    private int repath;

    public BreakBarrierGoal(PathfinderMob mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (!TacticalConfig.get().features.breakBarriers) return false;
        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive()) return false;
        if (--recheck > 0) return false;
        recheck = 20;
        if (mob.distanceToSqr(target) > 24 * 24) return false;
        if (!MobUtil.unreachable(mob, target)) return false; // дорога есть, ломать ничего не нужно

        ServerLevel level = MobUtil.level(mob);
        if (!Griefing.allowed(level)) return false;
        BlockPos b = VisionUtil.findBarrier(level, mob.getEyePosition(), target.getEyePosition());
        if (b == null || !Matchers.BREAKABLE.matches(level.getBlockState(b))) return false;
        barrier = b;
        repath = 0;
        giveUpAt = level.getGameTime() + 200 + TacticalConfig.get().vision.breakTicks * 2L;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        LivingEntity target = mob.getTarget();
        if (barrier == null || target == null || !target.isAlive()) return false;
        if (mob.level().getGameTime() > giveUpAt) return false; // не добрались: не стоим вечно
        return Matchers.BREAKABLE.matches(MobUtil.level(mob).getBlockState(barrier));
    }

    @Override
    public void tick() {
        // tick() может прийти ещё раз до проверки canContinueToUse (она идёт через тик), поле уже обнулено
        if (barrier == null) return;
        ServerLevel level = MobUtil.level(mob);
        Vec3 center = Vec3.atCenterOf(barrier);
        if (mob.distanceToSqr(center) > 6.25) {
            // не tickCount % 10: цель тикает через раз, и у половины мобов он там всегда нечётный
            if (--repath <= 0) {
                repath = 5;
                mob.getNavigation().moveTo(center.x, center.y, center.z, 1.0);
            }
            return;
        }
        mob.getNavigation().stop();
        mob.getLookControl().setLookAt(center);
        breaker.begin(level, mob, barrier);
        if (breaker.tick(level, mob, TacticalConfig.get().vision.breakTicks)) {
            barrier = null;
            recheck = 0;
        }
    }

    @Override
    public void stop() {
        breaker.cancel(MobUtil.level(mob), mob);
        barrier = null;
        recheck = 10;
    }
}
