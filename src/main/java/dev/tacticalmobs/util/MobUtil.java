package dev.tacticalmobs.util;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Мелкие помощники для целей ИИ. */
public final class MobUtil {
    private MobUtil() {}

    public static ServerLevel level(Mob mob) {
        return (ServerLevel) mob.level();
    }

    /** Сравнение типа сущности по ID ("minecraft:creeper"), не зависит от переименований констант EntityType. */
    public static boolean isType(Entity e, String... ids) {
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString();
        for (String s : ids) {
            if (s.equals(id)) return true;
        }
        return false;
    }

    /** Дальнобойный = держит лук, арбалет или трезубец. */
    public static boolean isRanged(Mob mob) {
        ItemStack s = mob.getMainHandItem();
        return s.is(Items.BOW) || s.is(Items.CROSSBOW) || s.is(Items.TRIDENT);
    }

    private record Cached(long until, boolean value) {}

    private record Key(UUID mob, Object target) {}

    private static final Map<Key, Cached> REACH_CACHE = new HashMap<>();
    private static long budgetTick = -1;
    private static int budgetUsed;
    /** Сколько расчётов пути разрешено за один тик на весь сервер (расчёт пути до недостижимой цели дорогой). */
    private static final int MAX_PATHS_PER_TICK = 4;
    private static final int CACHE_TICKS = 40;

    /**
     * true, если до цели нельзя дойти обычным путём. Результат кэшируется на 2 секунды на моба,
     * а число новых расчётов за тик ограничено: иначе десятки мобов, которым не добраться до игрока,
     * каждую секунду считают дорогой поиск пути и сервер лагает.
     */
    public static boolean unreachable(PathfinderMob mob, LivingEntity target) {
        return Boolean.TRUE.equals(reachState(mob, target));
    }

    /** То же для клетки (например, запомненная позиция игрока). */
    public static boolean unreachable(PathfinderMob mob, BlockPos pos) {
        return Boolean.TRUE.equals(reachState(mob, pos));
    }

    /** TRUE: не дойти, FALSE: дойти можно, null: пока не посчитано (лимит расчётов на тик), спроси позже. */
    public static Boolean reachState(PathfinderMob mob, LivingEntity target) {
        return cachedReach(mob, target.getUUID(), () -> mob.getNavigation().createPath(target, 0));
    }

    public static Boolean reachState(PathfinderMob mob, BlockPos pos) {
        // клетки группируются по 4: игрок, сделавший шаг, не должен заставлять всех пересчитывать путь
        BlockPos key = new BlockPos(pos.getX() >> 2, pos.getY() >> 2, pos.getZ() >> 2);
        return cachedReach(mob, key, () -> mob.getNavigation().createPath(pos, 0));
    }

    private static Boolean cachedReach(PathfinderMob mob, Object target, java.util.function.Supplier<Path> path) {
        long now = mob.level().getGameTime();
        Key key = new Key(mob.getUUID(), target);
        Cached c = REACH_CACHE.get(key);
        if (c != null && c.until() > now) return c.value();
        if (now != budgetTick) {
            budgetTick = now;
            budgetUsed = 0;
        }
        if (budgetUsed >= MAX_PATHS_PER_TICK) return c != null ? c.value() : null; // бюджет исчерпан: старый ответ или «не знаю»
        budgetUsed++;
        Path p = path.get();
        // в прыжке и падении наземная навигация пути не строит: это не значит, что дойти нельзя
        if (p == null && !mob.onGround() && !mob.isInWater() && !mob.isInLava() && !mob.isPassenger()) {
            budgetUsed--; // путь не считался: бюджет тика не тратим
            return c != null ? c.value() : null;
        }
        boolean v = p == null || !p.canReach();
        if (REACH_CACHE.size() > 4096) REACH_CACHE.values().removeIf(x -> x.until() < now);
        REACH_CACHE.put(key, new Cached(now + CACHE_TICKS, v));
        return v;
    }

    public static void clearCache() {
        REACH_CACHE.clear();
        budgetTick = -1;
    }

    /** Смотрит ли игрок в сторону точки (в пределах конуса, угол задан полностью). */
    /** Метка в NBT моба: беззвучие включили мы (крадущийся крипер). */
    private static final String SNEAK_SILENT = "tacticalmobs_sneak_silent";

    public static void setSneakSilent(Mob mob, boolean silent) {
        if (silent) mob.addTag(SNEAK_SILENT);
        else mob.removeTag(SNEAK_SILENT);
        mob.setSilent(silent);
    }

    /** Моба выгрузили посреди подкрадывания: без этого он остался бы беззвучным навсегда. */
    public static void restoreSound(Mob mob) {
        if (mob.removeTag(SNEAK_SILENT)) mob.setSilent(false);
    }

    public static boolean looksAt(Player p, Vec3 pos, double coneDegrees) {
        Vec3 look = p.getViewVector(1.0F);
        Vec3 to = pos.subtract(p.getEyePosition()).normalize();
        return look.dot(to) >= Math.cos(Math.toRadians(coneDegrees / 2.0));
    }

    public static double horizontalDistance(Mob mob, Vec3 pos) {
        return Math.hypot(mob.getX() - pos.x, mob.getZ() - pos.z);
    }
}
