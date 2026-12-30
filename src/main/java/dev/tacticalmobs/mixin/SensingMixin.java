package dev.tacticalmobs.mixin;

import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.util.VisionUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.sensing.Sensing;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.HashMap;
import java.util.Map;

/**
 * Зрение сквозь прозрачные блоки. Сначала отрабатывает ванильная проверка;
 * только если она сказала «не вижу», мы пробуем свою трассировку, которая считает
 * стекло, панели, решётки, листву и открытые люки прозрачными.
 * Этим же методом пользуются цели выбора врага и стрельба скелетов, поэтому моб не теряет агро.
 */
@Mixin(Sensing.class)
public abstract class SensingMixin {
    @Shadow
    @Final
    private Mob mob;

    /** id цели -> (тик проверки << 1 | видно ли). */
    @Unique
    private final Map<Integer, Long> tacticalmobs$cache = new HashMap<>();

    @Inject(method = "hasLineOfSight", at = @At("RETURN"), cancellable = true)
    private void tacticalmobs$seeThrough(Entity target, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) return;
        var cfg = TacticalConfig.get();
        if (!cfg.features.seeThroughGlass || !(this.mob instanceof Enemy)) return;
        if (this.mob.level() != target.level()) return;
        double max = cfg.vision.maxSeeDistance;
        if (this.mob.distanceToSqr(target) > max * max) return;

        long now = this.mob.level().getGameTime();
        Long cached = this.tacticalmobs$cache.get(target.getId());
        if (cached != null && now - (cached >> 1) < 4) {
            if ((cached & 1L) != 0L) cir.setReturnValue(true);
            return;
        }

        Vec3 from = this.mob.getEyePosition();
        Vec3 chest = new Vec3(target.getX(), target.getY(0.5), target.getZ());
        if (VisionUtil.canSee(this.mob.level(), from, target.getEyePosition())
                || VisionUtil.canSee(this.mob.level(), from, chest)) {
            cir.setReturnValue(true);
        }
        if (this.tacticalmobs$cache.size() > 32) this.tacticalmobs$cache.clear();
        this.tacticalmobs$cache.put(target.getId(), now << 1 | (cir.getReturnValueZ() ? 1L : 0L));
    }
}
