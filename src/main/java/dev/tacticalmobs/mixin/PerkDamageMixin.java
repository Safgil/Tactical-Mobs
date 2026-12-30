package dev.tacticalmobs.mixin;

import dev.tacticalmobs.content.Artifacts;
import dev.tacticalmobs.content.Perks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Перк «Охотник на нечисть»: усиливает урон игрока по враждебным мобам, в том числе стрелами. */
@Mixin(LivingEntity.class)
public abstract class PerkDamageMixin {
    @ModifyVariable(method = "hurtServer", at = @At("HEAD"), argsOnly = true)
    private float tacticalmobs$perkDamage(float amount, ServerLevel level, DamageSource source) {
        LivingEntity self = (LivingEntity) (Object) this;
        float k = Perks.damageMultiplier(self, source.getEntity()) * Artifacts.damageMultiplier(self, source)
                * dev.tacticalmobs.content.Crafts100.damageMultiplier(self, source);
        // общий потолок бонусов мода к урону игрока: перки, комплекты и оружие перемножаются
        if (source.getEntity() instanceof ServerPlayer && !(self instanceof ServerPlayer)) k = Math.min(k, 2.5F);
        return amount * k;
    }
}
