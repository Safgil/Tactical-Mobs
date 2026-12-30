package dev.tacticalmobs.ai.goals;

import dev.tacticalmobs.ai.MobBrain;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.util.CoverFinder;
import dev.tacticalmobs.util.MobUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * Если игрок целится из лука/арбалета в моба, тот либо прячется за ближайшим укрытием,
 * либо двигается зигзагом. Со щитом в левой руке поднимает щит.
 */
public class StrafeFromAimGoal extends Goal {
    private final PathfinderMob mob;
    private Player player;
    private int ticks;
    private int zigzagSign = 1;
    private boolean hasCover;

    public StrafeFromAimGoal(PathfinderMob mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE));
    }

    private boolean isAimedAtMe(Player p) {
        ItemStack u = p.getUseItem();
        if (!p.isUsingItem() || !(u.is(Items.BOW) || u.is(Items.CROSSBOW))) return false;
        Vec3 look = p.getViewVector(1.0F);
        Vec3 to = mob.getEyePosition().subtract(p.getEyePosition()).normalize();
        return look.dot(to) > 0.93;
    }

    @Override
    public boolean canUse() {
        if (!TacticalConfig.get().features.coverFromArrows) return false;
        if (!(mob.getTarget() instanceof Player p) || !p.isAlive()) return false;
        MobBrain.State st = MobBrain.of(mob);
        if (mob.level().getGameTime() < st.nextAimCoverTime) return false;
        double d2 = mob.distanceToSqr(p);
        if (d2 < 36 || d2 > 40 * 40) return false;
        if (!isAimedAtMe(p)) return false;
        player = p;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return player != null && player.isAlive() && ticks < 40 && isAimedAtMe(player);
    }

    @Override
    public void start() {
        ticks = 0;
        BlockPos cover = CoverFinder.find(mob, player, TacticalConfig.get().tactics.coverSearchRadius);
        hasCover = cover != null;
        if (hasCover) {
            mob.getNavigation().moveTo(cover.getX() + 0.5, cover.getY(), cover.getZ() + 0.5, 1.2);
        }
        if (mob.getOffhandItem().is(Items.SHIELD)) mob.startUsingItem(InteractionHand.OFF_HAND);
    }

    @Override
    public void tick() {
        ticks++;
        if (hasCover) return;
        // зигзаг: каждые 8 тиков меняем сторону
        if (ticks % 8 == 1) {
            zigzagSign = -zigzagSign;
            Vec3 toTarget = player.position().subtract(mob.position());
            Vec3 forward = new Vec3(toTarget.x, 0, toTarget.z).normalize();
            Vec3 side = new Vec3(-forward.z, 0, forward.x).scale(3.0 * zigzagSign);
            Vec3 dest = mob.position().add(side).add(forward);
            mob.getNavigation().moveTo(dest.x, dest.y, dest.z, 1.2);
        }
    }

    @Override
    public void stop() {
        MobBrain.of(mob).nextAimCoverTime = mob.level().getGameTime() + 100;
        if (mob.isUsingItem() && mob.getUsedItemHand() == InteractionHand.OFF_HAND
                && mob.getOffhandItem().is(Items.SHIELD)) {
            mob.stopUsingItem();
        }
        player = null;
    }
}
