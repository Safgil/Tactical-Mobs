package dev.tacticalmobs.util;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/** Постепенное разрушение блока мобом с анимацией трещин. */
public final class BlockBreaker {
    private BlockPos pos;
    private int progress;
    private int stage = -1;
    private List<ItemStack> drops = List.of();
    private BlockState expectedState;

    public BlockPos pos() {
        return pos;
    }

    public void begin(ServerLevel level, Mob mob, BlockPos p) {
        if (pos != null && !pos.equals(p)) cancel(level, mob);
        if (pos == null) {
            pos = p.immutable();
            expectedState = level.getBlockState(p);
            progress = 0;
            stage = -1;
        }
    }

    /** Один тик ломания. true = блок разрушен. */
    public boolean tick(ServerLevel level, Mob mob, int totalTicks) {
        return tick(level, mob, totalTicks, false);
    }

    /**
     * Один тик ломания. При collectDrops=true выпадающие предметы не создаются в мире,
     * а сохраняются: забрать их можно через takeDrops() после того, как метод вернул true.
     */
    public boolean tick(ServerLevel level, Mob mob, int totalTicks, boolean collectDrops) {
        if (pos == null) return false;
        // Не продолжаем старую анимацию, если игрок/другой моб заменил блок.
        // общий барьер для всех целей, ломающих блоки: сердце базы могли заложить уже во время ломания
        if (expectedState == null || !level.getBlockState(pos).equals(expectedState)
                || dev.tacticalmobs.content.Heart.isHeart(level, pos)) {
            cancel(level, mob);
            return false;
        }
        if (dev.tacticalmobs.event.HardMechanics.isJuggernaut(mob)) {
            totalTicks = Math.min(totalTicks, Math.max(1, dev.tacticalmobs.config.TacticalConfig.get().juggernaut.breakTicks));
        }
        if (dev.tacticalmobs.content.Ward.covers(level, pos)) totalTicks *= dev.tacticalmobs.content.Ward.SLOWDOWN;
        progress++;
        int newStage = Math.min(9, (int) (progress * 10.0F / totalTicks));
        if (newStage != stage) {
            stage = newStage;
            level.destroyBlockProgress(mob.getId(), pos, stage);
        }
        if (progress % 8 == 1) {
            mob.swing(InteractionHand.MAIN_HAND);
            BlockState s = level.getBlockState(pos);
            level.playSound(null, pos, s.getSoundType().getHitSound(), SoundSource.BLOCKS, 0.8F, 0.8F);
        }
        if (progress >= totalTicks) {
            level.destroyBlockProgress(mob.getId(), pos, -1);
            BlockPos base = BlockRestore.lowerHalf(level, pos); // двери ломаем с нижней половины
            BlockState broken = level.getBlockState(base);
            List<ItemStack> loot = Block.getDrops(broken, level, base, level.getBlockEntity(base), mob, mob.getMainHandItem());
            // блок, который вернётся на место, не даёт добычи: иначе получается дюп
            if (BlockRestore.record(level, base, broken)) loot = List.of();
            if (collectDrops) {
                drops = loot; // что моб не заберёт, выпадет в MineUtil.takeDrops
            } else {
                MineUtil.dropWithChance(level, base, loot);
            }
            level.destroyBlock(base, false, mob); // звук и частицы разрушения
            pos = null;
            expectedState = null;
            return true;
        }
        return false;
    }

    /** Предметы, выпавшие из последнего разрушенного блока (только при collectDrops=true). */
    public List<ItemStack> takeDrops() {
        List<ItemStack> d = drops;
        drops = List.of();
        return d;
    }

    public void cancel(ServerLevel level, Mob mob) {
        if (pos != null) level.destroyBlockProgress(mob.getId(), pos, -1);
        pos = null;
        expectedState = null;
        progress = 0;
        stage = -1;
    }
}
