package dev.tacticalmobs.util;

import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Поиск и хранение строительных блоков у моба в руках, определение инструмента. */
public final class BuildUtil {
    private BuildUtil() {}

    public static ItemStack find(Mob mob) {
        for (InteractionHand h : InteractionHand.values()) {
            ItemStack s = mob.getItemInHand(h);
            if (isBuildBlock(s)) return s;
        }
        return ItemStack.EMPTY;
    }

    public static boolean isBuildBlock(ItemStack s) {
        return !s.isEmpty()
                && s.getItem() instanceof BlockItem bi
                && Matchers.BUILD.matches(bi.getBlock().defaultBlockState());
    }

    /** Годится для моста над лавой: полный блок, не падает и не горит. */
    public static boolean isBridgeBlock(Mob mob, ItemStack s) {
        if (!isBuildBlock(s) || !(s.getItem() instanceof BlockItem bi)) return false;
        BlockState state = bi.getBlock().defaultBlockState();
        return !(bi.getBlock() instanceof FallingBlock) && !state.ignitedByLava()
                && state.isCollisionShapeFullBlock(mob.level(), mob.blockPosition());
    }

    public static ItemStack findBridge(Mob mob) {
        for (InteractionHand h : InteractionHand.values()) {
            ItemStack s = mob.getItemInHand(h);
            if (isBridgeBlock(mob, s)) return s;
        }
        return ItemStack.EMPTY;
    }

    public static int countBridge(Mob mob) {
        int n = 0;
        for (InteractionHand h : InteractionHand.values()) {
            ItemStack s = mob.getItemInHand(h);
            if (isBridgeBlock(mob, s)) n += s.getCount();
        }
        return n;
    }

    /** Кирка или лопата (по тегам предметов, работает и с модовыми инструментами). */
    public static boolean isMiningTool(ItemStack s) {
        return !s.isEmpty() && (s.is(ItemTags.PICKAXES) || s.is(ItemTags.SHOVELS));
    }

    /** Сколько строительных блоков у моба в руках. */
    public static int count(Mob mob) {
        int n = 0;
        for (InteractionHand h : InteractionHand.values()) {
            ItemStack s = mob.getItemInHand(h);
            if (isBuildBlock(s)) n += s.getCount();
        }
        return n;
    }

    /** Сколько предметов из стека моб ещё сможет принять (в уже занятый такой же стак или в пустую левую руку). */
    public static int space(Mob mob, ItemStack in) {
        if (in.isEmpty()) return 0;
        int room = 0;
        for (InteractionHand h : InteractionHand.values()) {
            ItemStack held = mob.getItemInHand(h);
            if (!held.isEmpty() && ItemStack.isSameItemSameComponents(held, in)) {
                room += held.getMaxStackSize() - held.getCount();
            }
        }
        if (mob.getOffhandItem().isEmpty()) room += in.getMaxStackSize();
        return room;
    }

    /**
     * Кладёт предмет в руки моба: сначала доливает такой же стак, затем занимает пустую левую руку.
     * Возвращает остаток, который не поместился (пустой стек, если влезло всё).
     */
    public static ItemStack store(Mob mob, ItemStack in) {
        ItemStack rest = in.copy();
        for (InteractionHand h : InteractionHand.values()) {
            ItemStack held = mob.getItemInHand(h);
            if (!held.isEmpty() && ItemStack.isSameItemSameComponents(held, rest)) {
                int move = Math.min(held.getMaxStackSize() - held.getCount(), rest.getCount());
                if (move > 0) {
                    held.grow(move);
                    rest.shrink(move);
                    // то, что моб забрал из мира, после его смерти выпадает обратно
                    mob.setDropChance(h == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND, 2.0F);
                }
            }
        }
        if (!rest.isEmpty() && mob.getOffhandItem().isEmpty()) {
            int move = Math.min(rest.getMaxStackSize(), rest.getCount());
            mob.setItemSlot(EquipmentSlot.OFFHAND, rest.split(move));
            mob.setDropChance(EquipmentSlot.OFFHAND, 2.0F);
        }
        return rest;
    }
}
