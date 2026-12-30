package dev.tacticalmobs.mixin;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Предметы мода сделаны из обычных (кирка, зелье, щит) и различаются только tm_unique.
 * Без этого JEI считает их одним и тем же предметом. Без установленного JEI миксин не применяется.
 */
@Pseudo
@Mixin(targets = "mezz.jei.library.ingredients.subtypes.SubtypeManager", remap = false)
public class JeiSubtypeMixin {
    @Inject(method = "getSubtypeData(Lmezz/jei/api/ingredients/IIngredientTypeWithSubtypes;Ljava/lang/Object;"
            + "Lmezz/jei/api/ingredients/subtypes/UidContext;)Ljava/lang/Object;",
            at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void tacticalmobs$byStack(@Coerce Object type, Object ingredient, @Coerce Object context,
                                      CallbackInfoReturnable<Object> cir) {
        tacticalmobs$apply(ingredient, cir);
    }

    @Inject(method = "getSubtypeData(Lmezz/jei/api/ingredients/IIngredientTypeWithSubtypes;"
            + "Lmezz/jei/api/ingredients/ITypedIngredient;Lmezz/jei/api/ingredients/subtypes/UidContext;)Ljava/lang/Object;",
            at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private void tacticalmobs$byTyped(@Coerce Object type, @Coerce Object typed, @Coerce Object context,
                                      CallbackInfoReturnable<Object> cir) {
        try {
            var getter = Class.forName("mezz.jei.api.ingredients.ITypedIngredient", false,
                    typed.getClass().getClassLoader()).getMethod("getIngredient");
            tacticalmobs$apply(getter.invoke(typed), cir);
        } catch (ReflectiveOperationException ignored) {
            // другая версия JEI: оставляем его обычное поведение
        }
    }

    private static void tacticalmobs$apply(Object ingredient, CallbackInfoReturnable<Object> cir) {
        if (!(ingredient instanceof ItemStack stack) || stack.isEmpty()) return;
        var data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return;
        String id = data.copyTag().getStringOr("tm_unique", "");
        if (!id.isEmpty()) cir.setReturnValue("tm_unique:" + id);
    }
}
