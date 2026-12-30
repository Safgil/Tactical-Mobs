package dev.tacticalmobs.ai.goals;

import dev.tacticalmobs.ai.MobBrain;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.event.HardMechanics;
import dev.tacticalmobs.content.Roles;
import dev.tacticalmobs.event.BloodMoon;
import dev.tacticalmobs.util.CoverFinder;
import dev.tacticalmobs.util.MobUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;

/**
 * Разозлённый эндермен (а в кровавую и кошмарную луну любой) переносит дальнего враждебного моба к игроку.
 * Сам эндермен продолжает драться: цель не занимает движение и взгляд.
 */
public class EndermanSummonGoal extends Goal {
    private final PathfinderMob mob;
    private ServerPlayer player;
    private Mob chosen;
    private long readyAt;
    private boolean done;
    private int scan;

    public EndermanSummonGoal(PathfinderMob mob) {
        this.mob = mob;
    }

    @Override
    public boolean canUse() {
        var cfg = TacticalConfig.get().enderman;
        if (!cfg.summonMobs || --scan > 0) return false;
        scan = 10;
        ServerLevel level = MobUtil.level(mob);
        if (level.getGameTime() < MobBrain.of(mob).nextSummonTime) return false;

        ServerPlayer target = mob.getTarget() instanceof ServerPlayer sp ? sp : null;
        if (target == null && BloodMoon.active()) {
            Player near = level.getNearestPlayer(mob, cfg.obstructionSearchRadius);
            if (near instanceof ServerPlayer sp) target = sp;
        }
        if (target == null || !valid(target)) return false;

        chosen = pick(level, target);
        if (chosen == null) return false;
        player = target;
        return true;
    }

    private boolean valid(ServerPlayer p) {
        double r = TacticalConfig.get().enderman.obstructionSearchRadius;
        return p.isAlive() && !p.isSpectator() && !p.isCreative() && p.level() == mob.level()
                && mob.distanceToSqr(p) <= r * r;
    }

    /** Дальний враг по списку teleportPriority, иначе любой ближайший из дальних. */
    private Mob pick(ServerLevel level, ServerPlayer p) {
        var cfg = TacticalConfig.get().enderman;
        double min = cfg.summonMinDistance * cfg.summonMinDistance;
        var far = level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(cfg.searchRadius),
                m -> m != mob && m.isAlive() && m instanceof Enemy && !MobUtil.isType(m, "minecraft:enderman")
                        && !Roles.is(m, Roles.Role.BOSS) && !Roles.is(m, Roles.Role.COURIER) && !m.isPassenger()
                        && m.distanceToSqr(p) > min);
        if (cfg.juggernautFirst) {
            for (Mob m : far) {
                if (HardMechanics.isJuggernaut(m)) return m;
            }
        }
        for (String id : cfg.teleportPriority) {
            for (Mob m : far) {
                if (MobUtil.isType(m, id)) return m;
            }
        }
        return cfg.fallbackToAnyHostile && !far.isEmpty() ? far.get(0) : null;
    }

    @Override
    public boolean canContinueToUse() {
        return !done && player != null && valid(player) && chosen != null && chosen.isAlive();
    }

    @Override
    public void start() {
        done = false;
        readyAt = mob.level().getGameTime() + TacticalConfig.get().enderman.windupTicks;
        // предупреждение: звук и частицы у игрока, есть время отбежать или убить эндермена
        MobUtil.level(mob).playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ENDERMAN_STARE, SoundSource.HOSTILE, 1.0F, 1.0F);
    }

    @Override
    public void tick() {
        ServerLevel level = MobUtil.level(mob);
        level.sendParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 1.0, player.getZ(),
                8, 1.5, 0.8, 1.5, 0.3);
        if (level.getGameTime() < readyAt) return;
        done = true;
        for (int i = 0; i < 40; i++) {
            double angle = mob.getRandom().nextDouble() * Math.PI * 2.0;
            double distance = 3.0 + mob.getRandom().nextDouble() * 3.0;
            BlockPos spot = CoverFinder.groundNear(level, player.getX() + Math.cos(angle) * distance,
                    player.getY(), player.getZ() + Math.sin(angle) * distance);
            if (spot == null || !level.hasChunkAt(spot)) continue;
            if (!chosen.randomTeleport(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, true)) continue;
            chosen.setTarget(player);
            level.playSound(null, chosen.getX(), chosen.getY(), chosen.getZ(),
                    SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.0F, 1.0F);
            break;
        }
    }

    @Override
    public void stop() {
        long cooldown = done ? TacticalConfig.get().enderman.cooldownTicks : 60;
        MobBrain.of(mob).nextSummonTime = mob.level().getGameTime() + cooldown;
        player = null;
        chosen = null;
    }
}
