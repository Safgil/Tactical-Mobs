package dev.tacticalmobs.mixin;

import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.util.BlockRestore;
import dev.tacticalmobs.util.Griefing;
import dev.tacticalmobs.util.Matchers;
import dev.tacticalmobs.util.MobUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Дальнобойные мобы (скелеты, разбойники, утопленники с трезубцем) стреляют по игроку сквозь стекло:
 * благодаря SensingMixin цель не теряется, а эта вставка разбивает стекло в месте попадания
 * (со звуком и частицами), открывая прострел.
 */
@Mixin(Projectile.class)
public abstract class ProjectileMixin {
    @Inject(method = "onHit", at = @At("HEAD"), cancellable = true)
    private void tacticalmobs$shatterGlass(HitResult hit, CallbackInfo ci) {
        Projectile self = (Projectile) (Object) this;
        if (!(self.level() instanceof ServerLevel level)) return;
        if (MobUtil.isType(self, "minecraft:snowball") && self.getOwner() instanceof ServerPlayer player) {
            dev.tacticalmobs.content.Gadgets.decoy(level, player, hit.getLocation());
            return;
        }
        // хрустальный страж отбивает снаряды обратно
        if (hit instanceof EntityHitResult entityHit && entityHit.getEntity() instanceof Mob struck
                && dev.tacticalmobs.content.Roles.is(struck, dev.tacticalmobs.content.Roles.Role.GUARDIAN)) {
            self.setDeltaMovement(self.getDeltaMovement().scale(-1.0));
            ci.cancel();
            return;
        }
        if (hit.getType() != HitResult.Type.BLOCK) return;
        if (self.getOwner() instanceof ServerPlayer shooter && dev.tacticalmobs.content.Crafts100.ghostArrow(
                level, shooter, self.getWeaponItem(), hit.getLocation(), self.getDeltaMovement())) {
            self.discard();
            ci.cancel();
            return;
        }
        if (!TacticalConfig.get().features.shootGlass) return;
        if (!MobUtil.isType(self, "minecraft:arrow", "minecraft:spectral_arrow", "minecraft:trident")) return;
        if (!(self.getOwner() instanceof Mob owner) || !(owner instanceof Enemy)) return;

        BlockPos pos = ((BlockHitResult) hit).getBlockPos();
        BlockState state = level.getBlockState(pos);
        if (!Matchers.PROJECTILE_BREAKABLE.matches(state) || !Griefing.allowed(level)) return;

        if (!BlockRestore.record(level, pos, state)) {
            dev.tacticalmobs.util.MineUtil.dropWithChance(level, pos,
                    net.minecraft.world.level.block.Block.getDrops(state, level, pos, level.getBlockEntity(pos)));
        }

        level.destroyBlock(pos, false, self); // звук и частицы разбитого стекла
        self.discard();
        ci.cancel();
    }
}
