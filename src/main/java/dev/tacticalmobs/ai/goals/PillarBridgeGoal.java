package dev.tacticalmobs.ai.goals;

import dev.tacticalmobs.util.Lang;
import dev.tacticalmobs.TacticalMobs;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.util.Griefing;
import dev.tacticalmobs.util.HazardScan;
import dev.tacticalmobs.util.BlockBreaker;
import dev.tacticalmobs.util.BuildUtil;
import dev.tacticalmobs.util.MineUtil;
import dev.tacticalmobs.util.PlacedBlocks;
import dev.tacticalmobs.util.MobUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;

/**
 * Строительство: ступени/пиллар для подъёма, мосты через пропасти 1-3 блока.
 * Включается, только если до цели нельзя дойти и у моба есть подходящие блоки.
 */
public class PillarBridgeGoal extends Goal {
    private enum Mode { NONE, PILLAR, STAIRS, BRIDGE }

    private final PathfinderMob mob;
    private Mode mode = Mode.NONE;
    private Direction bridgeDir = Direction.NORTH;
    private BlockPos stairNext;
    private int recheck;
    private int continueCheck;
    private int cooldown;
    private int placed;
    private final BlockBreaker ceilingBreaker = new BlockBreaker();

    public PillarBridgeGoal(PathfinderMob mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.JUMP));
    }

    @Override
    public boolean canUse() {
        var f = TacticalConfig.get().features;
        if (!f.pillaring && !f.bridging) return false;
        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive()) return false;
        if (--recheck > 0) return false;
        recheck = 20;
        if (!Griefing.allowed(MobUtil.level(mob))) return false;
        // Новая постройка — счёт с нуля; стоя на своей, моб продолжает старый (ограничение высоты).
        // Сбрасывать в start() поздно: evaluate() с исчерпанным счётчиком до него не доведёт.
        if (mob.onGround() && !PlacedBlocks.isPlaced(MobUtil.level(mob), mob.blockPosition().below())) placed = 0;
        return evaluate(target) != Mode.NONE;
    }

    @Override
    public boolean canContinueToUse() {
        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive() || mode == Mode.NONE) return false;
        if (!Griefing.allowed(MobUtil.level(mob))) return false;
        // в прыжке высота до цели искажена: переоцениваем, только стоя на опоре
        if (--continueCheck <= 0 && mob.onGround()) {
            continueCheck = 10;
            if (evaluate(target) == Mode.NONE) return false;
        }
        return true;
    }

    @Override
    public void start() {
        cooldown = 0;
        continueCheck = 10;
    }

    @Override
    public void stop() {
        ceilingBreaker.cancel(MobUtil.level(mob), mob);
        mode = Mode.NONE;
        recheck = 40;
    }

    private Mode evaluate(LivingEntity target) {
        var cfg = TacticalConfig.get();
        mode = Mode.NONE;
        if (BuildUtil.find(mob).isEmpty()) return mode;
        if (!MobUtil.unreachable(mob, target)) return mode;

        double dy = target.getY() - mob.getY();
        double hd = MobUtil.horizontalDistance(mob, target.position());

        if (cfg.features.pillaring && dy >= 1.8 && hd <= 24 && placed < cfg.parkour.pillarMaxHeight) {
            stairNext = findStairNext(target);
            if (stairNext != null) {
                mode = Mode.STAIRS;
            } else if (hd <= 6) {
                mode = Mode.PILLAR;
            }
        } else if (cfg.features.bridging && Math.abs(dy) < 2.5 && hd < 24 && HazardScan.needed(mob, target) == null) {
            Direction dir = Direction.getApproximateNearest(target.getX() - mob.getX(), 0, target.getZ() - mob.getZ());
            int gap = gapWidth(dir);
            if (gap >= 1 && gap <= cfg.parkour.maxBridgeGap) {
                bridgeDir = dir;
                mode = Mode.BRIDGE;
            }
        }
        return mode;
    }

    @Override
    public void tick() {
        if (cooldown > 0) cooldown--;
        LivingEntity target = mob.getTarget();
        if (target == null) return;
        ServerLevel level = MobUtil.level(mob);

        if (mode == Mode.PILLAR) {
            mob.getNavigation().stop();
            mob.getLookControl().setLookAt(target, 30.0F, 30.0F);

            // потолок проверяем только стоя: в прыжке голова выше, и лишняя клетка кажется помехой
            if (mob.onGround()) {
                BlockPos ceiling = mob.blockPosition().above(Mth.ceil(mob.getBbHeight()));
                ItemStack tool = mob.getMainHandItem();
                BlockState cs = level.getBlockState(ceiling);
                if (!cs.getCollisionShape(level, ceiling).isEmpty()) {
                    if (!MineUtil.ceilingBreakable(level, ceiling, cs, tool)) {
                        dbg(Lang.t("потолок %s %s не пробить (нет инструмента, неразрушим или опасно), пиллар прекращён", cs.getBlock(), ceiling.toShortString()));
                        ceilingBreaker.cancel(level, mob);
                        mode = Mode.NONE; // пробить нечем: пусть займётся другим
                        return;
                    }
                    digCeiling(level, ceiling, cs, tool);
                    return;
                }
                ceilingBreaker.cancel(level, mob);
                if (cooldown <= 0) mob.getJumpControl().jump();
            } else if (cooldown <= 0 && mob.getDeltaMovement().y < 0.3) {
                // в верхней части прыжка ставим блок в освободившуюся клетку под собой
                BlockPos below = mob.blockPosition().below();
                place(level, below);
            }
            if (placed >= TacticalConfig.get().parkour.pillarMaxHeight) mode = Mode.NONE;
        } else if (mode == Mode.STAIRS) {
            // Следуем по найденному маршруту: обычные клетки проходим, на подъёме ставим ступень.
            mob.getNavigation().stop();
            // следующую ступень выбираем, твёрдо встав на опору: посреди прыжка позиция ничего не говорит
            if (mob.onGround() && (stairNext == null || settledAt(stairNext) || !isStep(mob.blockPosition(), stairNext))) {
                stairNext = findStairNext(target);
            }
            if (stairNext == null) {
                mode = Mode.NONE;
                return;
            }
            BlockPos current = mob.blockPosition();
            BlockPos nextFeet = stairNext;
            if (nextFeet.getY() > current.getY()) {
                BlockPos support = nextFeet.below();
                BlockState supportState = level.getBlockState(support);
                if (supportState.canBeReplaced()) {
                    // моб выступает в клетку ступени: сначала отходим в середину своей, чтобы не замуроваться
                    if (mob.getBoundingBox().intersects(new AABB(support))) {
                        Vec3 back = Vec3.atBottomCenterOf(current);
                        mob.getMoveControl().setWantedPosition(back.x, back.y, back.z, 1.0);
                        return;
                    }
                    if (cooldown <= 0) place(level, support);
                }
                if (level.getBlockState(support).getCollisionShape(level, support).isEmpty()) return;
                if (mob.onGround()) mob.getJumpControl().jump();
            }
            Vec3 stand = Vec3.atBottomCenterOf(nextFeet);
            mob.getLookControl().setLookAt(stand.x, stand.y, stand.z);
            mob.getMoveControl().setWantedPosition(stand.x, stand.y, stand.z, 1.0);
            if (placed >= TacticalConfig.get().parkour.pillarMaxHeight) mode = Mode.NONE;
        } else if (mode == Mode.BRIDGE) {
            BlockPos next = mob.blockPosition().below().relative(bridgeDir);
            if (cooldown <= 0) place(level, next);
            // идём вперёд только если под ногами впереди уже есть блок
            if (!level.getBlockState(next).getCollisionShape(level, next).isEmpty()) {
                Vec3 c = Vec3.atCenterOf(next).add(0, 0.5, 0);
                mob.getMoveControl().setWantedPosition(c.x, c.y, c.z, 1.0);
            }
        }
    }

    /** Ломает блок над головой; выпавшие строительные блоки моб забирает себе. */
    private void digCeiling(ServerLevel level, BlockPos ceiling, BlockState state, ItemStack tool) {
        Vec3 c = Vec3.atCenterOf(ceiling);
        mob.getLookControl().setLookAt(c.x, c.y, c.z);
        ceilingBreaker.begin(level, mob, ceiling);
        if (!ceilingBreaker.tick(level, mob, MineUtil.mineTicks(level, ceiling, state, tool), true)) return;
        dbg(Lang.t("пробил потолок %s %s", state.getBlock(), ceiling.toShortString()));
        MineUtil.takeDrops(level, mob, ceiling, ceilingBreaker.takeDrops());
        PlacedBlocks.forget(level, ceiling);
        if (TacticalConfig.get().tools.damageTools && BuildUtil.isMiningTool(tool)) {
            tool.hurtAndBreak(1, mob, EquipmentSlot.MAINHAND);
        }
    }

    /**
     * Ищет короткий маршрут к игроку по существующей поверхности и по ступеням вверх.
     * Если над соседней клеткой свободно, моб может поставить опорный блок и подняться на него.
     */
    private BlockPos findStairNext(LivingEntity target) {
        ServerLevel level = MobUtil.level(mob);
        BlockPos start = mob.blockPosition();
        int maxRise = Math.max(1, TacticalConfig.get().parkour.pillarMaxHeight - placed);
        boolean canBuild = !BuildUtil.find(mob).isEmpty();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Map<BlockPos, BlockPos> parent = new HashMap<>();
        queue.add(start);
        parent.put(start, null);
        BlockPos end = null;

        while (!queue.isEmpty() && parent.size() < 1800) {
            BlockPos current = queue.removeFirst();
            if (!current.equals(start) && nearTarget(current, target)) {
                end = current;
                break;
            }
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                BlockPos sameLevel = current.relative(dir);
                if (withinStairBounds(start, sameLevel, maxRise) && !parent.containsKey(sameLevel)
                        && canOccupy(level, sameLevel) && hasFloor(level, sameLevel.below())) {
                    parent.put(sameLevel, current);
                    queue.addLast(sameLevel);
                }

                BlockPos raisedFeet = sameLevel.above();
                BlockState support = level.getBlockState(sameLevel);
                boolean supportExists = !support.getCollisionShape(level, sameLevel).isEmpty();
                boolean canPlaceSupport = canBuild && support.canBeReplaced();
                if (withinStairBounds(start, raisedFeet, maxRise) && !parent.containsKey(raisedFeet)
                        && (supportExists || canPlaceSupport) && canOccupy(level, raisedFeet)
                        && canJumpFrom(level, current)) {
                    parent.put(raisedFeet, current);
                    queue.addLast(raisedFeet);
                }
            }
        }
        if (end == null) return null;
        BlockPos cursor = end;
        BlockPos previous = parent.get(cursor);
        while (previous != null && !previous.equals(start)) {
            cursor = previous;
            previous = parent.get(cursor);
        }
        return cursor.equals(start) ? null : cursor;
    }

    private boolean nearTarget(BlockPos feet, LivingEntity target) {
        double dx = feet.getX() + 0.5 - target.getX();
        double dz = feet.getZ() + 0.5 - target.getZ();
        return Math.abs(feet.getY() - target.blockPosition().getY()) <= 1 && dx * dx + dz * dz <= 2.25;
    }

    private boolean withinStairBounds(BlockPos start, BlockPos pos, int maxRise) {
        return Math.abs(pos.getX() - start.getX()) <= 16
                && Math.abs(pos.getZ() - start.getZ()) <= 16
                && pos.getY() >= start.getY()
                && pos.getY() <= start.getY() + maxRise;
    }

    private boolean canOccupy(ServerLevel level, BlockPos feet) {
        if (!level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()) return false;
        if (!level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()) return false;
        return mob.getBbHeight() <= 1.0F
                || level.getBlockState(feet.above(2)).getCollisionShape(level, feet.above(2)).isEmpty();
    }

    private boolean canJumpFrom(ServerLevel level, BlockPos feet) {
        return mob.getBbHeight() <= 1.0F
                || level.getBlockState(feet.above(2)).getCollisionShape(level, feet.above(2)).isEmpty();
    }

    /** Моб дошёл до середины клетки и не выступает за неё: соседнюю можно застраивать. */
    private boolean settledAt(BlockPos p) {
        return mob.blockPosition().equals(p)
                && Math.hypot(mob.getX() - (p.getX() + 0.5), mob.getZ() - (p.getZ() + 0.5)) < 0.2;
    }

    /** Ещё идём в эту клетку или она соседняя, не выше чем на блок. */
    private static boolean isStep(BlockPos from, BlockPos to) {
        int flat = Math.abs(to.getX() - from.getX()) + Math.abs(to.getZ() - from.getZ());
        int rise = to.getY() - from.getY();
        return flat == 0 ? rise == 0 : flat == 1 && (rise == 0 || rise == 1);
    }

    private boolean hasFloor(ServerLevel level, BlockPos floor) {
        return !level.getBlockState(floor).getCollisionShape(level, floor).isEmpty();
    }

    /** Ширина пропасти перед мобом в направлении dir (в блоках), или -1. */
    private int gapWidth(Direction dir) {
        ServerLevel level = MobUtil.level(mob);
        BlockPos feet = mob.blockPosition();
        BlockPos ahead = feet.relative(dir);
        if (!level.getBlockState(ahead).getCollisionShape(level, ahead).isEmpty()) return -1; // впереди стена
        int max = TacticalConfig.get().parkour.maxBridgeGap + 1;
        for (int i = 1; i <= max; i++) {
            BlockPos cell = feet.below().relative(dir, i);
            if (!level.getBlockState(cell).getCollisionShape(level, cell).isEmpty()) return i - 1;
        }
        return -1;
    }

    private boolean place(ServerLevel level, BlockPos pos) {
        ItemStack stack = BuildUtil.find(mob);
        if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem bi)) return false;
        if (!level.getBlockState(pos).canBeReplaced()) return false;
        if (!level.getEntitiesOfClass(LivingEntity.class, new AABB(pos), e -> e != mob).isEmpty()) return false;

        BlockState st = bi.getBlock().defaultBlockState();
        level.setBlock(pos, st, 3);
        PlacedBlocks.mark(level, pos, mob);
        dbg(Lang.t("поставил %s в %s, режим %s, поставлено %s, осталось в руках %s", st.getBlock(), pos.toShortString(), mode, (placed + 1), (BuildUtil.count(mob) - 1)));
        level.playSound(null, pos, st.getSoundType().getPlaceSound(), SoundSource.BLOCKS, 1.0F, 0.8F);
        mob.swing(InteractionHand.MAIN_HAND);
        stack.shrink(1);
        placed++;
        cooldown = TacticalConfig.get().parkour.placeCooldownTicks;
        return true;
    }

    private void dbg(String msg) {
        if (TacticalConfig.get().tools.debug) {
            TacticalMobs.LOGGER.info("[pillar] {} {}: {}", mob.getName().getString(), mob.blockPosition().toShortString(), msg);
        }
    }
}
