package dev.tacticalmobs.mixin;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RepairItemRecipe;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Уникальные предметы (tm_unique) нельзя потратить на верстаке как обычный ингредиент или «починить». */
@Mixin({ShapedRecipe.class, ShapelessRecipe.class, RepairItemRecipe.class})
public class UniqueIngredientMixin {
    @Inject(method = "matches(Lnet/minecraft/world/item/crafting/CraftingInput;Lnet/minecraft/world/level/Level;)Z",
            at = @At("HEAD"), cancellable = true)
    private void tacticalmobs$keepUniques(CraftingInput input, Level level, CallbackInfoReturnable<Boolean> cir) {
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            var data = stack.get(DataComponents.CUSTOM_DATA);
            if (data != null && !data.copyTag().getStringOr("tm_unique", "").isEmpty()) {
                cir.setReturnValue(false);
                return;
            }
        }
    }
}
