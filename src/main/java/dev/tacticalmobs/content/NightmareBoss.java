package dev.tacticalmobs.content;

import dev.tacticalmobs.ai.MobBrain;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.util.BlockRestore;
import dev.tacticalmobs.util.Griefing;
import dev.tacticalmobs.util.Matchers;
import dev.tacticalmobs.util.MineUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Повелитель кошмара: гасит свет, призывает двойника игрока, на половине здоровья роет со свитой. */
final class NightmareBoss {
    static final String DOUBLE_TAG = "tacticalmobs_nightmare_double";
    private static final String PHASE_TAG = "tacticalmobs_nightmare_phase2";
    private static final int LIGHT_RADIUS = 6;
    private static final int LIGHTS_PER_PULSE = 3;
    private static final int MAX_DOUBLES = 3;
    private static final int DOUBLE_COOLDOWN = 600;
    private static final int RETINUE = 4;

    private NightmareBoss() {}

    /** Раз в секунду из Foes.abilities. */
    static void tick(Mob mob, ServerLevel level, ServerPlayer target, int second) {
        if (second % 3 == 0) snuff(level, mob);
        if (second % 10 == 0) {
            Foes.affect(level, mob, 12.0, new MobEffectInstance(MobEffects.DARKNESS, 80, 0));
            level.playSound(null, mob.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 2.0F, 0.6F);
        }
        level.sendParticles(ParticleTypes.SOUL, mob.getX(), mob.getY() + 1.0, mob.getZ(), 6, 0.4, 0.8, 0.4, 0.01);
        if (target == null) return;
        summonDouble(level, mob, target);
        if (mob.getHealth() <= mob.getMaxHealth() * 0.5F && mob.addTag(PHASE_TAG)) digPhase(level, mob, target);
    }

    /** Гасит до трёх источников света рядом. Блоки восстанавливаются по общим правилам restore. */
    private static void snuff(ServerLevel level, Mob mob) {
        if (!TacticalConfig.get().features.lightSabotage || !Griefing.allowed(level)) return;
        BlockPos origin = mob.blockPosition();
        int left = LIGHTS_PER_PULSE;
        for (BlockPos found : BlockPos.betweenClosed(origin.offset(-LIGHT_RADIUS, -3, -LIGHT_RADIUS),
                origin.offset(LIGHT_RADIUS, 4, LIGHT_RADIUS))) {
            BlockState state = level.getBlockState(found);
            if (!Matchers.LIGHTS.matches(state)) continue;
            BlockPos pos = found.immutable();
            if (!BlockRestore.record(level, pos, state)) {
                MineUtil.dropWithChance(level, pos, Block.getDrops(state, level, pos, null));
            }
            level.destroyBlock(pos, false);
            level.sendParticles(ParticleTypes.LARGE_SMOKE, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                    8, 0.2, 0.2, 0.2, 0.01);
            if (--left == 0) return;
        }
    }

    /** Двойник с ником и снаряжением игрока. Одновременно один, всего не больше трёх. */
    private static void summonDouble(ServerLevel level, Mob mob, ServerPlayer target) {
        MobBrain.State st = MobBrain.of(mob);
        long now = level.getGameTime();
        if (now < st.uniqueCooldown || st.uniqueTimer >= MAX_DOUBLES) return;
        if (!level.getEntitiesOfClass(Mob.class, mob.getBoundingBox().inflate(48.0),
                m -> m.isAlive() && NightExtras.hasTag(m, DOUBLE_TAG)).isEmpty()) return;
        Mob copy = Nights.spawn(level, "minecraft:husk", mob.blockPosition(), 2, 6, target.blockPosition());
        if (copy == null) return;
        st.uniqueCooldown = now + DOUBLE_COOLDOWN;
        st.uniqueTimer++;
        Roles.apply(copy, Roles.Role.DOUBLE); // снаряжение копирует Uniques.tick
        copy.addTag(DOUBLE_TAG);
        MobBrain.of(copy).uniqueAnnounced = true;
        copy.setCustomName(Component.literal(target.getName().getString()));
        copy.setTarget(target);
        target.sendSystemMessage(Component.translatable("§2Кошмар принял твой облик..."));
    }

    private static void digPhase(ServerLevel level, Mob boss, ServerPlayer target) {
        Foes.wear(boss, EquipmentSlot.MAINHAND, "iron_pickaxe");
        boss.addEffect(new MobEffectInstance(MobEffects.SPEED, 12000, 0));
        for (int i = 0; i < RETINUE; i++) {
            Mob m = Nights.spawn(level, "minecraft:husk", boss.blockPosition(), 2, 6, target.blockPosition());
            if (m == null) continue;
            Foes.wear(m, EquipmentSlot.MAINHAND, "iron_pickaxe");
            m.setTarget(target);
        }
        for (ServerPlayer p : level.players()) {
            p.sendSystemMessage(Component.translatable("§2%s берётся за кирку!", Component.translatable(Roles.Role.NIGHTMARE.title)));
        }
    }
}
