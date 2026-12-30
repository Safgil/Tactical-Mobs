package dev.tacticalmobs.util;

import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Командный прокоп: у каждой цели есть несколько мест копателей (слотов), каждый копатель ведёт свой ход.
 * Слот 0 копает напрямую, 1 и 2 идут боковыми коридорами, 3 обходит сзади. Лишние мобы идут следом за ближайшим копателем.
 * Заявка живёт 3 секунды и продлевается, пока моб копает.
 */
public final class DigClaims {
    private DigClaims() {}

    public static final int MAX_SLOTS = 4;

    private record Claim(UUID mob, long until, boolean sapper) {}

    private static final class Group {
        final Claim[] slots = new Claim[MAX_SLOTS];
        Direction base;      // с какой стороны от цели пришёл первый копатель
        long siegeUntil;     // цель в осаде: другие ходы можно докапывать, даже если один уже пробит
    }

    private static final Map<UUID, Group> GROUPS = new HashMap<>();
    private static long lastPruneTick = Long.MIN_VALUE;

    /** Номер слота (занят или уже был занят этим мобом) или -1, если свободных нет. */
    public static int tryClaim(ServerLevel level, UUID target, Mob mob, int max, Direction from, boolean sapper) {
        long now = level.getGameTime();
        if (lastPruneTick == Long.MIN_VALUE || now - lastPruneTick >= 200) {
            prune(now);
            lastPruneTick = now;
        }
        Group g = GROUPS.computeIfAbsent(target, k -> new Group());
        for (int i = 0; i < MAX_SLOTS; i++) { // свой ход моб сохраняет, даже если мобов вокруг стало меньше
            Claim c = g.slots[i];
            if (c != null && c.mob().equals(mob.getUUID())) {
                g.slots[i] = new Claim(mob.getUUID(), now + 60, sapper);
                g.siegeUntil = now + 600;
                return i;
            }
        }
        if (g.base == null || g.siegeUntil <= now) g.base = from;
        int n = Math.max(1, Math.min(MAX_SLOTS, max));
        int slot = -1;
        for (int i = 0; i < n; i++) {
            Claim c = g.slots[i];
            if (slot < 0 && !alive(level, c)) slot = i;
        }
        for (int i = 0; sapper && slot < 0 && i < n; i++) { // сапёр вытесняет копателя без кирки
            if (!g.slots[i].sapper()) slot = i;
        }
        if (slot >= 0) {
            g.slots[slot] = new Claim(mob.getUUID(), now + 60, sapper);
            g.siegeUntil = now + 600;
        }
        return slot;
    }

    private static boolean alive(ServerLevel level, Claim c) {
        if (c == null || c.until() <= level.getGameTime()) return false;
        Entity e = level.getEntity(c.mob());
        return e != null && e.isAlive();
    }

    /** С какой стороны от цели пришёл первый копатель: от неё отсчитываются боковые ходы. */
    public static Direction base(UUID target) {
        Group g = GROUPS.get(target);
        return g == null ? null : g.base;
    }

    public static boolean underSiege(ServerLevel level, UUID target) {
        Group g = GROUPS.get(target);
        return g != null && g.siegeUntil > level.getGameTime();
    }

    /** Ближайший к мобу живой копатель этой цели или null. */
    public static Entity leader(ServerLevel level, UUID target, Entity near) {
        Group g = GROUPS.get(target);
        if (g == null) return null;
        Entity best = null;
        for (Claim c : g.slots) {
            if (!alive(level, c)) continue;
            Entity e = level.getEntity(c.mob());
            if (e != near && (best == null || e.distanceToSqr(near) < best.distanceToSqr(near))) best = e;
        }
        return best;
    }

    public static boolean isDigging(ServerLevel level, UUID target, Entity mob) {
        Group g = GROUPS.get(target);
        return g != null && Arrays.stream(g.slots)
                .anyMatch(c -> alive(level, c) && c.mob().equals(mob.getUUID()));
    }

    public static void release(UUID target, UUID mob) {
        Group g = GROUPS.get(target);
        if (g == null) return;
        for (int i = 0; i < MAX_SLOTS; i++) {
            if (g.slots[i] != null && g.slots[i].mob().equals(mob)) g.slots[i] = null;
        }
        if (empty(g) && g.siegeUntil <= 0) GROUPS.remove(target);
    }

    private static boolean empty(Group g) {
        for (Claim c : g.slots) if (c != null) return false;
        return true;
    }

    private static void prune(long now) {
        GROUPS.entrySet().removeIf(entry -> {
            Group g = entry.getValue();
            for (int i = 0; i < MAX_SLOTS; i++) {
                Claim c = g.slots[i];
                if (c != null && c.until() <= now) g.slots[i] = null; // смерть моба проверяет tryClaim
            }
            return empty(g) && g.siegeUntil <= now;
        });
    }

    public static void clear() {
        GROUPS.clear();
        lastPruneTick = Long.MIN_VALUE;
    }
}
