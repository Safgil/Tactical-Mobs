package dev.tacticalmobs.ai.goals;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;

import java.util.EnumSet;

/** Помогает враждебным мобам использовать непрерывные лестничные пролёты для смены этажа. */
public final class LadderClimbGoal extends Goal {
    private final PathfinderMob mob;
    private int ladderX;
    private int ladderZ;
    private int bottomY;
    private int topY;
    private int repathTicks;

    public LadderClimbGoal(PathfinderMob mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.JUMP));
    }

    @Override
    public boolean canUse() {
        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive() || mob.level().isClientSide()) return false;
        int dy = target.blockPosition().getY() - mob.blockPosition().getY();
        if (Math.abs(dy) < 2 || Math.abs(dy) > 16) return false;
        return findLadder(target);
    }

    @Override
    public boolean canContinueToUse() {
        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive()) return false;
        int dy = target.blockPosition().getY() - mob.blockPosition().getY();
        if (Math.abs(dy) <= 1 || Math.abs(dy) > 18) return false;
        return hasLadderColumn(mob.level(), ladderX, ladderZ, bottomY, topY)
                && horizontalDistanceToLadder() < 10.0;
    }

    @Override
    public void start() {
        repathTicks = 0;
    }

    @Override
    public void stop() {
        mob.setJumping(false);
        mob.getNavigation().stop();
    }

    @Override
    public void tick() {
        LivingEntity target = mob.getTarget();
        if (target == null) return;
        boolean ascending = target.getY() > mob.getY();
        double ladderCenterX = ladderX + 0.5;
        double ladderCenterZ = ladderZ + 0.5;
        double dx = ladderCenterX - mob.getX();
        double dz = ladderCenterZ - mob.getZ();
        double horizontalSq = dx * dx + dz * dz;

        mob.setJumping(ascending);
        if (horizontalSq > 1.15 * 1.15) {
            // Сначала подходим к нижней/верхней части выбранной лестничной колонны.
            double approachY = Math.max(bottomY, Math.min(topY, mob.getY()));
            if (repathTicks-- <= 0 || !mob.getNavigation().isInProgress()) {
                mob.getNavigation().moveTo(ladderCenterX, approachY, ladderCenterZ, 1.0);
                repathTicks = 8;
            }
        } else {
            // Когда моб касается лестницы, ведём его вдоль её вертикальной оси.
            if (repathTicks-- <= 0 || !mob.getNavigation().isInProgress()) {
                mob.getNavigation().moveTo(ladderCenterX, target.getY(), ladderCenterZ, 1.0);
                repathTicks = 5;
            }
            if (!ascending && mob.onClimbable()) {
                var velocity = mob.getDeltaMovement();
                mob.setDeltaMovement(velocity.x, Math.min(velocity.y, -0.12), velocity.z);
            }
        }
    }

    private boolean findLadder(LivingEntity target) {
        Level level = mob.level();
        int mobY = mob.blockPosition().getY();
        int targetY = target.blockPosition().getY();
        int bottom = Math.min(mobY, targetY);
        int top = Math.max(mobY, targetY);
        BlockPos origin = mob.blockPosition();
        BlockPos targetPos = target.blockPosition();
        double best = Double.MAX_VALUE;
        boolean found = false;

        for (int x = origin.getX() - 8; x <= origin.getX() + 8; x++) {
            for (int z = origin.getZ() - 8; z <= origin.getZ() + 8; z++) {
                double mobDist = sq(x + 0.5 - mob.getX()) + sq(z + 0.5 - mob.getZ());
                double targetDist = sq(x + 0.5 - target.getX()) + sq(z + 0.5 - target.getZ());
                if (mobDist > 64.0 || targetDist > 144.0) continue;
                if (!hasLadderColumn(level, x, z, bottom, top)) continue;
                double score = mobDist + targetDist * 0.35;
                if (score < best) {
                    best = score;
                    ladderX = x;
                    ladderZ = z;
                    bottomY = bottom;
                    topY = top;
                    found = true;
                }
            }
        }
        return found;
    }

    private static boolean hasLadderColumn(Level level, int x, int z, int bottom, int top) {
        // Пол/потолок не обязаны быть climbable; проверяем каждый блок самого пролёта.
        int first = bottom + 1;
        int last = top - 1;
        if (last < first) return false;
        for (int y = first; y <= last; y++) {
            if (!level.getBlockState(new BlockPos(x, y, z)).is(BlockTags.CLIMBABLE)) return false;
        }
        return true;
    }

    private double horizontalDistanceToLadder() {
        return Math.sqrt(sq(ladderX + 0.5 - mob.getX()) + sq(ladderZ + 0.5 - mob.getZ()));
    }

    private static double sq(double value) { return value * value; }
}
