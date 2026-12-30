package dev.tacticalmobs.ai.goals;

import dev.tacticalmobs.content.Roles;
import dev.tacticalmobs.util.MobUtil;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/** Шаман держится подальше от цели; щитоносец встаёт между целью и союзным стрелком. */
public class SupportGoal extends Goal {
    private final PathfinderMob mob;
    private Vec3 dest;
    private int cooldown;

    public SupportGoal(PathfinderMob mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        if (cooldown-- > 0) return false;
        cooldown = 10;
        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive()) return false;
        dest = null;
        if (Roles.is(mob, Roles.Role.SHAMAN) || Roles.is(mob, Roles.Role.NECRO)) {
            if (mob.distanceToSqr(target) < 100.0) dest = DefaultRandomPos.getPosAway(mob, 12, 6, target.position());
        } else if (Roles.is(mob, Roles.Role.SHIELD) && mob.distanceToSqr(target) > 16.0) {
            var allies = mob.level().getEntitiesOfClass(Mob.class, mob.getBoundingBox().inflate(12.0),
                    m -> m != mob && m.isAlive() && m instanceof Enemy && MobUtil.isRanged(m));
            if (!allies.isEmpty()) {
                Vec3 ally = allies.get(0).position();
                dest = ally.add(target.position().subtract(ally).normalize().scale(2.0));
            }
        }
        return dest != null;
    }

    @Override
    public void start() {
        mob.getNavigation().moveTo(dest.x, dest.y, dest.z, 1.15);
    }

    @Override
    public boolean canContinueToUse() {
        return !mob.getNavigation().isDone();
    }
}
