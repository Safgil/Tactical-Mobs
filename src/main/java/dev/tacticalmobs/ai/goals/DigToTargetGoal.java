package dev.tacticalmobs.ai.goals;

import dev.tacticalmobs.util.Lang;
import dev.tacticalmobs.TacticalMobs;
import dev.tacticalmobs.ai.Aggression;
import dev.tacticalmobs.ai.MobBrain;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.event.HardMechanics;
import dev.tacticalmobs.event.BloodMoon;
import dev.tacticalmobs.util.BlockBreaker;
import dev.tacticalmobs.util.BuildUtil;
import dev.tacticalmobs.util.DigClaims;
import dev.tacticalmobs.util.DigSense;
import dev.tacticalmobs.util.Griefing;
import dev.tacticalmobs.util.HazardLine;
import dev.tacticalmobs.util.HazardScan;
import dev.tacticalmobs.util.Matchers;
import dev.tacticalmobs.util.MineUtil;
import dev.tacticalmobs.util.MobUtil;
import dev.tacticalmobs.util.PlacedBlocks;
import dev.tacticalmobs.util.VisionUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/**
 * Прокоп к цели: если игрок спрятался (под землёй, в скале) и дойти нельзя, моб прорывает к нему тоннель
 * шагами по одной клетке (проход 1x2, при разнице высот лесенкой вверх или вниз).
 * <ul>
 *   <li>Что можно ломать, зависит от уровня агрессии (dig.maxHardness); на максимальном уровне ломается всё.</li>
 *   <li>Если на пути слишком твёрдый (для текущего уровня) блок, моб делает обход перпендикулярным шагом.</li>
 *   <li>Командный режим: к одной цели копает один моб, остальные идут за ним; копатель сменяется каждые shiftSteps шагов.</li>
 *   <li>Если игрока не видно, копает к последней точке, где его видели.</li>
 *   <li>Вода в проходе не мешает (моб проплывает), лава отменяет шаг.</li>
 * </ul>
 * Приоритет 1: должен перебивать ванильную атаку.
 */
public class DigToTargetGoal extends Goal {
    private enum Mode { DIG, FOLLOW }


    private final PathfinderMob mob;
    private final BlockBreaker breaker = new BlockBreaker();
    private final List<BlockPos> work = new ArrayList<>();
    private final List<BlockPos> extra = new ArrayList<>(); // расширение до воронки/цилиндра: необязательные блоки
    private Mode mode = Mode.DIG;
    private BlockPos dest;
    private BlockPos stepFrom;
    private BlockPos prevCell;
    private Entity leader;
    private UUID goalKey;
    private int recheck;
    private int stepTicks;
    private int steps;
    private int detours;
    private int reeval;
    private boolean aborted;
    private boolean rotate;
    private boolean multi;       // цель под крышей: копаем несколькими ходами
    private boolean sideTunnel;  // свой боковой ход, а не прямой
    private List<BlockPos> planned = List.of(); // найденный быстрый путь
    private BlockPos plannedAim;
    private final List<BlockPos> route = new ArrayList<>(); // промежуточные точки относительно цели

