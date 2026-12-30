package dev.tacticalmobs.util;

import dev.tacticalmobs.util.Lang;
import dev.tacticalmobs.TacticalMobs;
import dev.tacticalmobs.ai.MobBrain;
import dev.tacticalmobs.ai.Aggression;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.content.Nights;
import net.minecraft.tags.ItemTags;
import dev.tacticalmobs.event.BloodMoon;
import dev.tacticalmobs.noise.NoiseManager;
import dev.tacticalmobs.util.VisionUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

import java.util.UUID;

/**
 * Откуда копатель знает, куда копать (MobBrain.State.digGoal).
 * <ul>
 *   <li>Кровавая и кошмарная ночь: знает, где игрок, без видимости и слуха (bloodMoon.digSenseRadius).</li>
 *   <li>Обычное время: пока игрок остаётся целью или пока моб его слышит, потом помнит точку dig.memoryTicks.</li>
 *   <li>Креатив, спектатор, смерть, другое измерение: всё забывается.</li>
 * </ul>
 */
public final class DigSense {
    private DigSense() {}

    private static final int SOUND_PRIORITY_TICKS = 200;

    /** true, если этот моб сейчас чует игроков сквозь землю. */
    public static boolean omniscient(Mob mob) {
        // «Подкоп»: сапёры с киркой идут прямо к игроку
        if (Nights.active() == Nights.Kind.UNDERMINE && mob.getMainHandItem().is(ItemTags.PICKAXES)) {
            return mob.level() instanceof ServerLevel l && l == l.getServer().overworld();
        }
        if (!TacticalConfig.get().bloodMoon.diggersSensePlayers || !BloodMoon.active()) return false;
        return mob.level() instanceof ServerLevel level && level == level.getServer().overworld();
    }

    /** Игроков в креативе и спектаторе мобы не преследуют. */
    public static boolean untouchable(Player p) {
        return p.isSpectator() || p.isCreative();
    }

    /** Живая цель, за которой можно идти (игроки в креативе и спектаторе не в счёт), или null. */
    public static LivingEntity knownTarget(Mob mob) {
        LivingEntity t = mob.getTarget();
        if (t == null || !t.isAlive()) return null;
        return t instanceof Player p && untouchable(p) ? null : t;
    }

    /** Игрок по UUID в этом измерении, которого ещё можно преследовать, или null. */
    public static Player prey(ServerLevel level, UUID id) {
        if (id == null) return null;
        for (Player p : level.players()) {
            if (p.getUUID().equals(id)) return p.isAlive() && !untouchable(p) ? p : null;
        }
        return null;
    }

    /** Вызывается из BrainTickGoal раз в полсекунды. */
    public static void update(Mob mob, ServerLevel level) {
        var cfg = TacticalConfig.get();
        MobBrain.State st = MobBrain.of(mob);

        if (mob.getTarget() instanceof Player p && untouchable(p)) {
            mob.setTarget(null);
            forget(st);
        }
        if (st.digPrey != null && prey(level, st.digPrey) == null) forget(st);

        // Дошли до закреплённой точки: она отработана, снова можно искать игрока.
        if (st.digPinned && st.digGoal != null && mob.blockPosition().distSqr(st.digGoal) <= 2) {
            st.digPinned = false;
            st.digByEar = false;
            st.digEventPinned = false;
            st.digGoal = null;
        }

        boolean omni = omniscient(mob);
        long now = level.getGameTime();
        if (st.digEventPinned && !BloodMoon.nightmare()) {
            // Кошмар закончился: цель остаётся закреплённой, пока мобы не дойдут до последней точки.
            st.digEventPinned = false;
            st.digPinned = st.digGoal != null;
            st.digOmniscient = false;
            if (st.digPinned) st.digGoalUntil = Long.MAX_VALUE;
        }
        if (!omni && st.digOmniscient) { // ночь закончилась: сохраняем последнюю известную точку
            st.digOmniscient = false;
            st.digPinned = st.digGoal != null;
            if (st.digPinned) st.digGoalUntil = Long.MAX_VALUE;
        }
        if (!cfg.features.digToTarget || !Matchers.isDigger(mob)) return;

        long until = BloodMoon.nightmare() ? Long.MAX_VALUE : now + memoryDuration(mob);

        if (knownTarget(mob) instanceof Player p
                && VisionUtil.canSee(level, mob.getEyePosition(), p.getEyePosition())) {
            remember(st, p.blockPosition(), p.getUUID(), until, omni);
            pinDuringNightmare(st);
            return;
        }
        // Сначала обрабатываем новый шум. В v33/v35 ветка omni завершалась return,
        // поэтому во время кровавой и кошмарной луны слух вообще не проверялся.
        // Новый звук имеет приоритет над старой точкой и обновляет её координаты.
        NoiseManager.Noise n = NoiseManager.loudestPlayerNoise(mob, st.digNoiseStamp);
        Player source = n == null ? null : noiseSource(level, n.source());
        if (source != null) {
            st.digNoiseStamp = n.createdAt();
            BlockPos pos = BlockPos.containing(n.pos());
            // Шум установки блока идёт из самого блока: путь «до него» считался бы по клетке сверху,
            // поэтому в таком случае берём клетку, где стоит сам игрок.
            if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) pos = source.blockPosition();
            if (cfg.dig.debug && !pos.equals(st.digGoal)) {
                TacticalMobs.LOGGER.info(Lang.t("[dig] %s %s: услышал игрока, точка %s", mob.getName().getString(), mob.blockPosition().toShortString(), pos.toShortString()));
            }
            UUID preyId = untouchable(source) ? null : n.source();
            remember(st, pos, preyId, until, false);
            st.digByEar = true;
            // Звуковая цель закреплена до прибытия. Она не исчезает после истечения
            // короткой записи шума и не перезаписывается всеведением в следующем обновлении.
            st.digPinned = true;
            st.digGoalUntil = Long.MAX_VALUE;
            pinDuringNightmare(st);
            return;
        }

