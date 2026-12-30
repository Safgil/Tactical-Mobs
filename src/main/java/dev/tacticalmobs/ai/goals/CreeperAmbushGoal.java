package dev.tacticalmobs.ai.goals;

import dev.tacticalmobs.ai.MobBrain;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.util.CoverFinder;
import dev.tacticalmobs.util.MobUtil;
import dev.tacticalmobs.util.VisionUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * «Крысиный» крипер. Пока игрок смотрит на него, крипер уходит в слепую зону
 * (позади игрока) или замирает. Когда игрок отвернулся или открыл сундук, подкрадывается бесшумно.
 * Заменяет правку стоимости узлов в PathNodeEvaluator: тот метод не умеет учитывать конус обзора
 * конкретного игрока, а цель с выбором слепых точек даёт то же поведение и не ломается между версиями.
 */
public class CreeperAmbushGoal extends Goal {
    private final PathfinderMob mob;
    private Player player;
    private boolean mutedByUs;
    private int think;

    public CreeperAmbushGoal(PathfinderMob mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        if (!TacticalConfig.get().features.creeperAmbush) return false;
        if (!(mob.getTarget() instanceof Player p) || !p.isAlive()) return false;
        double min = TacticalConfig.get().tactics.creeperMinApproachDistance;
        double d2 = mob.distanceToSqr(p);
        if (d2 < min * min || d2 > 28 * 28) return false;
        player = p;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public void start() {
        think = 0;
    }

    @Override
    public void tick() {
        if (--think > 0) return;
        think = 5;
        ServerLevel level = MobUtil.level(mob);
        var cfg = TacticalConfig.get().tactics;

        boolean watched = MobUtil.looksAt(player, mob.getEyePosition(), cfg.creeperViewConeDegrees)
                && VisionUtil.canSee(level, player.getEyePosition(), mob.getEyePosition());
        // Игрок занят: открыт сундук/печь/верстак. (Обычный инвентарь на сервере не виден.)
        boolean distracted = player.containerMenu != player.inventoryMenu;
        MobBrain.of(mob).unwatched = distracted || !watched; // разрешает небольшой спринт

        if (distracted || !watched) {
            setMuted(true); // подкрадываемся без звуков
            mob.getNavigation().moveTo(player, 1.0);
        } else {
            setMuted(false);
            BlockPos spot = findBlindSpot(level);
            if (spot != null) {
                mob.getNavigation().moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 1.0);
            } else {
                mob.getNavigation().stop(); // замираем, делаем вид, что мы часть пейзажа
            }
        }
    }

    @Override
    public void stop() {
        setMuted(false);
        MobBrain.of(mob).unwatched = false;
        player = null;
    }

    private void setMuted(boolean muted) {
        if (muted == mutedByUs) return;
        mutedByUs = muted;
        MobUtil.setSneakSilent(mob, muted);
    }

    /** Точка позади игрока (вне его конуса обзора), до которой крипер может дойти. */
    private BlockPos findBlindSpot(ServerLevel level) {
        RandomSource r = mob.getRandom();
        double yawRad = Math.toRadians(player.getYRot() + 180.0 + (r.nextDouble() - 0.5) * 100.0);
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        for (int i = 0; i < 14; i++) {
            double ang = yawRad + (r.nextDouble() - 0.5) * 1.4;
            double dist = 5 + r.nextDouble() * 5;
            // направление «вперёд» в Minecraft: x = -sin(yaw), z = cos(yaw)
            double x = player.getX() - Math.sin(ang) * dist;
            double z = player.getZ() + Math.cos(ang) * dist;
            BlockPos pos = groundAt(level, x, player.getY(), z);
            if (pos == null) continue;
            Vec3 head = Vec3.atBottomCenterOf(pos).add(0, 1.5, 0);
            if (MobUtil.looksAt(player, head, TacticalConfig.get().tactics.creeperViewConeDegrees)) continue;
            double d = mob.distanceToSqr(Vec3.atCenterOf(pos));
            if (d < bestD) {
                Path path = mob.getNavigation().createPath(pos, 0);
                if (path != null && path.canReach()) {
                    best = pos;
                    bestD = d;
                }
            }
        }
        return best;
    }

    private BlockPos groundAt(ServerLevel level, double x, double y, double z) {
        BlockPos base = BlockPos.containing(x, y, z);
        for (int dy = 3; dy >= -4; dy--) {
            BlockPos p = base.offset(0, dy, 0);
            if (CoverFinder.isStandable(level, p)) return p;
        }
        return null;
    }
}
