package dev.tacticalmobs.ai.goals;

import dev.tacticalmobs.ai.MobBrain;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.content.Store;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import dev.tacticalmobs.util.Griefing;
import dev.tacticalmobs.util.MobUtil;
import dev.tacticalmobs.util.Matchers;
import dev.tacticalmobs.util.Scheduler;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;

import java.util.EnumSet;

/**
 * Комбо пауков: если рядом есть союзник-«добивающий» (зомби/крипер), паук кидает паутину
 * под ноги игроку с большим кулдауном. Паутина через некоторое время исчезает.
 */
public class WebTrapGoal extends Goal {
    private final PathfinderMob mob;
    private Player player;

    public WebTrapGoal(PathfinderMob mob) {
        this.mob = mob;
        this.setFlags(EnumSet.noneOf(Goal.Flag.class));
    }

    /** Убирает паутину, оставшуюся после аварийного завершения сервера. Вызывать после Store.register(). */
    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            for (String key : Store.keys("web.")) {
                int cut = key.lastIndexOf('|');
                BlockPos pos = Store.parsePos(key.substring(cut + 1));
                for (ServerLevel level : server.getAllLevels()) {
                    if (pos != null && key.equals("web." + level.dimension() + key.substring(cut))
                            && level.getBlockState(pos).is(Blocks.COBWEB)) level.removeBlock(pos, false);
                }
                Store.remove(key);
            }
        });
    }

    @Override
    public boolean canUse() {
        var t = TacticalConfig.get();
        if (!t.features.spiderWebCombo || !Griefing.allowed(MobUtil.level(mob))) return false;
        if (!(mob.getTarget() instanceof Player p) || !p.isAlive()) return false;
        MobBrain.State st = MobBrain.of(mob);
        ServerLevel level = MobUtil.level(mob);
        if (level.getGameTime() < st.nextWebTime) return false;
        if (mob.distanceToSqr(p) > t.tactics.webMaxDistance * t.tactics.webMaxDistance) return false;
        if (!p.onGround()) return false;

        // есть ли рядом тот, кто воспользуется замедлением?
        boolean ally = !level.getEntitiesOfClass(Mob.class, mob.getBoundingBox().inflate(16),
                m -> m != mob && m.isAlive() && Matchers.isWebAlly(m)).isEmpty();
        if (!ally) return false;
        player = p;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return false; // одноразовое действие
    }

    @Override
    public void start() {
        ServerLevel level = MobUtil.level(mob);
        BlockPos pos = player.blockPosition();
        MobBrain.of(mob).nextWebTime = level.getGameTime() + TacticalConfig.get().tactics.webCooldownTicks;
        if (!level.getBlockState(pos).isAir()) return;
        level.setBlock(pos, Blocks.COBWEB.defaultBlockState(), 3);
        String key = "web." + level.dimension() + "|" + Store.pos(pos);
        Store.set(key, 1);
        Scheduler.runLater(level, TacticalConfig.get().tactics.webDespawnTicks, () -> {
            if (level.getBlockState(pos).is(Blocks.COBWEB)) level.removeBlock(pos, false);
            Store.remove(key);
        });
    }
}
