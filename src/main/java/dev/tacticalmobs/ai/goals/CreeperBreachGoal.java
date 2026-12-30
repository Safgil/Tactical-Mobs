package dev.tacticalmobs.ai.goals;

import dev.tacticalmobs.util.Lang;
import dev.tacticalmobs.TacticalMobs;
import dev.tacticalmobs.ai.Aggression;
import dev.tacticalmobs.ai.MobBrain;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.util.CoverFinder;
import dev.tacticalmobs.util.Griefing;
import dev.tacticalmobs.util.MobUtil;
import dev.tacticalmobs.util.VisionUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Внезапный взрыв: игрок спрятался за блоками и до него не дойти. Крипер выбирает точку у стены на расстоянии
 * minSpotDistance..maxSpotDistance от игрока (стена толщиной 1..maxWall между ними), где меньше всего сородичей
 * (других криперов и точек, уже выбранных ими), бесшумно подходит и поджигает фитиль. Взрыв ванильный
 * (с учётом mobGriefing, заряженности и т.п.), поэтому стену пробивает штатный механизм.
 */
public class CreeperBreachGoal extends Goal {
    /** Точки, которые уже выбрали другие криперы: позиция -> игровое время, до которого заявка действует. */
    private static final Map<Long, Long> RESERVED = new HashMap<>();

    public static void clearReservations() {
        RESERVED.clear();
    }

    private final PathfinderMob mob;
    private Player player;
    private BlockPos spot;
    private int recheck;
    private int ticks;
    private boolean fuseLit;
    private boolean aborted;
    private boolean mutedByUs;

    public CreeperBreachGoal(PathfinderMob mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        var cfg = TacticalConfig.get();
        if (!cfg.features.creeperBreach) return false;
        if (!(mob.getTarget() instanceof Player p) || !p.isAlive()) return false;
        if (--recheck > 0) return false;
        recheck = 20;

        ServerLevel level = MobUtil.level(mob);
        var b = cfg.creeperBreach;
        int lvl = cfg.features.aggression ? Aggression.level(mob) : Aggression.maxLevel();
        if (lvl < b.minAggressionLevel) return false;
        if (mob.distanceToSqr(p) > b.maxDistance * b.maxDistance) return false;
        if (!Griefing.allowed(level)) return false; // при выключенном mobGriefing стену не пробить
        // игрок на виду: обычная тактика (подкрадывание); виден или дойти можно, значит, стену рвать не нужно
        if (VisionUtil.canSee(level, mob.getEyePosition(), p.getEyePosition())) return false;
        if (!MobUtil.unreachable(mob, p)) return false;

        BlockPos s = findSpot(level, p);
        if (s == null) {
            recheck = 40;
            return false;
        }
        player = p;
        spot = s;
        dbg(Lang.t("выбрана точка взрыва %s", s.toShortString()));
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return !aborted && player != null && player.isAlive() && spot != null && ticks < 400
                && mob.getTarget() == player;
    }

    @Override
    public void start() {
        ticks = 0;
        fuseLit = false;
        aborted = false;
        reserve(spot);
        setMuted(true); // подходим без звуков
        MobBrain.of(mob).unwatched = true; // разрешает небольшой спринт
    }

    @Override
    public void stop() {
        if (spot != null) RESERVED.remove(spot.asLong());
        if (!fuseLit) setMuted(false);
        MobBrain.of(mob).unwatched = false;
        player = null;
        spot = null;
        recheck = 40;
    }

