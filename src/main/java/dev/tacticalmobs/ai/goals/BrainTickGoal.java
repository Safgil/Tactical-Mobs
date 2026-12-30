package dev.tacticalmobs.ai.goals;

import dev.tacticalmobs.TacticalMobs;
import dev.tacticalmobs.ai.Aggression;
import dev.tacticalmobs.ai.MobBrain;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.event.BloodMoon;
import dev.tacticalmobs.event.HardMechanics;
import dev.tacticalmobs.util.DigSense;
import dev.tacticalmobs.util.Ids;
import dev.tacticalmobs.util.MobUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

import java.util.EnumSet;

/**
 * «Фоновая» цель: без флагов, работает всегда и каждый тик.
 * Здесь живут спринт со стаминой, вызов подмоги и память о том, где видели игрока.
 */
public class BrainTickGoal extends Goal {
    private static final Identifier SPRINT_ID = Ids.of(TacticalMobs.MOD_ID, "sprint_boost");

    private final PathfinderMob mob;
    private final boolean creeper;

    public BrainTickGoal(PathfinderMob mob) {
        this.mob = mob;
        this.creeper = MobUtil.isType(mob, "minecraft:creeper");
        this.setFlags(EnumSet.noneOf(Goal.Flag.class));
        MobBrain.of(mob).stamina = TacticalConfig.get().sprint.maxStaminaTicks;
    }

    @Override
    public boolean canUse() {
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return true;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        if (!(mob.level() instanceof ServerLevel level)) return;
        var cfg = TacticalConfig.get();
        if (cfg.features.aggression) {
            Aggression.tick(mob, level);
        } else if (mob.tickCount % 20 == 0) { // вожаки, прыжки и броня не зависят от системы агрессии
            if (BloodMoon.nightmare()) BloodMoon.armor(mob);
            HardMechanics.tick(mob, level);
        }
        if (mob.tickCount % 10 == 0) DigSense.update(mob, level); // до подмоги и памяти: сбрасывает креатив и спектатора
        if (cfg.features.sprint) tickSprint(level);
        if (cfg.features.callForHelp) tickCallForHelp(level);
        if (cfg.features.searchLastSeen) tickMemory(level);
    }

    // ---------------- Спринт и выносливость ----------------

    private void tickSprint(ServerLevel level) {
        var cfg = TacticalConfig.get();
        var sp = cfg.sprint;
        MobBrain.State st = MobBrain.of(mob);
        LivingEntity target = mob.getTarget();

        boolean want = false;
        if (st.forceSprintUntil > level.getGameTime()) {
            want = true; // отступление, отскок стрелка и т.п.
        } else if (target != null && mob.getNavigation().isInProgress() && !isRangedAttacker()) {
            // крипер бежит только когда игрок на него не смотрит
            boolean allowed = !creeper || (cfg.features.creeperSprint && st.unwatched);
            if (allowed) {
                double d2 = mob.distanceToSqr(target);
                want = d2 > sp.minDistance * sp.minDistance && d2 < sp.maxDistance * sp.maxDistance;
            }
        }

        if (st.exhausted && st.stamina >= sp.minStaminaToStart) st.exhausted = false;
        boolean sprint = want && !st.exhausted && st.stamina > 0;
        if (sprint && !st.sprinting && st.stamina < sp.minStaminaToStart) sprint = false;

        if (sprint) {
            st.stamina -= 1;
            if (st.stamina <= 0) {
                st.exhausted = true; // тактический рывок закончился, нужен отдых
                sprint = false;
            }
        } else {
            st.stamina = Math.min(sp.maxStaminaTicks, st.stamina + (float) sp.regenPerTick);
        }

        if (sprint != st.sprinting) applySprint(st, sprint);

        if (st.sprinting && mob.tickCount % 3 == 0 && mob.onGround()) {
            level.sendParticles(ParticleTypes.CLOUD, mob.getX(), mob.getY() + 0.1, mob.getZ(), 1, 0.1, 0.0, 0.1, 0.01);
        }
    }

    private boolean isRangedAttacker() {
        return MobUtil.isRanged(mob);
    }

    private void applySprint(MobBrain.State st, boolean sprint) {
        st.sprinting = sprint;
        mob.setSprinting(sprint);
        AttributeInstance attr = mob.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attr == null) return;
        if (sprint) {
            if (!attr.hasModifier(SPRINT_ID)) {
                var sp = TacticalConfig.get().sprint;
                double bonus = creeper ? sp.creeperSpeedBonus : sp.speedBonus;
                attr.addTransientModifier(new AttributeModifier(
                        SPRINT_ID, bonus, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
            }
        } else {
            attr.removeModifier(SPRINT_ID);
        }
    }

    // ---------------- Координация стаи ----------------

    private void tickCallForHelp(ServerLevel level) {
        LivingEntity target = mob.getTarget();
        if (!(target instanceof Player)) return;
        MobBrain.State st = MobBrain.of(mob);
        long now = level.getGameTime();
        if (now - st.lastHelpCall < 40) return;
        st.lastHelpCall = now;

        double r = TacticalConfig.get().tactics.callForHelpRadius;
        AABB box = mob.getBoundingBox().inflate(r);
        for (Mob ally : level.getEntitiesOfClass(Mob.class, box,
                e -> e != mob && e instanceof Enemy && e.isAlive() && e.getTarget() == null)) {
            if (ally.distanceToSqr(mob) > r * r) continue;
            // Передаём координаты игрока, даже если между нами стена: союзник идёт на точку.
            MobBrain.State as = MobBrain.of(ally);
            as.investigatePos = target.position();
            as.investigateUntil = now + TacticalConfig.get().sound.investigateTimeoutTicks;
        }
    }

    // ---------------- Память о цели ----------------

    /** Потеряв игрока из виду, моб идёт искать его в последней известной точке. */
    private void tickMemory(ServerLevel level) {
        MobBrain.State st = MobBrain.of(mob);
        LivingEntity target = mob.getTarget();
        if (target instanceof Player) {
            st.lastTargetPos = target.position();
            st.hadTarget = true;
        } else if (st.hadTarget) {
            st.hadTarget = false;
            if (st.lastTargetPos != null && st.investigatePos == null) {
                st.investigatePos = st.lastTargetPos;
                st.investigateUntil = level.getGameTime() + TacticalConfig.get().tactics.lastSeenSearchTicks;
            }
        }
    }
}
