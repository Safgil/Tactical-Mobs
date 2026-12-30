package dev.tacticalmobs.mixin;

import dev.tacticalmobs.content.Heart;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ServerExplosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Взрывы (крипер, подрывник, TNT) не разрушают заложенное сердце базы. */
@Mixin(ServerExplosion.class)
public abstract class ServerExplosionMixin {
    @Inject(method = "interactWithBlocks", at = @At("HEAD"))
    private void tacticalmobs$keepHeart(List<BlockPos> blocks, CallbackInfo ci) {
        var level = ((Explosion) (Object) this).level();
        blocks.removeIf(pos -> Heart.isHeart(level, pos));
    }
}