    @Override
    public void tick() {
        if (aborted || spot == null || player == null) return;
        ticks++;
        ServerLevel level = MobUtil.level(mob);
        if (fuseLit) {
            mob.getNavigation().stop();
            return;
        }

        // игрок мог сместиться: точка должна оставаться подходящей
        if (ticks % 10 == 0 && !stillValid(level)) {
            RESERVED.remove(spot.asLong());
            BlockPos s = findSpot(level, player);
            if (s == null) {
                dbg(Lang.t("подходящей точки больше нет, отбой"));
                aborted = true;
                return;
            }
            spot = s;
            reserve(s);
            dbg(Lang.t("игрок сместился, новая точка %s", s.toShortString()));
        }
        if (ticks % 5 == 0) {
            mob.getNavigation().moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 1.1);
        }
        double d2 = mob.distanceToSqr(Vec3.atBottomCenterOf(spot));
        if (d2 < 2.25 || (mob.getNavigation().isDone() && d2 < 9.0)) ignite(level);
    }

    private void ignite(ServerLevel level) {
        try {
            // Creeper#ignite() запускает штатный фитиль: взрыв и учёт mobGriefing остаются ванильными
            mob.getClass().getMethod("ignite").invoke(mob);
            fuseLit = true;
            setMuted(true);
            mob.getNavigation().stop();
            dbg(Lang.t("поджёг фитиль у стены, до игрока %s", String.format("%.1f", Math.sqrt(mob.distanceToSqr(player)))));
        } catch (Exception e) {
            TacticalMobs.LOGGER.warn(Lang.t("[breach] не удалось поджечь крипера: %s", e.toString()));
            aborted = true;
        }
    }

    private boolean stillValid(ServerLevel level) {
        var b = TacticalConfig.get().creeperBreach;
        double d = Math.sqrt(Vec3.atCenterOf(spot).distanceToSqr(playerMid()));
        if (d < b.minSpotDistance - 1.0 || d > b.maxSpotDistance + 1.5) return false;
        return wall(level, spotMid(spot), playerMid()) > 0; // стена между точкой и игроком всё ещё есть
    }

    // ------------------------------------------------------------------ выбор точки

    private record Cand(BlockPos pos, double score) {}

    private BlockPos findSpot(ServerLevel level, Player p) {
        var b = TacticalConfig.get().creeperBreach;
        BlockPos pc = p.blockPosition();
        int r = (int) Math.ceil(b.maxSpotDistance) + 1;
        Vec3 pm = new Vec3(p.getX(), p.getY() + p.getBbHeight() * 0.5, p.getZ());

        // сородичи (другие криперы) одним запросом на всю область, затем считаем по клеткам
        List<Mob> kin = level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(r + b.kinRadius + 2),
                e -> e != mob && e.isAlive() && e.getType() == mob.getType());
        long now = level.getGameTime();
        RESERVED.values().removeIf(until -> until < now);
        Set<BlockPos> reserved = new HashSet<>();
        for (Long key : RESERVED.keySet()) reserved.add(BlockPos.of(key));

        List<Cand> cands = new ArrayList<>();
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                for (int dy = -3; dy <= 3; dy++) {
                    BlockPos c = pc.offset(dx, dy, dz);
                    Vec3 cm = spotMid(c);
                    double dist = cm.distanceTo(pm);
                    if (dist < b.minSpotDistance || dist > b.maxSpotDistance) continue;
                    if (!CoverFinder.isStandable(level, c)) continue;
                    int wall = wall(level, cm, pm);
                    if (wall < 1 || wall > b.maxWall) continue; // нужна стена, но не слишком толстая

                    double kinCount = 0;
                    double kr2 = b.kinRadius * b.kinRadius;
                    for (Mob k : kin) if (k.distanceToSqr(cm) <= kr2) kinCount++;
                    for (BlockPos rp : reserved) if (rp.distSqr(c) <= kr2) kinCount++;
                    double score = kinCount * 10.0 + Math.abs(wall - 1.5) * 2.0 + mob.distanceToSqr(cm) * 0.02;
                    cands.add(new Cand(c, score));
                }
            }
        }
        cands.sort(Comparator.comparingDouble(Cand::score));
        int checked = 0;
        for (Cand c : cands) {
            if (++checked > 4) break; // расчёт пути дорогой: проверяем только лучшие
            Path path = mob.getNavigation().createPath(c.pos(), 0);
            if (path != null && path.canReach()) return c.pos();
        }
        return null;
    }

    /** Сколько разных твёрдых блоков лежит на отрезке между точками. */
    private int wall(ServerLevel level, Vec3 from, Vec3 to) {
        Vec3 dir = to.subtract(from);
        double len = dir.length();
        if (len < 1.0E-4) return 0;
        Set<BlockPos> solid = new HashSet<>();
        int n = (int) Math.ceil(len / 0.25);
        for (int i = 1; i < n; i++) {
            Vec3 pt = from.add(dir.scale(i / (double) n));
            BlockPos bp = BlockPos.containing(pt);
            BlockState s = level.getBlockState(bp);
            if (!s.getCollisionShape(level, bp).isEmpty()) solid.add(bp);
        }
        return solid.size();
    }

    private Vec3 spotMid(BlockPos c) {
        return new Vec3(c.getX() + 0.5, c.getY() + 0.9, c.getZ() + 0.5);
    }

    private Vec3 playerMid() {
        return new Vec3(player.getX(), player.getY() + player.getBbHeight() * 0.5, player.getZ());
    }

    private void reserve(BlockPos s) {
        RESERVED.put(s.asLong(), mob.level().getGameTime() + 400);
    }

    private void setMuted(boolean muted) {
        if (muted == mutedByUs) return;
        mutedByUs = muted;
        MobUtil.setSneakSilent(mob, muted);
    }

    private void dbg(String msg) {
        if (TacticalConfig.get().creeperBreach.debug) {
            TacticalMobs.LOGGER.info("[breach] {} {}: {}", mob.getName().getString(), mob.blockPosition().toShortString(), msg);
        }
    }
}
