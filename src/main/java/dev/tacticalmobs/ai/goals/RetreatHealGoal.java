package dev.tacticalmobs.ai.goals;

import dev.tacticalmobs.ai.MobBrain;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.util.CoverFinder;
import dev.tacticalmobs.util.MobUtil;
import dev.tacticalmobs.util.VisionUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * Тактическое отступление: при здоровье ниже порога моб убегает (со спринтом),
 * прячется за укрытием и ест еду / пьёт зелье лечения, если они есть в руках или инвентаре.
 */
public class RetreatHealGoal extends Goal {
    private final PathfinderMob mob;
    private LivingEntity threat;
    private int ticks;
    private long cooldownUntil;
    private boolean healing;
    private FoodProperties pendingFood;

    public RetreatHealGoal(PathfinderMob mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE));
    }

    private float hpFraction() {
        return mob.getHealth() / mob.getMaxHealth();
    }

    @Override
    public boolean canUse() {
        if (!TacticalConfig.get().features.retreatAndHeal) return false;
        if (mob.level().getGameTime() < cooldownUntil) return false;
        if (hpFraction() >= TacticalConfig.get().tactics.retreatHealthFraction) return false;
        LivingEntity t = mob.getTarget() != null ? mob.getTarget() : mob.getLastHurtByMob();
        if (t == null || !t.isAlive() || mob.distanceToSqr(t) > 24 * 24) return false;
        threat = t;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return threat != null && threat.isAlive() && ticks < 260 && hpFraction() < 0.6F;
    }

    @Override
    public void start() {
        ticks = 0;
        healing = false;
        pendingFood = null;
        flee();
    }

    @Override
    public void tick() {
        ticks++;
        ServerLevel level = MobUtil.level(mob);
        if (!healing) {
            MobBrain.of(mob).forceSprintUntil = level.getGameTime() + 5; // убегаем рывками
            boolean hidden = !VisionUtil.canSee(level, threat.getEyePosition(), mob.getEyePosition());
            if (hidden || mob.distanceToSqr(threat) > 100) tryStartHeal();
            if (!healing && mob.getNavigation().isDone() && ticks % 20 == 0) flee();
        } else if (!mob.isUsingItem()) {
            // доели/допили
            if (pendingFood != null) mob.heal(pendingFood.nutrition());
            pendingFood = null;
            healing = false;
        }
    }

    @Override
    public void stop() {
        cooldownUntil = mob.level().getGameTime() + 400;
        healing = false;
        pendingFood = null;
        threat = null;
    }

    private void flee() {
        BlockPos cover = CoverFinder.find(mob, threat, TacticalConfig.get().tactics.coverSearchRadius + 4);
        if (cover != null) {
            mob.getNavigation().moveTo(cover.getX() + 0.5, cover.getY(), cover.getZ() + 0.5, 1.25);
            return;
        }
        Vec3 away = DefaultRandomPos.getPosAway(mob, 16, 7, threat.position());
        if (away != null) mob.getNavigation().moveTo(away.x, away.y, away.z, 1.25);
    }

    private void tryStartHeal() {
        InteractionHand hand = prepareHealItem();
        if (hand == null) return; // лечиться нечем, продолжаем прятаться
        ItemStack stack = mob.getItemInHand(hand);
        pendingFood = stack.get(DataComponents.FOOD);
        mob.getNavigation().stop();
        mob.startUsingItem(hand);
        healing = true;
    }

    /** Находит лечащий предмет в руках моба. */
    private InteractionHand prepareHealItem() {
        for (InteractionHand h : InteractionHand.values()) {
            if (isHealing(mob.getItemInHand(h))) return h;
        }
        return null;
    }

    private static boolean isHealing(ItemStack s) {
        if (s.isEmpty()) return false;
        if (s.get(DataComponents.FOOD) != null) return true;
        PotionContents pc = s.get(DataComponents.POTION_CONTENTS);
        if (pc != null) {
            for (MobEffectInstance e : pc.getAllEffects()) {
                var eff = e.getEffect().value();
                if (eff == MobEffects.INSTANT_HEALTH.value() || eff == MobEffects.REGENERATION.value()) return true;
            }
        }
        return false;
    }
}
