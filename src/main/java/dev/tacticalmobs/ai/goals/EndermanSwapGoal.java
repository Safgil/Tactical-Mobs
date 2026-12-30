package dev.tacticalmobs.ai.goals;

import dev.tacticalmobs.ai.MobBrain;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.event.HardMechanics;
import dev.tacticalmobs.util.CoverFinder;
import dev.tacticalmobs.util.MobUtil;
import dev.tacticalmobs.util.VisionUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;

/**
 * Эндермен, к которому игрок САМ подошёл вплотную (а эндермен ещё не агрессивен),
 * на мгновение «замирает» и телепортирует игрока к ближайшему враждебному мобу.
 * Порядок выбора цели задаёт value-список cfg.enderman.teleportPriority (крипер первым).
 * Перед телепортом идёт короткая подготовка (частицы и звук), чтобы игрок успел отреагировать.
 */
public class EndermanSwapGoal extends Goal {
    private final PathfinderMob mob;
    private ServerPlayer player;
    private int windup;
    private int scan;
    private boolean done;
    private boolean hiddenPlayerMode;
    private Mob selectedHostile;
    private BlockPos endermanSpot;
    private BlockPos hostileSpot;

    public EndermanSwapGoal(PathfinderMob mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        var cfg = TacticalConfig.get().enderman;
        if (mob.getTarget() != null) return false;
        if (--scan > 0) return false;
        scan = 5;

        ServerLevel level = MobUtil.level(mob);
        if (level.getGameTime() < MobBrain.of(mob).nextSwapTime) return false;

        // Старый сценарий: игрок подошёл вплотную — эндермен телепортирует игрока к врагу.
        Player nearby = level.getNearestPlayer(mob, cfg.triggerDistance);
        if (nearby instanceof ServerPlayer sp && validPlayer(sp)
                && findDestination(level, sp) != null) {
            player = sp;
            hiddenPlayerMode = false;
            selectedHostile = null;
            return true;
        }

        // Новый сценарий: игрок за препятствием. Эндермен проверяет свободную точку
        // рядом с ним и выбирает моба по настроенному списку приоритетов.
        if (!cfg.teleportMobToHiddenPlayer) return false;
        Player hidden = level.getNearestPlayer(mob, cfg.obstructionSearchRadius);
        if (!(hidden instanceof ServerPlayer sp) || !validPlayer(sp)) return false;
        if (mob.distanceToSqr(sp) > cfg.obstructionSearchRadius * cfg.obstructionSearchRadius) return false;
        if (VisionUtil.canSee(level, mob.getEyePosition(), sp.getEyePosition())) return false;

        Mob hostile = findDestination(level, sp);
        if (hostile == null) return false;
        BlockPos endSpot = findArrivalSpot(level, sp, 3.0, 5.0);
        if (endSpot == null) return false;
        BlockPos hostileSpot = findArrivalSpot(level, sp, 2.0, 4.0);
        if (hostileSpot == null || hostileSpot.equals(endSpot)) return false;

        player = sp;
        selectedHostile = hostile;
        endermanSpot = endSpot;
        this.hostileSpot = hostileSpot;
        hiddenPlayerMode = true;
        return true;
    }

    private boolean validPlayer(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && !p.isCreative();
    }

    @Override
    public boolean canContinueToUse() {
        var cfg = TacticalConfig.get().enderman;
        if (done || player == null || !validPlayer(player) || mob.getTarget() != null) return false;
        if (hiddenPlayerMode) {
            return selectedHostile != null && selectedHostile.isAlive()
                    && mob.distanceToSqr(player) <= cfg.obstructionSearchRadius * cfg.obstructionSearchRadius * 1.5
                    && !VisionUtil.canSee(MobUtil.level(mob), mob.getEyePosition(), player.getEyePosition());
        }
        return mob.distanceToSqr(player) <= cfg.triggerDistance * cfg.triggerDistance * 4;
    }

    @Override
    public void start() {
        windup = 0;
        done = false;
        mob.getNavigation().stop();
        ServerLevel level = MobUtil.level(mob);
        level.playSound(null, mob.getX(), mob.getY(), mob.getZ(),
                SoundEvents.ENDERMAN_STARE, SoundSource.HOSTILE, 1.0F, 1.0F);
    }

