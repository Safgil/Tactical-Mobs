package dev.tacticalmobs.ai.goals;

import dev.tacticalmobs.util.Lang;
import dev.tacticalmobs.TacticalMobs;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.util.BlockBreaker;
import dev.tacticalmobs.util.BuildUtil;
import dev.tacticalmobs.util.Matchers;
import dev.tacticalmobs.util.Griefing;
import dev.tacticalmobs.util.HazardLine;
import dev.tacticalmobs.util.HazardScan;
import dev.tacticalmobs.util.MineUtil;
import dev.tacticalmobs.util.MobUtil;
import dev.tacticalmobs.util.PlacedBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;

/**
 * Добыча строительных блоков для пиллара и мостов. Работает, только если у моба нет блоков в руках.
 * <ul>
 *   <li>Подбор: рядом лежит подходящий блок, и это выгодно (игрок на высоте/недосягаем
 *       либо блок лежит по пути к игроку), моб идёт и подбирает его.</li>
 *   <li>Добыча: блоков нет, а они нужны, и в основной руке кирка/лопата, моб ломает подходящий блок рядом
 *       и забирает выпавшее себе.</li>
 * </ul>
 * Приоритет 1: цель должна уметь перебить ванильную атаку, иначе моб так и будет стоять под игроком.
 */
public class GatherBlocksGoal extends Goal {
    private enum Mode { NONE, PICKUP, MINE }

    private final PathfinderMob mob;
    private final BlockBreaker breaker = new BlockBreaker();
    private Mode mode = Mode.NONE;
    private ItemEntity item;
    private BlockPos mineTarget;
    private int recheck;
    private int ticks;
    private int reevaluate;
    private int lavaWidth;       // ширина лавы впереди; 0, если лавы нет
    private BlockPos failedTarget; // до этого блока не удалось добраться

