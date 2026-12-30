package dev.tacticalmobs.ai.goals;

import dev.tacticalmobs.ai.Aggression;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.util.BlockBreaker;
import dev.tacticalmobs.util.Griefing;
import dev.tacticalmobs.util.MobUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * Буйство: на максимальном уровне агрессии, если до игрока не добраться, моб ломает ЛЮБОЙ блок,
 * который встал на прямой линии между ним и игроком (по лучу на уровне пояса и на уровне глаз,
 * чтобы пробивать проход высотой в два блока). Дальше решает обычный ИИ.
 * Приоритет 0, чтобы перебивать атаку и стройку.
 */
public class RampageGoal extends Goal {
    private final PathfinderMob mob;
    private final BlockBreaker breaker = new BlockBreaker();
    private BlockPos block;
    private int recheck;
    private int ticks;

    public RampageGoal(PathfinderMob mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        var cfg = TacticalConfig.get();
        if (!cfg.features.rampage || !Aggression.isMax(mob)) return false;
        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive()) return false;
        if (--recheck > 0) return false;
        recheck = 20;
        double max = cfg.rampage.maxDistance;
        if (mob.distanceToSqr(target) > max * max || mob.distanceToSqr(target) < 2.25) return false;
        if (!healthyEnough()) return false;
        if (!MobUtil.unreachable(mob, target)) return false;

        if (!Griefing.allowed(MobUtil.level(mob))) return false;
        BlockPos b = findBlocker(MobUtil.level(mob), target);
        if (b == null) return false;
        block = b;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        LivingEntity target = mob.getTarget();
        if (block == null || target == null || !target.isAlive() || ticks > 300 || !healthyEnough()) return false;
        return breakable(MobUtil.level(mob), block);
    }

    @Override
    public void start() {
        ticks = 0;
    }

    @Override
    public void stop() {
        breaker.cancel(MobUtil.level(mob), mob);
        block = null;
        recheck = 1; // сразу ищем следующий блок на линии
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        // tick() может прийти ещё раз до проверки canContinueToUse (она идёт через тик), поле уже обнулено
        if (block == null) return;
        ticks++;
        ServerLevel level = MobUtil.level(mob);
        Vec3 center = Vec3.atCenterOf(block);
        mob.getLookControl().setLookAt(center);
        if (mob.distanceToSqr(center) > 6.25) {
            if (mob.tickCount % 10 == 0 || mob.getNavigation().isDone()) {
                mob.getNavigation().moveTo(center.x, center.y, center.z, 1.1);
            }
            return;
        }
        mob.getNavigation().stop();
        breaker.begin(level, mob, block);
        if (breaker.tick(level, mob, breakTicks(level, block, level.getBlockState(block)))) {
            block = null; // canContinueToUse вернёт false, stop() запустит поиск следующего
        }
    }

    private boolean healthyEnough() {
        var cfg = TacticalConfig.get();
        if (!cfg.features.retreatAndHeal) return true;
        return mob.getHealth() / mob.getMaxHealth() >= cfg.tactics.retreatHealthFraction;
    }

    private boolean breakable(ServerLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        if (s.isAir() || dev.tacticalmobs.content.Heart.isHeart(level, p)) return false;
        if (TacticalConfig.get().dig.skipBlockEntities && s.hasBlockEntity()) return false;
        float hardness = s.getDestroySpeed(level, p);
        if (hardness < 0) {
            return TacticalConfig.get().rampage.breakUnbreakable
                    && (!TacticalConfig.get().dig.sappersOnly || DigRules.isSapper(mob));
        }
        double cap = DigRules.limitByTool(mob, -1);
        return cap < 0 || hardness <= cap + 1.0E-3;
    }

    /** Ближайший к мобу блок, в который упираются лучи к игроку. */
    private BlockPos findBlocker(ServerLevel level, LivingEntity target) {
        Vec3[][] rays = {
                {mob.position().add(0, 0.5, 0), target.position().add(0, target.getBbHeight() * 0.5, 0)},
                {mob.getEyePosition(), target.getEyePosition()}
        };
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        for (Vec3[] r : rays) {
            BlockHitResult hit = level.clip(new ClipContext(r[0], r[1],
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mob));
            if (hit.getType() != HitResult.Type.BLOCK) continue;
            BlockPos p = hit.getBlockPos();
            if (!breakable(level, p)) continue;
            double d = mob.distanceToSqr(Vec3.atCenterOf(p));
            if (d < bestD) {
                bestD = d;
                best = p;
            }
        }
        return best;
    }

    private int breakTicks(ServerLevel level, BlockPos p, BlockState s) {
        var r = TacticalConfig.get().rampage;
        float hardness = s.getDestroySpeed(level, p);
        if (hardness < 0) return r.unbreakableTicks;
        float speed = Math.max(1.0F, mob.getMainHandItem().getDestroySpeed(s));
        int t = (int) Math.ceil(hardness * 30.0F / speed * r.breakTimeMultiplier);
        return Mth.clamp(t, 10, r.maxBreakTicks);
    }
}
