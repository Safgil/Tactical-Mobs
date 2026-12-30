package dev.tacticalmobs.ai.goals;

import dev.tacticalmobs.ai.MobBrain;
import dev.tacticalmobs.ai.Aggression;
import dev.tacticalmobs.event.BloodMoon;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.util.CoverFinder;
import dev.tacticalmobs.util.MobUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * Фланговый обход: если на игрока идёт ещё хотя бы один моб, ближники не лезут толпой в лоб.
 * Чётные по номеру заходят слева, нечётные справа, а затем бросаются в атаку.
 */
public class FlankGoal extends Goal {
    private final PathfinderMob mob;
    private Player player;
    private Vec3 dest;
    private int ticks;

    public FlankGoal(PathfinderMob mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        var t = TacticalConfig.get().tactics;
        if (MobUtil.isRanged(mob)) return false;
        if (!(mob.getTarget() instanceof Player p) || !p.isAlive()) return false;
        ServerLevel level = MobUtil.level(mob);
        if (level.getGameTime() < MobBrain.of(mob).nextFlankTime) return false;

        double d = mob.distanceTo(p);
        if (d < t.flankMinDistance || d > t.flankMaxDistance) return false;

        // нужен хотя бы один союзник, который идёт на того же игрока
        boolean hasAlly = !level.getEntitiesOfClass(Mob.class, mob.getBoundingBox().inflate(12),
                m -> m != mob && m.isAlive() && m.getTarget() == p).isEmpty();
        if (!hasAlly) return false;

        Vec3 dir = new Vec3(mob.getX() - p.getX(), 0, mob.getZ() - p.getZ());
        if (dir.lengthSqr() < 1.0E-4) return false;
        dir = dir.normalize();
        double ang = Math.toRadians(t.flankAngleDegrees) * (mob.getId() % 2 == 0 ? 1 : -1);
        double cos = Math.cos(ang), sin = Math.sin(ang);
        double rx = dir.x * cos - dir.z * sin;
        double rz = dir.x * sin + dir.z * cos;

        int aggro = Aggression.level(mob);
        // На высоких уровнях обходят не только текущее место игрока, но и его вероятную точку движения.
        double leadTicks = BloodMoon.nightmare() ? 12.0 : BloodMoon.active() ? 7.0 : aggro >= 3 ? 5.0 : 0.0;
        Vec3 velocity = p.getDeltaMovement();
        double predictedX = p.getX() + velocity.x * leadTicks;
        double predictedZ = p.getZ() + velocity.z * leadTicks;
        double flankDistance = t.flankDistance + Math.max(0, aggro - 1) * 1.5;
        BlockPos spot = CoverFinder.groundNear(level,
                predictedX + rx * flankDistance, p.getY(), predictedZ + rz * flankDistance);
        if (spot == null) return false;
        Path path = mob.getNavigation().createPath(spot, 0);
        if (path == null || !path.canReach()) return false;

        player = p;
        dest = Vec3.atBottomCenterOf(spot);
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        var t = TacticalConfig.get().tactics;
        int aggro = Aggression.level(mob);
        int maxTicks = BloodMoon.nightmare() ? 120 : BloodMoon.active() ? 100 : 80 + aggro * 8;
        return player != null && player.isAlive() && mob.getTarget() == player && ticks < maxTicks
                && mob.distanceTo(player) > t.flankMinDistance * 0.9 && !mob.getNavigation().isDone();
    }

    @Override
    public void start() {
        ticks = 0;
        mob.getNavigation().moveTo(dest.x, dest.y, dest.z, 1.1);
    }

    @Override
    public void tick() {
        ticks++;
    }

    @Override
    public void stop() {
        int aggro = Aggression.level(mob);
        long cooldown = Math.max(60, 160 - aggro * 20L);
        if (BloodMoon.active()) cooldown = Math.max(40, cooldown / (BloodMoon.nightmare() ? 3 : 2));
        MobBrain.of(mob).nextFlankTime = mob.level().getGameTime() + cooldown;
        player = null;
    }
}
