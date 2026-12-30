package dev.tacticalmobs.util;

import dev.tacticalmobs.config.TacticalConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/** Общие правила добычи блоков мобами (используются GatherBlocksGoal и PillarBridgeGoal). */
public final class MineUtil {
    private MineUtil() {}

    /** Дальность «руки» моба от глаз до центра блока (в блоках, в квадрате). */
    public static final double REACH_SQ = 3.5 * 3.5;

    /** Подходит ли инструмент в руке (или пустая рука) для этого блока. */
    public static boolean correctTool(BlockState s, ItemStack tool) {
        return tool.isEmpty() ? !s.requiresCorrectToolForDrops() : tool.isCorrectToolForDrops(s);
    }

    /** Время добычи в тиках: как у игрока (твёрдость * 30 / скорость инструмента), с множителем и пределом. */
    public static int mineTicks(ServerLevel level, BlockPos p, BlockState s, ItemStack tool) {
        var t = TacticalConfig.get().tools;
        float hardness = s.getDestroySpeed(level, p);
        float speed = tool.isEmpty() ? 1.0F : Math.max(1.0F, tool.getDestroySpeed(s));
        int ticks = (int) Math.ceil(hardness * 30.0F / speed * t.mineTimeMultiplier);
        return Mth.clamp(ticks, 10, t.maxMineTicks);
    }

    /**
     * Можно ли пробить блок над головой моба, чтобы освободить место для прыжка.
     * Не требует, чтобы блок был в списке mineBlocks: потолок мешает пройти, это тактика, а не добыча.
     */
    public static boolean ceilingBreakable(ServerLevel level, BlockPos p, BlockState s, ItemStack tool) {
        var cfg = TacticalConfig.get();
        if (!cfg.features.mineBlocks || !cfg.tools.mineAbove || !Griefing.allowed(level)) return false;
        if (!cfg.tools.mineByHand && !BuildUtil.isMiningTool(tool)) return false;
        if (s.isAir() || s.hasBlockEntity() || !s.getFluidState().isEmpty()) return false;
        if (s.getDestroySpeed(level, p) < 0) return false;
        if (!correctTool(s, tool)) return false;
        BlockPos up = p.above();
        BlockState us = level.getBlockState(up);
        if (us.getBlock() instanceof FallingBlock) return false; // не обрушить гравий/песок на себя
        return us.getFluidState().isEmpty(); // не затопить себя
    }

    /** Строительные блоки из добычи забираем себе, остальное и излишки падают на землю. */
    public static void takeDrops(ServerLevel level, Mob mob, BlockPos p, List<ItemStack> drops) {
        List<ItemStack> left = new ArrayList<>();
        for (ItemStack drop : drops) {
            ItemStack rest = BuildUtil.isBuildBlock(drop) ? BuildUtil.store(mob, drop) : drop;
            if (!rest.isEmpty()) left.add(rest);
        }
        dropWithChance(level, p, left);
    }

    /** Не подобранное мобом выпадает с шансом restore.dropChance (один бросок на блок). */
    public static void dropWithChance(ServerLevel level, BlockPos p, List<ItemStack> drops) {
        if (drops.isEmpty() || level.getRandom().nextDouble() >= TacticalConfig.get().restore.dropChance) return;
        for (ItemStack drop : drops) Block.popResource(level, p, drop);
    }
}
