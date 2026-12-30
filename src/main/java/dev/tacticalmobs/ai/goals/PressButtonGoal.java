package dev.tacticalmobs.ai.goals;

import dev.tacticalmobs.ai.MobBrain;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.util.MobUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** Если до цели не добраться, умный моб ищет рядом кнопку/рычаг и нажимает его (вдруг откроется дверь). */
public class PressButtonGoal extends Goal {
    private final PathfinderMob mob;
    private BlockPos switchPos;
    private int recheck;
    private int giveUp;

    public PressButtonGoal(PathfinderMob mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        if (!TacticalConfig.get().features.pressButtons) return false;
        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive()) return false;
        if (mob.level().getGameTime() < MobBrain.of(mob).nextButtonTime) return false;
        if (--recheck > 0) return false;
        recheck = 40;
        if (!MobUtil.unreachable(mob, target)) return false;
        switchPos = findSwitch();
        return switchPos != null;
    }

    @Override
    public boolean canContinueToUse() {
        return switchPos != null && mob.getTarget() != null && giveUp > 0;
    }

    @Override
    public void start() {
        giveUp = 200;
        Vec3 c = Vec3.atCenterOf(switchPos);
        mob.getNavigation().moveTo(c.x, c.y, c.z, 1.0);
    }

    @Override
    public void tick() {
        // tick() может прийти ещё раз до проверки canContinueToUse (она идёт через тик), поле уже обнулено
        if (switchPos == null) return;
        giveUp--;
        ServerLevel level = MobUtil.level(mob);
        Vec3 c = Vec3.atCenterOf(switchPos);
        mob.getLookControl().setLookAt(c);
        if (mob.distanceToSqr(c) <= 4.0) {
            BlockState s = level.getBlockState(switchPos);
            Block b = s.getBlock();
            mob.swing(InteractionHand.MAIN_HAND);
            if (b instanceof ButtonBlock button) {
                button.press(s, level, switchPos, null);
            } else if (b instanceof LeverBlock lever) {
                lever.pull(s, level, switchPos, null);
            }
            MobBrain.of(mob).nextButtonTime = level.getGameTime() + 200;
            switchPos = null;
        } else if (mob.getNavigation().isDone()) {
            mob.getNavigation().moveTo(c.x, c.y, c.z, 1.0);
        }
    }

    @Override
    public void stop() {
        switchPos = null;
        mob.getNavigation().stop();
    }

    /** Ближайшая доступная кнопка (не нажатая) или рычаг в радиусе 10 блоков. */
    private BlockPos findSwitch() {
        ServerLevel level = MobUtil.level(mob);
        BlockPos origin = mob.blockPosition();
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        for (BlockPos p : BlockPos.betweenClosed(origin.offset(-10, -3, -10), origin.offset(10, 3, 10))) {
            BlockState s = level.getBlockState(p);
            Block b = s.getBlock();
            boolean ok = (b instanceof ButtonBlock && !s.getValue(BlockStateProperties.POWERED)) || b instanceof LeverBlock;
            if (!ok) continue;
            double d = origin.distSqr(p);
            if (d < bestD) {
                Path path = mob.getNavigation().createPath(p, 1);
                if (path != null && path.canReach()) {
                    best = p.immutable();
                    bestD = d;
                }
            }
        }
        return best;
    }
}
