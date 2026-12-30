package dev.tacticalmobs.mixin;

import dev.tacticalmobs.config.TacticalConfig;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.monster.Enemy;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Игнорирование дружественного огня: если моба ранил другой враждебный моб
 * (например, стрела скелета), он не переключает цель и продолжает атаковать игрока.
 */
@Mixin(HurtByTargetGoal.class)
public abstract class HurtByTargetGoalMixin extends TargetGoal {
    protected HurtByTargetGoalMixin(Mob mob, boolean mustSee) {
        super(mob, mustSee);
    }

    @Inject(method = "canUse", at = @At("HEAD"), cancellable = true)
    private void tacticalmobs$ignoreFriendlyFire(CallbackInfoReturnable<Boolean> cir) {
        if (!TacticalConfig.get().features.ignoreFriendlyFire) return;
        if (!(this.mob instanceof Enemy)) return; // волки, големы и прочие дают сдачи как в ванили
        LivingEntity attacker = this.mob.getLastHurtByMob();
        if (attacker instanceof Enemy) {
            cir.setReturnValue(false);
        }
    }
}
