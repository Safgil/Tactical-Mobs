package dev.tacticalmobs.ai.goals;

import dev.tacticalmobs.util.Lang;
import dev.tacticalmobs.TacticalMobs;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.util.BuildUtil;
import dev.tacticalmobs.util.Griefing;
import dev.tacticalmobs.util.HazardLine;
import dev.tacticalmobs.util.HazardScan;
import dev.tacticalmobs.util.MobUtil;
import dev.tacticalmobs.util.PlacedBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;

/**
 * Мост через лаву или широкую воду: моб подходит к берегу и кладёт настил клетка за клеткой.
 * Начинает, только если блоков хватает на всю переправу; иначе их сначала добывает GatherBlocksGoal.
 */
public class HazardBridgeGoal extends Goal {
    private final PathfinderMob mob;
    private List<HazardLine.Point> path;
    private BlockPos targetAtStart;
    private int index;       // клетка path, на которую моб сейчас идёт
    private int stepTicks;
    private int totalTicks;
    private int recheck;
    private int cooldown;
    private boolean aborted;

    public HazardBridgeGoal(PathfinderMob mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK, Goal.Flag.JUMP));
    }

    @Override
    public boolean canUse() {
        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive()) return false;
        if (--recheck > 0) return false;
        recheck = 10;
        if (!mob.onGround() || !healthyEnough() || !Griefing.allowed(MobUtil.level(mob))) return false;

        HazardLine.Crossing c = HazardScan.needed(mob, target);
        if (c == null) return false;
        int have = BuildUtil.countBridge(mob);
        if (have < c.width()) {
            dbg(Lang.t("переправа %s шириной %s, блоков %s: нужно добыть ещё", c.type(), c.width(), have));
            return false;
        }
        path = c.path();
        targetAtStart = target.blockPosition();
        dbg(Lang.t("строю мост через %s, ширина %s", c.type(), c.width()));
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        LivingEntity target = mob.getTarget();
        return !aborted && path != null && index < path.size() && totalTicks < 900
                && target != null && target.isAlive()
                && target.blockPosition().distSqr(targetAtStart) <= 36.0 // цель ушла: построим план заново
                && healthyEnough() && Griefing.allowed(MobUtil.level(mob));
    }

    @Override
    public void start() {
        index = 0;
        stepTicks = 0;
        totalTicks = 0;
        cooldown = 0;
        aborted = false;
    }

    @Override
    public void stop() {
        path = null;
        recheck = aborted ? 60 : 10;
        mob.getNavigation().stop();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        if (aborted || path == null || index >= path.size()) return;
        totalTicks++;
        if (cooldown > 0) cooldown--;
        ServerLevel level = MobUtil.level(mob);
        HazardLine.Point point = path.get(index);
        BlockPos floor = new BlockPos(point.x(), point.y(), point.z());
        Vec3 stand = Vec3.atBottomCenterOf(floor.above());

        if (++stepTicks > (index == 0 ? 200 : 100) || mob.isInLava() || (index > 1 && mob.getY() < point.y() - 0.5)) {
            dbg(Lang.t("переправа сорвалась на клетке %s", floor.toShortString()));
            aborted = true;
            return;
        }

        // настил впереди ещё не положен
        if (index > 0 && level.getBlockState(floor).getCollisionShape(level, floor).isEmpty()) {
            mob.getNavigation().stop();
            mob.getLookControl().setLookAt(floor.getX() + 0.5, floor.getY(), floor.getZ() + 0.5);
            if (cooldown <= 0) place(level, floor);
            return;
        }

        double horizontal = Math.hypot(mob.getX() - stand.x, mob.getZ() - stand.z);
        if (horizontal < 0.3 && Math.abs(mob.getY() - stand.y) < 1.0) {
            index++;
            stepTicks = 0;
            return;
        }
        if (index == 0 && horizontal > 1.5) { // до берега идём обычной навигацией
            if (mob.getNavigation().isDone()) mob.getNavigation().moveTo(stand.x, stand.y, stand.z, 1.0);
            return;
        }
        mob.getNavigation().stop();
        mob.getLookControl().setLookAt(stand.x, stand.y + 1.0, stand.z);
        mob.getMoveControl().setWantedPosition(stand.x, stand.y, stand.z, 1.0);
        if (stand.y > mob.getY() + 0.5 && horizontal < 1.3 && mob.onGround()) mob.getJumpControl().jump();
    }

    private void place(ServerLevel level, BlockPos pos) {
        ItemStack stack = BuildUtil.findBridge(mob);
        if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem item)) {
            aborted = true; // блоки кончились: GatherBlocksGoal добудет ещё
            return;
        }
        if (!level.getBlockState(pos).canBeReplaced()
                || !level.getEntitiesOfClass(LivingEntity.class, new AABB(pos), e -> e != mob).isEmpty()) {
            return;
        }
        BlockState state = item.getBlock().defaultBlockState();
        level.setBlock(pos, state, 3);
        PlacedBlocks.mark(level, pos, mob);
        level.playSound(null, pos, state.getSoundType().getPlaceSound(), SoundSource.BLOCKS, 1.0F, 0.8F);
        mob.swing(InteractionHand.MAIN_HAND);
        stack.shrink(1);
        cooldown = TacticalConfig.get().parkour.placeCooldownTicks;
        stepTicks = 0;
    }

    private boolean healthyEnough() {
        var cfg = TacticalConfig.get();
        if (!cfg.features.retreatAndHeal) return true;
        return mob.getHealth() / mob.getMaxHealth() >= cfg.tactics.retreatHealthFraction;
    }

    private void dbg(String msg) {
        if (TacticalConfig.get().bridge.debug) {
            TacticalMobs.LOGGER.info("[bridge] {} {}: {}", mob.getName().getString(), mob.blockPosition().toShortString(), msg);
        }
    }
}