        // Если звук уже был услышан, продолжаем прокапываться к его последней точке.
        // Всеведение остаётся запасным способом поиска, но не должно перетирать цель слуха.
        if (st.digByEar && st.digPinned && st.digGoal != null && st.digGoalUntil > now
                // в кровавую ночь звук важнее чутья только SOUND_PRIORITY_TICKS
                && (!omni || now - st.digNoiseStamp < SOUND_PRIORITY_TICKS)) return;

        if (omni) {
            double r = cfg.bloodMoon.digSenseRadius;
            Player best = null;
            double bestD = r * r;
            for (Player p : level.players()) {
                if (!p.isAlive() || untouchable(p)) continue;
                double d = mob.distanceToSqr(p);
                if (d <= bestD) {
                    best = p;
                    bestD = d;
                }
            }
            if (best != null) { remember(st, best.blockPosition(), best.getUUID(), until, true); pinDuringNightmare(st); }
            return;
        }
    }

    /** Источник шума может быть в спектаторе: он не является добычей, но его шум можно расследовать. */
    private static Player noiseSource(ServerLevel level, UUID id) {
        if (id == null) return null;
        for (Player p : level.players()) {
            if (p.getUUID().equals(id)) return p.isAlive() ? p : null;
        }
        return null;
    }

    private static long memoryDuration(Mob mob) {
        var cfg = TacticalConfig.get();
        int level = cfg.features.aggression ? Aggression.level(mob) : Aggression.maxLevel();
        double multiplier = 1.0 + Math.max(0, level) * 0.35;
        if (BloodMoon.active()) multiplier *= BloodMoon.nightmare() ? 3.0 : 2.0;
        return Math.max(1L, Math.min(72000L, Math.round(cfg.dig.memoryTicks * multiplier)));
    }

    private static void pinDuringNightmare(MobBrain.State st) {
        if (!BloodMoon.nightmare() || st.digGoal == null) return;
        st.digPinned = true;
        st.digEventPinned = true;
        st.digGoalUntil = Long.MAX_VALUE;
    }

    private static void remember(MobBrain.State st, BlockPos pos, UUID prey, long until, boolean omni) {
        st.digGoal = pos;
        st.digGoalUntil = until;
        st.digPrey = prey;
        st.digOmniscient = omni;
        st.digByEar = false;
        st.digPinned = false;
        st.digEventPinned = false;
    }

    private static void forget(MobBrain.State st) {
        st.digGoal = null;
        st.digPrey = null;
        st.digOmniscient = false;
        st.digByEar = false;
        st.digPinned = false;
        st.digEventPinned = false;
        st.hadTarget = false;
        st.lastTargetPos = null;
        st.investigatePos = null;
    }
}
