package dev.tacticalmobs.mixin;

import dev.tacticalmobs.content.PlacedOres;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Запоминает поставленную руду, чтобы бонусные кирки нельзя было фармить. */
@Mixin(BlockItem.class)
public class PlacedOreMixin {
    @Inject(method = "place", at = @At("RETURN"))
    private void tacticalmobs$rememberOre(BlockPlaceContext context, CallbackInfoReturnable<InteractionResult> cir) {
        if (cir.getReturnValue().consumesAction() && context.getLevel() instanceof ServerLevel level) {
            var pos = context.getClickedPos();
            PlacedOres.mark(level, pos, level.getBlockState(pos));
        }
    }
}