    @Override
    public void tick() {
        ServerLevel level = MobUtil.level(mob);
        mob.getNavigation().stop();
        mob.getLookControl().setLookAt(player, 30.0F, 30.0F);
        windup++;
        if (windup % 2 == 0) {
            level.sendParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 1.0, player.getZ(),
                    8, 0.4, 0.8, 0.4, 0.3);
        }
        if (windup >= TacticalConfig.get().enderman.windupTicks) {
            swap(level);
            done = true;
        }
    }

    @Override
    public void stop() {
        long cooldown = done ? TacticalConfig.get().enderman.cooldownTicks : 60; // сорвалось: короткая пауза
        MobBrain.of(mob).nextSwapTime = mob.level().getGameTime() + cooldown;
        player = null;
        selectedHostile = null;
        endermanSpot = null;
        hostileSpot = null;
        hiddenPlayerMode = false;
    }

    // ------------------------------------------------------------------

    private void swap(ServerLevel level) {
        if (hiddenPlayerMode) {
            teleportHostileToHiddenPlayer(level);
            return;
        }
        Mob dest = findDestination(level, player);
        if (dest == null) return;
        BlockPos spot = findSpotNear(level, dest);
        if (spot == null) return;

        Vec3 from = player.position();
        level.sendParticles(ParticleTypes.PORTAL, from.x, from.y + 1.0, from.z, 40, 0.4, 0.8, 0.4, 0.5);
        level.playSound(null, from.x, from.y, from.z,
                SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.0F, 1.0F);

        if (player.randomTeleport(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, true)) {
            level.sendParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 1.0, player.getZ(),
                    40, 0.4, 0.8, 0.4, 0.5);
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.0F, 1.0F);
        }
    }

    /** Эндермен телепортируется к скрытому игроку и переносит выбранного врага рядом. */
    private void teleportHostileToHiddenPlayer(ServerLevel level) {
        if (player == null || selectedHostile == null || !selectedHostile.isAlive()
                || endermanSpot == null || hostileSpot == null) return;

        Vec3 origin = mob.position();
        level.sendParticles(ParticleTypes.PORTAL, origin.x, origin.y + 1.0, origin.z,
                24, 0.4, 0.8, 0.4, 0.3);
        level.playSound(null, origin.x, origin.y, origin.z,
                SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.0F, 0.9F);

        if (!mob.randomTeleport(endermanSpot.getX() + 0.5, endermanSpot.getY(),
                endermanSpot.getZ() + 0.5, true)) return;

        Vec3 hostileOrigin = selectedHostile.position();
        level.sendParticles(ParticleTypes.PORTAL, hostileOrigin.x, hostileOrigin.y + 1.0,
                hostileOrigin.z, 24, 0.4, 0.8, 0.4, 0.3);
        if (selectedHostile.randomTeleport(hostileSpot.getX() + 0.5, hostileSpot.getY(),
                hostileSpot.getZ() + 0.5, true)) {
            level.sendParticles(ParticleTypes.PORTAL, selectedHostile.getX(), selectedHostile.getY() + 1.0,
                    selectedHostile.getZ(), 36, 0.5, 0.8, 0.5, 0.4);
            level.playSound(null, selectedHostile.getX(), selectedHostile.getY(), selectedHostile.getZ(),
                    SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.0F, 1.0F);
            selectedHostile.setTarget(player);
        }
    }

    /** Ищет свободную точку около игрока, не подгружая новые чанки. */
    private BlockPos findArrivalSpot(ServerLevel level, ServerPlayer target, double minRadius, double maxRadius) {
        RandomSource random = mob.getRandom();
        for (int i = 0; i < 40; i++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double distance = minRadius + random.nextDouble() * (maxRadius - minRadius);
            BlockPos spot = CoverFinder.groundNear(level,
                    target.getX() + Math.cos(angle) * distance,
                    target.getY(),
                    target.getZ() + Math.sin(angle) * distance);
            if (spot == null || spot.distSqr(target.blockPosition()) < 4.0) continue;
            if (!level.hasChunkAt(spot) || !level.hasChunkAt(spot.above())) continue;
            return spot;
        }
        return null;
    }

    /** Цель телепорта: сначала по value-списку приоритета (сверху вниз), затем любой ближайший враг. */
    private Mob findDestination(ServerLevel level, ServerPlayer p) {
        var cfg = TacticalConfig.get().enderman;
        double r = cfg.searchRadius;
        List<Mob> hostiles = level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(r),
                m -> m != mob && m.isAlive() && m instanceof Enemy && !MobUtil.isType(m, "minecraft:enderman")
                        && m.distanceToSqr(p) <= r * r);
        if (hostiles.isEmpty()) return null;

        if (cfg.juggernautFirst) {
            Mob tank = nearestOfType(hostiles.stream().filter(HardMechanics::isJuggernaut).toList(), p, null);
            if (tank != null) return tank;
        }
        for (String id : cfg.teleportPriority) {
            Mob best = nearestOfType(hostiles, p, id);
            if (best != null) return best;
        }
        return cfg.fallbackToAnyHostile ? nearestOfType(hostiles, p, null) : null;
    }

    private static Mob nearestOfType(List<Mob> mobs, ServerPlayer p, String typeId) {
        Mob best = null;
        double bestD = Double.MAX_VALUE;
        for (Mob m : mobs) {
            if (typeId != null && !MobUtil.isType(m, typeId)) continue;
            double d = m.distanceToSqr(p);
            if (d < bestD) {
                best = m;
                bestD = d;
            }
        }
        return best;
    }

    /** Свободная точка в 2-3 блоках от моба, чтобы игрок не оказался внутри него. */
    private BlockPos findSpotNear(ServerLevel level, Mob dest) {
        RandomSource r = mob.getRandom();
        for (int i = 0; i < 24; i++) {
            double ang = r.nextDouble() * Math.PI * 2;
            double dist = 2.0 + r.nextDouble();
            BlockPos p = CoverFinder.groundNear(level,
                    dest.getX() + Math.cos(ang) * dist, dest.getY(), dest.getZ() + Math.sin(ang) * dist);
            if (p != null) return p;
        }
        return null;
    }
}
