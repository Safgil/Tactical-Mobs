package dev.tacticalmobs.ai.goals;

import dev.tacticalmobs.ai.MobBrain;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.noise.NoiseManager;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * Реакция на шум: идёт к источнику, осматривается.
 * Атака начинается только когда стандартные цели (NearestAttackableTarget) увидят игрока.
 */
public class InvestigateNoiseGoal extends Goal {
    private final PathfinderMob mob;
    private int phase;       // 0 = идём, 1 = осматриваемся
    private int lookTicks;
    private int retries;
    private int scanCooldown;

    public InvestigateNoiseGoal(PathfinderMob mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        var cfg = TacticalConfig.get();
        if (!cfg.features.investigate || mob.getTarget() != null) return false;
        MobBrain.State st = MobBrain.of(mob);
        long now = mob.level().getGameTime();

        if (st.investigatePos != null && now > st.investigateUntil) st.investigatePos = null;

        if (st.investigatePos == null && cfg.features.soundTracking) {
            if (--scanCooldown > 0) return false;
            scanCooldown = 10;
            NoiseManager.Noise n = NoiseManager.loudestFor(mob, st.noiseIgnoreBefore);
            if (n != null) {
                st.investigatePos = n.pos();
                st.investigateUntil = now + cfg.sound.investigateTimeoutTicks;
                st.noiseIgnoreBefore = n.createdAt();
            }
        }
        return st.investigatePos != null;
    }

    @Override
    public boolean canContinueToUse() {
        MobBrain.State st = MobBrain.of(mob);
        return mob.getTarget() == null && st.investigatePos != null
                && mob.level().getGameTime() <= st.investigateUntil;
    }

    @Override
    public void start() {
        phase = 0;
        retries = 0;
        lookTicks = TacticalConfig.get().sound.lookAroundTicks;
        moveToDest();
    }

    @Override
    public void tick() {
        MobBrain.State st = MobBrain.of(mob);
        Vec3 dest = st.investigatePos;
        if (dest == null) return;

        if (phase == 0) {
            if (mob.distanceToSqr(dest) < 6.25) {
                phase = 1;
                mob.getNavigation().stop();
            } else if (mob.getNavigation().isDone()) {
                if (++retries > 3) {
                    st.investigatePos = null; // не смогли дойти
                    return;
                }
                moveToDest();
            }
        } else {
            // осматриваемся по кругу
            int total = TacticalConfig.get().sound.lookAroundTicks;
            double a = (total - lookTicks) * 0.25;
            mob.getLookControl().setLookAt(
                    mob.getX() + Math.cos(a) * 6, mob.getEyeY(), mob.getZ() + Math.sin(a) * 6);
            if (--lookTicks <= 0) st.investigatePos = null; // ничего не нашли
        }
    }

    @Override
    public void stop() {
        mob.getNavigation().stop();
    }

    private void moveToDest() {
        Vec3 d = MobBrain.of(mob).investigatePos;
        if (d != null) mob.getNavigation().moveTo(d.x, d.y, d.z, 1.0);
    }
}
