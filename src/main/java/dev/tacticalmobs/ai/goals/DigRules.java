package dev.tacticalmobs.ai.goals;

import dev.tacticalmobs.util.Lang;
import dev.tacticalmobs.TacticalMobs;
import dev.tacticalmobs.ai.Aggression;
import dev.tacticalmobs.ai.MobBrain;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.event.HardMechanics;
import dev.tacticalmobs.event.BloodMoon;
import dev.tacticalmobs.util.BlockBreaker;
import dev.tacticalmobs.util.BuildUtil;
import dev.tacticalmobs.util.DigClaims;
import dev.tacticalmobs.util.DigPath;
import dev.tacticalmobs.util.DigSense;
import dev.tacticalmobs.util.Griefing;
import dev.tacticalmobs.util.HazardLine;
import dev.tacticalmobs.util.HazardScan;
import dev.tacticalmobs.util.Matchers;
import dev.tacticalmobs.util.MineUtil;
import dev.tacticalmobs.util.MobUtil;
import dev.tacticalmobs.util.PlacedBlocks;
import dev.tacticalmobs.util.VisionUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/** Правила прокопа: варианты шага, что можно ломать и сколько это занимает. */
final class DigRules {
    private DigRules() {}

    record Step(BlockPos dest, List<BlockPos> cells, boolean needFloor) {}

    static boolean canWiden(PathfinderMob mob, ServerLevel level, BlockPos p, int lvl) {
        BlockState s = level.getBlockState(p);
        return !s.getCollisionShape(level, p).isEmpty()
                && !s.hasBlockEntity() // сундуки и печи ради формы не сносим
                && mob.getEyePosition().distanceToSqr(Vec3.atCenterOf(p)) <= MineUtil.REACH_SQ
                && blockReason(mob, level, p, s, lvl) == null;
    }

    /** Сапёр: держит кирку (или это джаггернаут). Только ему по силам твёрдые блоки. */
    static boolean isSapper(Mob mob) {
        return mob.getMainHandItem().is(ItemTags.PICKAXES) || HardMechanics.isJuggernaut(mob);
    }

    /** Предел твёрдости для этого моба: без кирки не выше dig.noToolMaxHardness. -1 = без предела. */
    static double limitByTool(Mob mob, double cap) {
        var d = TacticalConfig.get().dig;
        if (!d.sappersOnly || isSapper(mob)) return cap;
        return cap < 0 ? d.noToolMaxHardness : Math.min(cap, d.noToolMaxHardness);
    }

    /** Шаг из клетки в соседнюю: что надо расчистить. Та же форма, что и в candidates, но всегда с опорой. */
    static Step step(BlockPos from, BlockPos to) {
        int dy = to.getY() - from.getY();
        if (from.getX() == to.getX() && from.getZ() == to.getZ()) return new Step(to, List.of(to), true);
        if (dy < 0) return new Step(to, List.of(to.above(2), to.above(), to), true);
        if (dy > 0) return new Step(to, List.of(from.above(2), to, to.above()), true);
        return new Step(to, List.of(to, to.above()), true);
    }

    /** Самый быстрый путь к aim: время на ходьбу плюс время на ломание. Пустой список: не приблизиться. */
    static List<BlockPos> fastestPath(PathfinderMob mob, ServerLevel level, BlockPos from, BlockPos aim, int lvl) {
        DigPath.Cost cost = (a, b) -> {
            BlockPos start = new BlockPos(a.x(), a.y(), a.z());
            BlockPos end = new BlockPos(b.x(), b.y(), b.z());
            if (!level.hasChunkAt(end)) return -1; // чанки ради поиска не грузим
            List<BlockPos> cells = new ArrayList<>();
            if (evaluate(mob, level, step(start, end), lvl, cells) != null) return -1;
            double ticks = DigPath.MIN_STEP;
            for (BlockPos c : cells) {
                BlockState s = level.getBlockState(c);
                // дверь ломается целиком: верхнюю половину второй раз не считаем
                if (s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                        && s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER
                        && cells.contains(c.below())) continue;
                ticks += breakTicks(level, c, s, mob.getMainHandItem());
            }
            return ticks;
        };
        List<BlockPos> out = new ArrayList<>();
        for (DigPath.Cell c : DigPath.find(new DigPath.Cell(from.getX(), from.getY(), from.getZ()),
                new DigPath.Cell(aim.getX(), aim.getY(), aim.getZ()), cost, TacticalConfig.get().dig.searchNodes)) {
            out.add(new BlockPos(c.x(), c.y(), c.z()));
        }
        return out;
    }

