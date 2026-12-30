package dev.tacticalmobs.ai.goals;

import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.content.Nights;
import dev.tacticalmobs.util.Griefing;
import dev.tacticalmobs.util.BlockBreaker;
import dev.tacticalmobs.util.MobUtil;
import dev.tacticalmobs.util.Matchers;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** Моб в темноте, рядом с которым есть игрок, ломает ближайшие факелы и фонари. */
public class LightSabotageGoal extends Goal {
    private final PathfinderMob mob;
    private final BlockBreaker breaker = new BlockBreaker();
    private BlockPos light;
    private int cooldown;

    /** true: копия цели, работающая только в «Затмение». */
    private final boolean eclipse;

    public LightSabotageGoal(PathfinderMob mob) {
        this(mob, false);
    }

    public LightSabotageGoal(PathfinderMob mob, boolean eclipse) {
        this.mob = mob;
        this.eclipse = eclipse;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE));
    }

    private boolean allowed() {
        var target = mob.getTarget();
        if (!eclipse) return target == null;
        // игрок вплотную важнее факела
        return Nights.active() == Nights.Kind.ECLIPSE && (target == null || mob.distanceToSqr(target) > 36.0);
    }

    @Override
    public boolean canUse() {
        var cfg = TacticalConfig.get();
        if (!cfg.features.lightSabotage || !allowed()) return false;
        if (--cooldown > 0) return false;
        cooldown = 40;
        ServerLevel level = MobUtil.level(mob);
        if (!Griefing.allowed(level)) return false;
        if (!eclipse && level.getMaxLocalRawBrightness(mob.blockPosition()) > cfg.tactics.lightSabotageMaxLevel) return false;
        if (level.getNearestPlayer(mob, 32.0) == null) return false; // саботаж имеет смысл, если игрок рядом

        int r = cfg.tactics.lightSabotageRadius;
        BlockPos origin = mob.blockPosition();
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        for (BlockPos p : BlockPos.betweenClosed(origin.offset(-r, -4, -r), origin.offset(r, 4, r))) {
            if (!Matchers.LIGHTS.matches(level.getBlockState(p))) continue;
            double d = origin.distSqr(p);
            if (d < bestD) {
                Path path = mob.getNavigation().createPath(p, 1);
                if (path != null && path.canReach()) {
                    best = p.immutable();
                    bestD = d;
                }
            }
        }
        light = best;
        return light != null;
    }

    @Override
    public boolean canContinueToUse() {
        return light != null && allowed()
                && Matchers.LIGHTS.matches(MobUtil.level(mob).getBlockState(light));
    }

    @Override
    public void start() {
        Vec3 c = Vec3.atCenterOf(light);
        mob.getNavigation().moveTo(c.x, c.y, c.z, 1.0);
    }

    @Override
    public void tick() {
        // tick() может прийти ещё раз до проверки canContinueToUse (она идёт через тик), поле уже обнулено
        if (light == null) return;
        ServerLevel level = MobUtil.level(mob);
        Vec3 c = Vec3.atCenterOf(light);
        if (mob.distanceToSqr(c) > 5.0) {
            if (mob.getNavigation().isDone()) mob.getNavigation().moveTo(c.x, c.y, c.z, 1.0);
            return;
        }
        mob.getNavigation().stop();
        mob.getLookControl().setLookAt(c);
        breaker.begin(level, mob, light);
        if (breaker.tick(level, mob, 20)) light = null;
    }

    @Override
    public void stop() {
        breaker.cancel(MobUtil.level(mob), mob);
        light = null;
    }
}