    public GatherBlocksGoal(PathfinderMob mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    // ------------------------------------------------------------------ условия запуска

    @Override
    public boolean canUse() {
        var cfg = TacticalConfig.get();
        if (!cfg.features.gatherBlocks) return false;
        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive()) return false;
        if (--recheck > 0) return false;
        recheck = 20;
        if (!healthyEnough()) return false;
        double d2 = mob.distanceToSqr(target);
        if (d2 > 32.0 * 32.0) return false;
        ServerLevel level = MobUtil.level(mob);
        if (!Griefing.allowed(level)) return false; // ни добывать, ни подбирать
        lavaWidth = lavaWidth(target);
        if (stocked()) return false;
        if (lavaWidth > 0) freeOffhand(level);

        ItemStack held = mob.getMainHandItem();
        boolean canMine = cfg.features.mineBlocks
                && (cfg.tools.mineByHand || BuildUtil.isMiningTool(held) || handMining());
        List<ItemEntity> items = findItems(level);
        boolean needs = lavaWidth > 0 || needsBlocks(target);
        dbg(Lang.t("needs=%s, предметов рядом=%s, может копать=%s, в руке=%s, до цели=%s", needs, items.size(), canMine, held.getItem(), String.format("%.1f", Math.sqrt(d2))));

        int checked = 0;
        for (ItemEntity e : items) {
            // по пути подбираем только пока бой не вплотную; если цель недосягаема, подбираем в любом случае
            if (!needs && !(d2 >= 9.0 && onTheWay(e, target))) continue;
            if (BuildUtil.space(mob, e.getItem()) <= 0) continue;
            if (++checked > 3) break; // расчёт пути дорогой, пробуем только ближайшие
            Path path = mob.getNavigation().createPath(e, 0);
            if (path == null || !path.canReach()) continue;
            item = e;
            mode = Mode.PICKUP;
            dbg(Lang.t("идёт подбирать предмет %s", e.getItem()));
            return true;
        }

        if (needs && canMine) {
            BlockPos b = findMineTarget(level, target);
            if (b != null) {
                mineTarget = b;
                mode = Mode.MINE;
                dbg(Lang.t("идёт добывать блок %s %s", level.getBlockState(b).getBlock(), b.toShortString()));
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean canContinueToUse() {
        if (mode == Mode.NONE) return false;
        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive() || !healthyEnough()) return false;
        if (ticks > (mode == Mode.MINE ? 300 : 200)) {
            failedTarget = mineTarget;
            return false;
        }
        if (stocked()) return false;
        if (--reevaluate <= 0) {
            reevaluate = 20;
            if (mob.distanceToSqr(target) > 32.0 * 32.0) return false;
            if (mode == Mode.PICKUP) {
                if (item == null || !item.isAlive()) return false;
                if (lavaWidth == 0 && !needsBlocks(target) && !onTheWay(item, target)) return false;
            } else if (lavaWidth == 0 && !needsBlocks(target)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public void start() {
        ticks = 0;
        reevaluate = 20;
        if (mode == Mode.PICKUP && item != null) {
            mob.getNavigation().moveTo(item.getX(), item.getY(), item.getZ(), 1.15);
        }
    }

    @Override
    public void stop() {
        breaker.cancel(MobUtil.level(mob), mob);
        mode = Mode.NONE;
        item = null;
        mineTarget = null;
        recheck = 20;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    // ------------------------------------------------------------------ выполнение

    @Override
    public void tick() {
        ticks++;
        ServerLevel level = MobUtil.level(mob);
        if (mode == Mode.PICKUP) tickPickup();
        else if (mode == Mode.MINE) tickMine(level);
    }

    private void tickPickup() {
        if (item == null || !item.isAlive()) {
            mode = Mode.NONE;
            return;
        }
        mob.getLookControl().setLookAt(item);
        if (mob.distanceToSqr(item) > 2.25) {
            if (mob.tickCount % 10 == 0 || mob.getNavigation().isDone()) {
                mob.getNavigation().moveTo(item.getX(), item.getY(), item.getZ(), 1.15);
            }
            return;
        }
        if (item.hasPickUpDelay()) return;

        ItemStack stack = item.getItem();
        ItemStack rest = BuildUtil.store(mob, stack);
        int taken = stack.getCount() - rest.getCount();
        if (taken > 0) {
            mob.setPersistenceRequired(); // с вещами игрока моб не должен исчезнуть
            mob.take(item, taken); // анимация «подлёта» предмета
            if (rest.isEmpty()) item.discard();
            else item.setItem(rest);
        }
        mode = Mode.NONE; // следующий цикл решит, нужно ли ещё
    }

    private void tickMine(ServerLevel level) {
        var cfg = TacticalConfig.get();
        ItemStack tool = mob.getMainHandItem();
        BlockState state = level.getBlockState(mineTarget);
        if (!minable(level, mineTarget, state, tool)) {
            breaker.cancel(level, mob); // блок изменился или инструмент сломался
            mode = Mode.NONE;
            return;
        }

        Vec3 center = Vec3.atCenterOf(mineTarget);
        // дальность считаем от глаз: так достаём и блок над головой, не пытаясь «подойти» к потолку
        if (mob.getEyePosition().distanceToSqr(center) > MineUtil.REACH_SQ) {
            if (mob.tickCount % 10 == 0 || mob.getNavigation().isDone()) {
                mob.getNavigation().moveTo(center.x, center.y, center.z, 1.0);
            }
            return;
        }
        mob.getNavigation().stop();
        mob.getLookControl().setLookAt(center);

        breaker.begin(level, mob, mineTarget);
        if (!breaker.tick(level, mob, mineTicks(level, mineTarget, state, tool), true)) return;

        // блок сломан: строительные предметы забираем себе, остальное падает на землю
        MineUtil.takeDrops(level, mob, mineTarget, breaker.takeDrops());
        PlacedBlocks.forget(level, mineTarget);
        if (cfg.tools.damageTools && BuildUtil.isMiningTool(tool)) tool.hurtAndBreak(1, mob, EquipmentSlot.MAINHAND);
        mineTarget = null;
        mode = Mode.NONE;
    }

    // ------------------------------------------------------------------ «выгодно ли это»

    /** Раненый моб отступает (RetreatHealGoal), а не копает. */
    private boolean healthyEnough() {
        var cfg = TacticalConfig.get();
        if (!cfg.features.retreatAndHeal) return true;
        return mob.getHealth() / mob.getMaxHealth() >= cfg.tactics.retreatHealthFraction;
    }

    /**
     * Блоки реально нужны: игрок выше (нужен пиллар) или на одном уровне, но дойти нельзя (нужен мост).
     * Условия повторяют PillarBridgeGoal, только с запасом по дистанции: готовимся заранее.
     */
    private boolean needsBlocks(LivingEntity target) {
        var f = TacticalConfig.get().features;
        double dy = target.getY() - mob.getY();
        double hd = MobUtil.horizontalDistance(mob, target.position());
        boolean pillar = f.pillaring && dy >= 1.8 && hd <= 12;
        boolean bridge = f.bridging && Math.abs(dy) < 2.5 && hd < 24;
        if (!pillar && !bridge) return false;
        Path cur = mob.getNavigation().getPath(); // уже идёт по полному пути к цели: блоки не нужны, новый расчёт пропускаем
        if (cur != null && cur.canReach() && !cur.isDone()) return false;
        return MobUtil.unreachable(mob, target);
    }

    private int lavaWidth(LivingEntity target) {
        var c = HazardScan.needed(mob, target);
        return c != null && c.type() == HazardLine.Type.LAVA ? c.width() : 0;
    }

    /** Блоков набрано достаточно: на мост через лаву с запасом в два или обычный запас. */
    private boolean stocked() {
        int wanted = TacticalConfig.get().tools.wantedBlocks;
        if (lavaWidth == 0) return BuildUtil.count(mob) >= wanted;
        return BuildUtil.countBridge(mob) >= Math.max(wanted, lavaWidth + 2);
    }

    private boolean handMining() {
        return lavaWidth > 0 && TacticalConfig.get().bridge.handMining;
    }

    /** Гравий, доски и т.п. в левой руке для моста не годятся и занимают место: бросаем. */
    private void freeOffhand(ServerLevel level) {
        ItemStack off = mob.getOffhandItem();
        if (BuildUtil.isBuildBlock(off) && !BuildUtil.isBridgeBlock(mob, off)) {
            Block.popResource(level, mob.blockPosition(), off.copy());
            mob.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        }
    }

    private boolean useful(ItemStack s) {
        return lavaWidth > 0 ? BuildUtil.isBridgeBlock(mob, s) : BuildUtil.isBuildBlock(s);
    }

    /** Предмет лежит «по пути»: между мобом и игроком, не дальше wayCorridor от прямой линии. */
    private boolean onTheWay(ItemEntity e, LivingEntity target) {
        Vec3 a = mob.position();
        Vec3 ab = target.position().subtract(a);
        double len2 = ab.lengthSqr();
        if (len2 < 1.0E-4) return false;
        Vec3 p = e.position();
        double t = p.subtract(a).dot(ab) / len2;
        if (t <= 0.0 || t >= 1.0) return false; // позади моба или за игроком
        Vec3 closest = a.add(ab.scale(t));
        return p.distanceTo(closest) <= TacticalConfig.get().tools.wayCorridor;
    }

    // ------------------------------------------------------------------ поиск

    private List<ItemEntity> findItems(ServerLevel level) {
        double r = TacticalConfig.get().tools.gatherRadius;
        List<ItemEntity> list = new ArrayList<>(level.getEntitiesOfClass(ItemEntity.class,
                mob.getBoundingBox().inflate(r),
                e -> e.isAlive() && useful(e.getItem())));
        list.sort(Comparator.comparingDouble(mob::distanceToSqr));
        return list;
    }

    /** Подходит ли блок для добычи этим мобом. */
    private boolean minable(ServerLevel level, BlockPos p, BlockState s, ItemStack tool) {
        if (s.isAir() || s.hasBlockEntity() || !s.getFluidState().isEmpty()) return false;
        if (s.getDestroySpeed(level, p) < 0) return false; // бедрок и т.п.
        // не раскапываем то, что моб сам поставил (иначе цикл «поставил - раскопал»)
        if (!TacticalConfig.get().tools.mineOwnPlacedBlocks && PlacedBlocks.isPlaced(level, p)) return false;
        boolean correct = handMining() || MineUtil.correctTool(s, tool);
        if (!Matchers.MINE.matches(s) || !correct) return false;
        if (level.getBlockState(p.above()).getBlock() instanceof FallingBlock) return false; // не засыпать себя

        boolean exposed = false; // блок должен быть открыт хотя бы с одной стороны, туннели не роем
        for (Direction d : Direction.values()) {
            BlockPos n = p.relative(d);
            BlockState ns = level.getBlockState(n);
            if (!ns.getFluidState().isEmpty()) return false; // не открываем воду и лаву
            if (ns.getCollisionShape(level, n).isEmpty()) exposed = true;
        }
        return exposed;
    }

    private boolean dropsBuildBlock(ServerLevel level, BlockPos p, BlockState s, ItemStack tool) {
        for (ItemStack d : Block.getDrops(s, level, p, null, mob, tool)) {
            if (useful(d) && BuildUtil.space(mob, d) > 0) return true;
        }
        return false;
    }

    /** Ближайший к мобу (и чуть ближе к игроку) блок, который можно добыть. Под ногами не копаем. */
    private BlockPos findMineTarget(ServerLevel level, LivingEntity target) {
        ItemStack tool = mob.getMainHandItem();
        BlockPos origin = mob.blockPosition();
        int r = lavaWidth > 0 ? TacticalConfig.get().bridge.mineRadius : TacticalConfig.get().tools.mineRadius;
        Vec3 tp = target.position();
        var tools = TacticalConfig.get().tools;
        boolean onTower = PlacedBlocks.recentlyBuilt(level, mob, 200); // стоит на башне: ходить за блоками некуда
        Vec3 eye = mob.getEyePosition();

        record Cand(BlockPos pos, double score) {}
        List<Cand> cands = new ArrayList<>();
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                for (int dy = -1; dy <= 2; dy++) {
                    BlockPos p = origin.offset(dx, dy, dz);
                    if (dx == 0 && dz == 0 && dy < 0) continue; // не подкапываем сами себя
                    if (p.equals(failedTarget) || !minable(level, p, level.getBlockState(p), tool)) continue;
                    if (onTower && eye.distanceToSqr(Vec3.atCenterOf(p)) > MineUtil.REACH_SQ) continue;
                    double score = origin.distSqr(p) + 0.3 * p.distToCenterSqr(tp.x, tp.y, tp.z);
                    // на башне приоритет блокам над головой: это и материал, и свободное место для прыжка
                    if (onTower && tools.mineAbove && dy >= 2) score -= 6.0;
                    cands.add(new Cand(p, score));
                }
            }
        }
        cands.sort(Comparator.comparingDouble(Cand::score));
        dbg(Lang.t("кандидатов на добычу в радиусе %s: %s%s", r, cands.size(), (onTower ? Lang.t(" (моб на башне, только в зоне досягаемости)") : "")));
        int checks = 0;
        for (Cand c : cands) {
            if (++checks > (lavaWidth > 0 ? 40 : 5)) break; // ради моста ищем дольше: нужен блок того же вида // проверка выпадающих предметов дорогая
            if (dropsBuildBlock(level, c.pos(), level.getBlockState(c.pos()), tool)) return c.pos();
        }
        return null;
    }

    /** Время добычи в тиках: как у игрока (твёрдость * 30 / скорость инструмента), с множителем и пределом. */
    private int mineTicks(ServerLevel level, BlockPos p, BlockState s, ItemStack tool) {
        return MineUtil.mineTicks(level, p, s, tool);
    }

    private void dbg(String msg) {
        if (TacticalConfig.get().tools.debug) {
            TacticalMobs.LOGGER.info("[gather] {} {}: {}", mob.getName().getString(), mob.blockPosition().toShortString(), msg);
        }
    }
}