    public DigToTargetGoal(PathfinderMob mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    // ------------------------------------------------------------------ запуск

    @Override
    public boolean canUse() {
        var cfg = TacticalConfig.get();
        if (!cfg.features.digToTarget) return false;
        if (--recheck > 0) return false;
        recheck = scaled(20);

        ServerLevel level = MobUtil.level(mob);
        BlockPos g = goalPos();
        if (g == null) {
            if (cfg.dig.debug && level.getNearestPlayer(mob, 24.0) != null) why(Lang.t("нет ни цели, ни запомненной клетки игрока"));
            return false;
        }
        LivingEntity target = DigSense.knownTarget(mob);

        int lvl = aggroLevel();
        if (lvl < cfg.dig.minAggressionLevel) {
            why(Lang.t("уровень агрессии %s ниже dig.minAggressionLevel %s", lvl, cfg.dig.minAggressionLevel));
            return false;
        }
        double d2 = mob.distanceToSqr(Vec3.atCenterOf(g));
        double maxDist = DigSense.omniscient(mob)
                ? Math.max(cfg.dig.maxDistance, cfg.bloodMoon.digSenseRadius) : cfg.dig.maxDistance;
        // Высокая агрессия расширяет радиус осады, но ограничение не даёт ей разрастись бесконечно.
        double pursuitScale = 1.0 + lvl * 0.08;
        if (BloodMoon.active()) pursuitScale *= BloodMoon.nightmare() ? 1.5 : 1.2;
        maxDist = Math.min(128.0, maxDist * pursuitScale);
        if (d2 > maxDist * maxDist) {
            why(Lang.t("цель дальше dig.maxDistance"));
            return false;
        }
        if (d2 < 4.0) return false; // уже рядом
        if (!healthyEnough()) {
            why(Lang.t("мало здоровья, отступает"));
            return false;
        }
        if (!Griefing.allowed(level)) {
            why(Lang.t("игровое правило mobGriefing выключено (features.respectMobGriefing)"));
            return false;
        }
        if (pillarCase(g)) {
            why(Lang.t("игрок выше и есть блоки: работает пиллар"));
            return false;
        }
        var crossing = HazardScan.needed(mob, target);
        if (crossing != null && crossing.type() == HazardLine.Type.LAVA) {
            why(Lang.t("между мной и целью лава: нужен мост"));
            return false;
        }
        // под землёй моб быстро теряет цель из вида, поэтому игрока ищем и по запомненной клетке
        Player prey = target instanceof Player p ? p : DigSense.prey(level, MobBrain.of(mob).digPrey);
        if (prey == null) prey = level.getNearestPlayer(g.getX(), g.getY(), g.getZ(), 8.0, false);
        goalKey = !cfg.dig.teamDig ? null : prey != null ? prey.getUUID() : target != null ? target.getUUID() : null;
        // Командные боковые тоннели доступны не только под крышей: если путь к цели
        // заблокирован, группа может одновременно прокладывать несколько отдельных маршрутов.
        multi = goalKey != null && cfg.dig.teamDig && cfg.dig.maxTunnels > 1;
        Boolean blocked = reachState(g, pathTarget(target));
        if (blocked == null) { // путь ещё не посчитан: не гадаем, а спрашиваем снова через пару тиков
            recheck = 3;
            return false;
        }
        boolean open = !blocked;
        // один ход уже пробит: боковые копатели всё равно ведут свои, пока не видят игрока
        boolean heardDestination = MobBrain.of(mob).digByEar && MobBrain.of(mob).digGoal != null;
        if (open && !heardDestination
                && !(multi && DigClaims.underSiege(level, goalKey) && !seesTarget(level, target))) {
            why(Lang.t("до цели можно дойти обычным путём"));
            return false;
        }

        sideTunnel = false;
        route.clear();
        if (goalKey != null) {
            Direction from = Direction.getApproximateNearest(mob.getX() - g.getX(), 0, mob.getZ() - g.getZ());
            int around = countDiggers(level, g, prey);
            int tunnels = multi ? tunnelsFor(around, lvl) : 1;
            int slot = DigClaims.tryClaim(level, goalKey, mob, tunnels, from, priority());
            if (open && !heardDestination && slot == 0) {
                DigClaims.release(goalKey, mob.getUUID());
                return false;
            }
            if (slot < 0) {
                if (open) return false;
                Entity l = DigClaims.leader(level, goalKey, mob);
                if (l == null || l.distanceToSqr(mob) > 24.0 * 24.0) {
                    why(Lang.t("копатели уже назначены, но они далеко"));
                    return false;
                }
                leader = l;
                mode = Mode.FOLLOW;
                dbg(Lang.t("иду следом за копателем %s", l.getName().getString()));
                return true;
            }
            buildRoute(g, DigClaims.base(goalKey), slot);
            dbg(Lang.t("копателей вокруг: %s, ходов: %s, мой ход: %s", around, tunnels, (slot + 1)));
        }

        mode = Mode.DIG;
        steps = 0;
        detours = 0;
        prevCell = null;
        planned = List.of();
        if (!plan(g, lvl)) {
            if (goalKey != null) DigClaims.release(goalKey, mob.getUUID());
            recheck = scaled(60); // не получилось (слишком твёрдо, лава): пробуем позже, вдруг уровень вырос
            return false;
        }
        dbg(Lang.t("начинаю прокоп к %s, уровень агрессии %s", g.toShortString(), lvl));
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        if (aborted) return false;
        BlockPos g = goalPos();
        if (g == null) return false;
        ServerLevel level = MobUtil.level(mob);

        if (mode == Mode.FOLLOW) {
            if (leader == null || !leader.isAlive() || leader.distanceToSqr(mob) > 32.0 * 32.0) return false;
            if (goalKey != null && !DigClaims.isDigging(level, goalKey, leader)) return false;
            if (--reeval <= 0) {
                reeval = 40;
                if (Boolean.FALSE.equals(reachState(g, pathTarget(DigSense.knownTarget(mob))))) return false;
            }
            return true;
        }

        if (dest == null || rotate) return false;
        var cfg = TacticalConfig.get();
        int lvl = aggroLevel();
        int stepLimit = Math.min(512, cfg.dig.maxSteps + lvl * 12
                + (BloodMoon.nightmare() ? 64 : BloodMoon.active() ? 32 : 0));
        if (steps >= stepLimit) {
            dbg(Lang.t("достигнут предел шагов %s", stepLimit));
            return false;
        }
        if (stepTicks > 240) {
            dbg(Lang.t("шаг занял слишком долго, остановка"));
            return false;
        }
        if (!healthyEnough()) return false;
        if (--reeval <= 0) {
            reeval = 40;
            LivingEntity t = DigSense.knownTarget(mob);
            // Боковой копатель не бросает свой маршрут только потому, что увидел цель
            // из соседнего тоннеля: он продолжает идти до самой целевой области.
            boolean heardDestination = MobBrain.of(mob).digByEar && MobBrain.of(mob).digGoal != null;
            boolean done = heardDestination || sideTunnel
                    ? mob.distanceToSqr(Vec3.atCenterOf(g)) < 9.0
                    : Boolean.FALSE.equals(reachState(g, pathTarget(t)));
            if (done) {
                dbg(Lang.t("путь к цели открылся после %s шагов, дальше идёт обычный ИИ", steps));
                return false;
            }
        }
        return true;
    }

    @Override
    public void start() {
        aborted = false;
        rotate = false;
        stepTicks = 0;
        reeval = 40;
    }

    @Override
    public void stop() {
        breaker.cancel(MobUtil.level(mob), mob);
        work.clear();
        extra.clear();
        planned = List.of();
        dest = null;
        leader = null;
        if (mode == Mode.DIG && goalKey != null) DigClaims.release(goalKey, mob.getUUID());
        recheck = scaled(rotate ? 80 : (aborted ? 100 : 40));
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    // ------------------------------------------------------------------ выполнение

    @Override
    public void tick() {
        if (mode == Mode.FOLLOW) {
            tickFollow();
            return;
        }
        if (aborted || rotate) return; // ждём, пока canContinueToUse остановит цель
        BlockPos g = goalPos();
        if (g == null || dest == null) return;
        stepTicks++;
        ServerLevel level = MobUtil.level(mob);
        var cfg = TacticalConfig.get();
        int lvl = aggroLevel();

        // продлеваем заявку копателя; если её перехватил другой моб, уступаем
        if (goalKey != null && mob.tickCount % 10 == 0 && DigClaims.tryClaim(level, goalKey, mob,
                1, Direction.NORTH, priority()) < 0) {
            dbg(Lang.t("копатель перехвачен другим мобом, уступаю"));
            aborted = true;
            return;
        }
        if (cfg.dig.showParticles && mob.tickCount % 10 == 0) showPlan(level);

        // уже расчищенные клетки пропускаем
        while (!work.isEmpty()) {
            BlockPos next = work.get(0);
            FluidState fluid = level.getBlockState(next).getFluidState();
            if (fluid.is(FluidTags.LAVA)) {
                dbg(Lang.t("в запланированном проходе появилась лава, отменяю шаг"));
                aborted = true;
                return;
            }
            if (!level.getBlockState(next).getCollisionShape(level, next).isEmpty()
                    || (!fluid.isEmpty() && !cfg.dig.swimThroughWater)) break;
            work.remove(0);
        }
        if (!work.isEmpty()) {
            if (digCell(level, work.get(0), lvl, 1)) work.remove(0);
            return;
        }

        // расширяем проход: что нельзя или не достать, просто пропускаем
        while (!extra.isEmpty() && !DigRules.canWiden(mob, level, extra.get(0), lvl)) extra.remove(0);
        if (!extra.isEmpty()) {
            stepTicks = 0; // расширение не считается зависшим шагом
            if (digCell(level, extra.get(0), lvl, 2)) extra.remove(0);
            return;
        }

        // Повторная проверка перед входом: жидкости могли появиться после планирования.
        FluidState destinationFluid = level.getBlockState(dest).getFluidState();
        if (destinationFluid.is(FluidTags.LAVA)
                || level.getBlockState(dest.below()).getFluidState().is(FluidTags.LAVA)) {
            dbg(Lang.t("лава появилась у целевой клетки, отменяю шаг"));
            aborted = true;
            return;
        }
        // проход расчищен: идём в целевую клетку
        mob.getNavigation().stop();
        Vec3 c = Vec3.atBottomCenterOf(dest);
        mob.getLookControl().setLookAt(c.x, c.y + 1.0, c.z);
        mob.getMoveControl().setWantedPosition(c.x, c.y, c.z, 1.0);

        boolean arrived = mob.blockPosition().equals(dest)
                || (Math.hypot(mob.getX() - c.x, mob.getZ() - c.z) < 0.35 && Math.abs(mob.getY() - c.y) < 1.0);
        if (!arrived) return;

        steps++;
        stepTicks = 0;
        prevCell = stepFrom;
        // смена копателя: если рядом есть помощники, уступаем им место
        int shift = cfg.dig.shiftSteps;
        // сапёр не уступает место: помощник без кирки может не взять эту стену
        if (!multi && goalKey != null && shift > 0 && steps % shift == 0 && !priority() && hasHelpers()) {
            dbg(Lang.t("смена копателя после %s шагов", steps));
            rotate = true;
            return;
        }
        if (!plan(g, lvl)) aborted = true;
    }

    private void tickFollow() {
        if (leader == null) return;
        mob.getLookControl().setLookAt(leader);
        if (mob.tickCount % 10 == 0) {
            if (mob.distanceToSqr(leader) > 9.0) mob.getNavigation().moveTo(leader, 1.0);
            else mob.getNavigation().stop();
        }
    }

    /** true, когда блок сломан. speedUp: во сколько раз быстрее обычного. */
    private boolean digCell(ServerLevel level, BlockPos cell, int lvl, int speedUp) {
        BlockState state = level.getBlockState(cell);
        String why = DigRules.blockReason(mob, level, cell, state, lvl);
        if (why != null) {
            dbg(Lang.t("не могу сломать %s %s: %s", state.getBlock(), cell.toShortString(), why));
            aborted = true;
            return false;
        }
        Vec3 center = Vec3.atCenterOf(cell);
        if (mob.getEyePosition().distanceToSqr(center) > MineUtil.REACH_SQ) {
            dbg(Lang.t("клетка %s вне досягаемости, остановка", cell.toShortString()));
            aborted = true;
            return false;
        }
        mob.getNavigation().stop();
        mob.getLookControl().setLookAt(center);
        ItemStack tool = mob.getMainHandItem();
        breaker.begin(level, mob, cell);
        double pressure = 1.0 + lvl * 0.10;
        if (BloodMoon.active()) pressure *= BloodMoon.nightmare() ? 1.25 : 1.12;
        int breakTime = Math.max(3, (int) Math.ceil(DigRules.breakTicks(level, cell, state, tool) / (speedUp * pressure)));
        if (!breaker.tick(level, mob, breakTime, true)) return false;

        dbg(Lang.t("сломал %s %s", state.getBlock(), cell.toShortString()));
        MineUtil.takeDrops(level, mob, cell, breaker.takeDrops());
        PlacedBlocks.forget(level, cell);
        MobBrain.of(mob).aggression += TacticalConfig.get().dig.aggressionPerBlock; // осада злит
        if (TacticalConfig.get().tools.damageTools && BuildUtil.isMiningTool(tool)) {
            tool.hurtAndBreak(1, mob, EquipmentSlot.MAINHAND);
        }
        return true;
    }

    /** Поперечное сечение вокруг следующей клетки: круг радиусом r, пол не трогаем. */
    private void widen(BlockPos from, BlockPos to, BlockPos g) {
        extra.clear();
        String shape = TacticalConfig.get().dig.shape;
        int r;
        if ("cylinder".equalsIgnoreCase(shape)) r = 1;
        else if ("funnel".equalsIgnoreCase(shape)) r = Mth.clamp((int) (Math.sqrt(to.distSqr(g)) / 5.0), 0, 3);
        else return;
        if (r == 0 || (from.getX() == to.getX() && from.getZ() == to.getZ())) r = Math.min(r, 1);
        Direction dir = Direction.getApproximateNearest(to.getX() - from.getX(), 0, to.getZ() - from.getZ());
        Direction side = dir.getClockWise();
        for (int lat = -r; lat <= r; lat++) {
            for (int h = 0; h <= r + 1; h++) {
                if (r > 0 && lat * lat + (h - 1) * (h - 1) <= r * r + r) extra.add(to.relative(side, lat).above(h));
            }
        }
    }

    // ------------------------------------------------------------------ планирование шага

    /** Выбирает следующий шаг: прямой, а если он невозможен, перпендикулярный обход. */
    private boolean plan(BlockPos g, int lvl) {
        ServerLevel level = MobUtil.level(mob);
        var cfg = TacticalConfig.get();
        BlockPos cur = mob.blockPosition();
        BlockPos aim = g;
        while (!route.isEmpty()) {
            BlockPos point = g.offset(route.get(0));
            if (Math.abs(point.getX() - cur.getX()) <= 1 && Math.abs(point.getZ() - cur.getZ()) <= 1) {
                route.remove(0); // точка пройдена, идём к следующей
                prevCell = null;
            } else {
                aim = point;
                break;
            }
        }
        if (cfg.dig.weakSpots && planFastest(level, cur, aim, g, lvl)) return true;
        // быстрый путь не найден или выключен: прежний шаг по прямой с обходом
        List<DigRules.Step> candidates = DigRules.candidates(cur, aim);
        if (candidates.isEmpty()) {
            dbg(Lang.t("цель прямо над мобом: копать вверх нельзя, нужен пиллар"));
            return false;
        }
        String lastWhy = Lang.t("нет вариантов");
        for (int i = 0; i < candidates.size(); i++) {
            DigRules.Step st = candidates.get(i);
            if (prevCell != null && st.dest().equals(prevCell)) continue; // не топчемся на месте
            List<BlockPos> cells = new ArrayList<>();
            String why = DigRules.evaluate(mob, level, st, lvl, cells);
            if (why != null) {
                lastWhy = st.dest().toShortString() + ": " + why;
                continue;
            }
            if (i == 0) {
                detours = 0;
            } else if (++detours > cfg.dig.maxDetours + lvl * 2
                    + (BloodMoon.nightmare() ? 8 : BloodMoon.active() ? 4 : 0)) {
                int limit = cfg.dig.maxDetours + lvl * 2
                        + (BloodMoon.nightmare() ? 8 : BloodMoon.active() ? 4 : 0);
                dbg(Lang.t("слишком много обходных шагов подряд (%s), остановка", limit));
                break;
            } else {
                dbg(Lang.t("прямой путь заблокирован, обход через %s", st.dest().toShortString()));
            }
            work.clear();
            work.addAll(cells);
            widen(cur, st.dest(), g);
            dest = st.dest();
            stepFrom = cur;
            return true;
        }
        if (!route.isEmpty()) { // коридором не пройти: копаем напрямую
            route.clear();
            detours = 0;
            return plan(g, lvl);
        }
        dbg(Lang.t("шаг заблокирован (%s), уровень %s", lastWhy, lvl));
        return false;
    }

    /** Следующий шаг по самому быстрому пути. Путь запоминается, чтобы не искать его на каждой клетке. */
    private boolean planFastest(ServerLevel level, BlockPos cur, BlockPos aim, BlockPos g, int lvl) {
        for (int attempt = 0; attempt < 2; attempt++) {
            int i = planned.indexOf(cur);
            boolean fresh = i < 0 || i + 1 >= planned.size() || plannedAim == null || plannedAim.distSqr(aim) > 4.0;
            if (fresh) {
                planned = DigRules.fastestPath(mob, level, cur, aim, lvl);
                plannedAim = aim;
                i = 0;
                if (planned.size() < 2) return false;
            }
            BlockPos next = planned.get(i + 1);
            if (next.equals(prevCell)) break; // не топчемся на месте
            List<BlockPos> cells = new ArrayList<>();
            if (DigRules.evaluate(mob, level, DigRules.step(cur, next), lvl, cells) == null) {
                work.clear();
                work.addAll(cells);
                widen(cur, next, g);
                dest = next;
                stepFrom = cur;
                detours = 0;
                return true;
            }
            planned = List.of(); // мир изменился: ищем заново
            if (fresh) break;
        }
        planned = List.of();
        return false;
    }

    // ------------------------------------------------------------------ вспомогательное

    /** Время или пауза с учётом dig.activity. */
    static int scaled(int ticks) {
        return Math.max(1, (int) Math.round(ticks / Math.max(0.1, TacticalConfig.get().dig.activity)));
    }

    /** Сапёр вне очереди: ему достаётся место копателя, занятое мобом без кирки. */
    private boolean priority() {
        return TacticalConfig.get().dig.sappersOnly && DigRules.isSapper(mob);
    }

    /** Сколько копателей сейчас охотится на эту цель рядом с ней (включая самого моба). */
    private int countDiggers(ServerLevel level, BlockPos g, Player prey) {
        double r = TacticalConfig.get().dig.countRadius;
        return level.getEntitiesOfClass(PathfinderMob.class, new AABB(g).inflate(r), e -> {
            if (!e.isAlive() || !Matchers.isDigger(e)) return false;
            if (e == mob || (prey != null && e.getTarget() == prey)) return true;
            MobBrain.State st = MobBrain.of(e);
            return st.digGoal != null && st.digGoalUntil > level.getGameTime() && st.digGoal.distSqr(g) <= 64.0;
        }).size();
    }

    /**
     * Число независимых ходов растёт вместе с агрессией.
     * Обычная ночь: 1/1/2/3/4 хода по уровням 0-4.
     * Кровавая ночь требует минимум 3, кошмарная — до 4, если хватает мобов.
     * Реальное число ограничено количеством копателей и настройками сервера.
     */
    private static int tunnelsFor(int mobs, int aggressionLevel) {
        var d = TacticalConfig.get().dig;
        int available = Math.max(1, (int) Math.ceil(mobs / (double) Math.max(1, d.mobsPerTunnel)));
        int desired = aggressionLevel < 2 ? 1 : aggressionLevel;
        if (BloodMoon.active()) desired = Math.max(desired, BloodMoon.nightmare() ? 4 : 3);
        int cap = Math.max(1, Math.min(d.maxTunnels, DigClaims.MAX_SLOTS));
        return Mth.clamp(Math.min(desired, available), 1, cap);
    }

    /** Боковой ход сразу отходит в сторону на flankRadius и только потом поворачивает к цели. */
    private void buildRoute(BlockPos g, Direction base, int slot) {
        if (slot <= 0 || base == null) return;
        sideTunnel = true;
        int r = TacticalConfig.get().dig.flankRadius;
        int along = (int) ((mob.getX() - g.getX()) * base.getStepX() + (mob.getZ() - g.getZ()) * base.getStepZ());
        along = Mth.clamp(along, Math.min(r, 30), 30);
        Direction side = slot == 2 ? base.getCounterClockWise() : base.getClockWise();
        int lane = slot == 3 ? r * 2 : r;
        route.add(BlockPos.ZERO.relative(base, along).relative(side, lane));
        if (slot == 3) { // обход с противоположной стороны
            route.add(BlockPos.ZERO.relative(base, -r).relative(side, lane));
            route.add(BlockPos.ZERO.relative(base, -r));
        } else {
            route.add(BlockPos.ZERO.relative(side, lane));
        }
    }

    private boolean seesTarget(ServerLevel level, LivingEntity t) {
        return t != null && VisionUtil.canSee(level, mob.getEyePosition(), t.getEyePosition());
    }

    /** Куда копаем: клетка цели, которую моб вправе знать, иначе запомненная клетка (см. DigSense). */
    private BlockPos goalPos() {
        MobBrain.State st = MobBrain.of(mob);
        // Если последняя информация пришла со слуха, используем именно место шума,
        // даже когда ванильная цель всё ещё хранит координаты невидимого игрока.
        if ((st.digByEar || st.digPinned) && st.digGoal != null && st.digGoalUntil > mob.level().getGameTime()) return st.digGoal;
        LivingEntity t = DigSense.knownTarget(mob);
        if (t != null) return t.blockPosition();
        // Звуковая точка — самостоятельная цель: для неё не требуется ни визуальный контакт,
        // ни включённая опция преследования последней увиденной позиции.
        if (!st.digByEar && !TacticalConfig.get().dig.digToLastSeen && !DigSense.omniscient(mob)) return null;
        if (st.digGoal != null && st.digGoalUntil > mob.level().getGameTime()) return st.digGoal;
        return null;
    }

    private LivingEntity pathTarget(LivingEntity target) {
        // Если координата получена на слух, нельзя подменять её актуальной позицией скрытого игрока.
        MobBrain.State st = MobBrain.of(mob);
        return (st.digByEar || st.digPinned) ? null : target;
    }

    private Boolean reachState(BlockPos g, LivingEntity target) {
        if (target != null) return MobUtil.reachState(mob, target);
        return MobUtil.reachState(mob, g);
    }

    /** Уровень агрессии; если система агрессии выключена, моб считается максимально злым. */
    private int aggroLevel() {
        if (!TacticalConfig.get().features.aggression) return Aggression.maxLevel();
        return Aggression.level(mob);
    }

    private boolean healthyEnough() {
        var cfg = TacticalConfig.get();
        if (!cfg.features.retreatAndHeal) return true;
        return mob.getHealth() / mob.getMaxHealth() >= cfg.tactics.retreatHealthFraction;
    }

    /** Игрок выше и рядом, и у моба есть блоки: строит PillarBridgeGoal. */
    private boolean pillarCase(BlockPos g) {
        var f = TacticalConfig.get().features;
        double dy = g.getY() - mob.getY();
        double hd = Math.hypot(mob.getX() - (g.getX() + 0.5), mob.getZ() - (g.getZ() + 0.5));
        return f.pillaring && dy >= 1.8 && hd <= 6 && !BuildUtil.find(mob).isEmpty();
    }

    /** Есть ли рядом другие копатели с той же целью (им можно уступить место). */
    private boolean hasHelpers() {
        LivingEntity t = mob.getTarget();
        return !MobUtil.level(mob).getEntitiesOfClass(PathfinderMob.class, mob.getBoundingBox().inflate(16.0),
                e -> e != mob && e.isAlive() && Matchers.isDigger(e) && e.getTarget() == t).isEmpty();
    }

    private void showPlan(ServerLevel level) {
        for (BlockPos c : work) {
            level.sendParticles(ParticleTypes.END_ROD, c.getX() + 0.5, c.getY() + 0.5, c.getZ() + 0.5, 1, 0, 0, 0, 0);
        }
        if (dest != null) {
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, dest.getX() + 0.5, dest.getY() + 0.5, dest.getZ() + 0.5, 2, 0.2, 0.2, 0.2, 0);
        }
    }

    private int nextWhy;

    /** Причина, по которой моб не копает; пишется в лог не чаще раза в 5 секунд на моба (при dig.debug). */
    private void why(String msg) {
        if (!TacticalConfig.get().dig.debug || mob.tickCount < nextWhy) return;
        nextWhy = mob.tickCount + 100;
        dbg(Lang.t("не копаю: %s", msg));
    }

    private void dbg(String msg) {
        if (TacticalConfig.get().dig.debug) {
            TacticalMobs.LOGGER.info("[dig] {} {}: {}", mob.getName().getString(), mob.blockPosition().toShortString(), msg);
        }
    }
}
