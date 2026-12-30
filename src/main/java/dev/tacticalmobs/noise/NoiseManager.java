package dev.tacticalmobs.noise;

import dev.tacticalmobs.config.TacticalConfig;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Виртуальные «источники шума». Любой слушатель (блоки, шаги, голос) вызывает emit(),
 * а мобы через loudestFor() узнают, что именно они слышат.
 */
public final class NoiseManager {
    /** source: игрок, который нашумел, или null, если шум не от игрока. */
    public record Noise(Vec3 pos, float radius, long createdAt, long expiresAt, UUID source) {}

    private static final Map<ResourceKey<Level>, List<Noise>> NOISES = new HashMap<>();
    private static final int MAX_PER_LEVEL = 256;
    private static double hearingScale = 1.0;

    /** Особые ночи меняют слух мобов. */
    public static void hearingScale(double scale) {
        hearingScale = scale;
    }

    private NoiseManager() {}

    public static void emit(ServerLevel level, Vec3 pos, double radius) {
        emit(level, pos, radius, null);
    }

    public static void emit(ServerLevel level, Vec3 pos, double radius, UUID source) {
        var cfg = TacticalConfig.get();
        if (!cfg.features.soundTracking || radius <= 0.5) return;
        List<Noise> list = NOISES.computeIfAbsent(level.dimension(), k -> new ArrayList<>());
        long now = level.getGameTime();
        list.removeIf(n -> n.expiresAt() < now);
        if (list.size() >= MAX_PER_LEVEL) list.remove(0);
        list.add(new Noise(pos, (float) radius, now, now + cfg.sound.noiseLifetimeTicks, source));
    }

    /** Самый «слышимый» для моба шум, созданный строго после ignoreBefore. */
    public static Noise loudestFor(Mob mob, long ignoreBefore) {
        return loudest(mob, ignoreBefore, false);
    }

    /** То же, но только среди шумов, которые создали игроки. */
    public static Noise loudestPlayerNoise(Mob mob, long ignoreBefore) {
        return loudest(mob, ignoreBefore, true);
    }

    private static Noise loudest(Mob mob, long ignoreBefore, boolean playersOnly) {
        List<Noise> list = NOISES.get(mob.level().dimension());
        if (list == null || list.isEmpty()) return null;
        long now = mob.level().getGameTime();
        double mult = TacticalConfig.get().sound.hearingMultiplier * hearingScale;
        Noise best = null;
        double bestScore = Double.MAX_VALUE;
        for (Noise n : list) {
            if (n.expiresAt() < now || n.createdAt() <= ignoreBefore) continue;
            if (playersOnly && n.source() == null) continue;
            double dist = mob.position().distanceTo(n.pos());
            double eff = n.radius() * mult;
            if (dist > eff || dist < 1.5) continue;
            double score = dist / eff; // чем ближе к источнику относительно радиуса, тем громче
            if (score < bestScore) {
                bestScore = score;
                best = n;
            }
        }
        return best;
    }

    /** Самый большой радиус, на который сейчас слышно этого игрока (с учётом слуха мобов); 0 — тихо. */
    public static double heardRadius(ServerLevel level, UUID source) {
        List<Noise> list = NOISES.get(level.dimension());
        if (list == null) return 0;
        long now = level.getGameTime();
        double max = 0;
        for (Noise n : list) {
            if (n.expiresAt() >= now && source.equals(n.source())) max = Math.max(max, n.radius());
        }
        return max * TacticalConfig.get().sound.hearingMultiplier * hearingScale;
    }

    public static void clear() {
        NOISES.clear();
    }
}