    static List<Step> candidates(BlockPos cur, BlockPos g) {
        int dx = g.getX() - cur.getX();
        int dz = g.getZ() - cur.getZ();
        int dy = g.getY() - cur.getY();
        List<Step> out = new ArrayList<>();
        if (dx == 0 && dz == 0) {
            if (dy < 0) {
                BlockPos d = cur.below();
                out.add(new Step(d, List.of(d), false)); // моб провалится в расчищенную клетку
            }
            return out;
        }
        Direction dir = Direction.getApproximateNearest(dx, 0, dz);
        BlockPos next = cur.relative(dir);
        if (dy <= -2) {
            BlockPos d = next.below();
            out.add(new Step(d, List.of(next, next.above(), d), false));
        } else if (dy >= 2) {
            BlockPos d = next.above();
            out.add(new Step(d, List.of(cur.above(2), d, d.above()), true));
        } else {
            out.add(new Step(next, List.of(next, next.above()), true));
        }
        // обходные шаги: влево и вправо от основного направления, ближний к цели первым
        List<Step> side = new ArrayList<>();
        for (Direction sd : new Direction[]{dir.getClockWise(), dir.getCounterClockWise()}) {
            BlockPos n = cur.relative(sd);
            side.add(new Step(n, List.of(n, n.above()), true));
        }
        side.sort(Comparator.comparingDouble(s -> s.dest().distSqr(g)));
        out.addAll(side);
        return out;
    }

    /** null = шаг возможен (cells заполнен клетками, которые надо сломать), иначе причина отказа. */
    static String evaluate(PathfinderMob mob, ServerLevel level, Step st, int lvl, List<BlockPos> cells) {
        var cfg = TacticalConfig.get();
        BlockPos d = st.dest();
        FluidState destFluid = level.getBlockState(d).getFluidState();
        if (st.needFloor() && destFluid.isEmpty() && !hasFloor(level, d)) return Lang.t("обрыв без опоры, нужен мост");
        if (level.getBlockState(d.below()).getFluidState().is(FluidTags.LAVA)) return Lang.t("под клеткой лава");

        for (BlockPos c : st.cells()) {
            BlockState s = level.getBlockState(c);
            FluidState f = s.getFluidState();
            boolean passable = s.getCollisionShape(level, c).isEmpty();
            if (passable) {
                if (f.is(FluidTags.LAVA)) return Lang.t("в клетке лава");
                if (!f.isEmpty() && !cfg.dig.swimThroughWater) return Lang.t("в клетке вода");
                continue; // воздух, трава, факел, вода (проплывём)
            }
            String why = blockReason(mob, level, c, s, lvl);
            if (why != null) return s.getBlock() + " " + c.toShortString() + ": " + why;
            cells.add(c);
        }
        return null;
    }

    private static boolean hasFloor(ServerLevel level, BlockPos d) {
        for (int i = 1; i <= 2; i++) {
            BlockPos p = d.below(i);
            if (!level.getBlockState(p).getCollisionShape(level, p).isEmpty()) return true;
        }
        return false;
    }

    /** null = блок можно ломать на этом уровне агрессии, иначе причина отказа. */
    static String blockReason(PathfinderMob mob, ServerLevel level, BlockPos p, BlockState s, int lvl) {
        var cfg = TacticalConfig.get();
        boolean max = lvl >= Aggression.maxLevel();
        if (dev.tacticalmobs.content.Heart.isHeart(level, p)) return Lang.t("сердце базы");
        if (cfg.dig.skipBlockEntities && s.hasBlockEntity()) return Lang.t("блок с данными (сундук и т.п.)");
        float h = s.getDestroySpeed(level, p);
        if (h < 0) {
            if (!(max && cfg.rampage.breakUnbreakable)) return Lang.t("неразрушимый блок, нужен максимальный уровень");
            if (cfg.dig.sappersOnly && !isSapper(mob)) return Lang.t("неразрушимый блок, нужен сапёр");
        } else {
            double cap = hardnessCap(lvl);
            if (cap >= 0 && HardMechanics.isJuggernaut(mob)) cap = Math.max(cap, 50.0); // вплоть до обсидиана
            // услышавший моб не злится без цели и остался бы на уровне 0: булыжник и доски были бы ему не по силам
            if (cap >= 0 && MobBrain.of(mob).digByEar) cap = Math.max(cap, cfg.dig.soundMinHardness);
            cap = limitByTool(mob, cap);
            // float в двойной точности: 0.6f больше 0.6, поэтому допуск (иначе трава и гравий не ломались бы на уровне 0)
            if (cap >= 0 && h > cap + 1.0E-3) return Lang.t("твёрдость %s больше допустимой %s", h, cap);
        }
        if (cfg.dig.avoidFluids && !max) {
            for (Direction dir : Direction.values()) {
                if (!level.getBlockState(p.relative(dir)).getFluidState().isEmpty()) return Lang.t("рядом вода или лава");
            }
        }
        return null;
    }

    private static double hardnessCap(int lvl) {
        List<Double> l = TacticalConfig.get().dig.maxHardness;
        if (l.isEmpty()) return -1;
        double cap = l.get(Math.min(lvl, l.size() - 1));
        return cap < 0 ? cap : Math.max(cap, TacticalConfig.get().dig.minHardness);
    }

    static int breakTicks(ServerLevel level, BlockPos p, BlockState s, ItemStack tool) {
        var cfg = TacticalConfig.get();
        float h = s.getDestroySpeed(level, p);
        if (h < 0) return cfg.rampage.unbreakableTicks;
        float speed = Mth.clamp(tool.getDestroySpeed(s), 1.0F, 2.0F); // кирка ускоряет не больше чем вдвое
        int t = (int) Math.ceil(h * 30.0F / speed * cfg.dig.timeMultiplier);
        return Math.max(4, DigToTargetGoal.scaled(Mth.clamp(t, 10, cfg.dig.maxBreakTicks)));
    }
}
