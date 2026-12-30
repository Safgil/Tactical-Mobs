package dev.tacticalmobs.ai;

import dev.tacticalmobs.TacticalMobs;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.event.BloodMoon;
import dev.tacticalmobs.event.HardMechanics;
import dev.tacticalmobs.util.Ids;
import dev.tacticalmobs.util.VisionUtil;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

import java.util.List;

/**
 * Уровни агрессии. Очки растут, пока моб охотится на игрока (и когда его бьёт игрок), без цели убывают.
 * Уровень определяет бусты характеристик; на максимальном уровне включается буйство (RampageGoal).
 * Во время кровавой луны очки растут быстрее и у уровня есть нижняя граница.
 */
public final class Aggression {
    private static final Identifier SPEED_ID = Ids.of(TacticalMobs.MOD_ID, "aggro_speed");
    private static final Identifier DAMAGE_ID = Ids.of(TacticalMobs.MOD_ID, "aggro_damage");
    private static final Identifier HEALTH_ID = Ids.of(TacticalMobs.MOD_ID, "aggro_health");
    private static final Identifier FOLLOW_ID = Ids.of(TacticalMobs.MOD_ID, "aggro_follow");
    private static final Identifier KNOCKBACK_ID = Ids.of(TacticalMobs.MOD_ID, "aggro_knockback");

    private Aggression() {}

    public static int maxLevel() {
        return Math.max(0, TacticalConfig.get().aggression.thresholds.size() - 1);
    }

    public static int level(Mob mob) {
        return MobBrain.of(mob).aggroLevel;
    }

    public static boolean isMax(Mob mob) {
        return TacticalConfig.get().features.aggression && maxLevel() > 0 && level(mob) >= maxLevel();
    }

    /** Вызывается из BrainTickGoal каждый тик; тяжёлая часть выполняется раз в секунду. */
    public static void tick(Mob mob, ServerLevel level) {
        var cfg = TacticalConfig.get();
        var a = cfg.aggression;
        MobBrain.State st = MobBrain.of(mob);
        boolean moon = BloodMoon.active();
        double mult = a.gainMultiplier * (moon ? cfg.bloodMoon.aggressionGainMultiplier : 1.0);
        boolean nightmare = BloodMoon.nightmare();

        // удар игрока по мобу
        int stamp = mob.getLastHurtByMobTimestamp();
        if (stamp != st.lastHurtStamp) {
            st.lastHurtStamp = stamp;
            if (mob.getLastHurtByMob() instanceof Player) st.aggression += a.gainOnHurtByPlayer * mult;
        }

        if (mob.tickCount % 20 != 0) return;

        LivingEntity target = mob.getTarget();
        if (target instanceof Player && target.isAlive()) {
            st.aggression += a.gainPerSecondHunting * mult;
            // игрок прячется (нет прямой видимости): моб злится быстрее, осада усиливается со временем
            if (a.gainPerSecondHidden > 0 && !VisionUtil.canSee(level, mob.getEyePosition(), target.getEyePosition())) {
                st.aggression += a.gainPerSecondHidden * mult;
            }
        }
        else if (moon) st.aggression += cfg.bloodMoon.passiveGainPerSecond;
        else st.aggression = Math.max(0.0, st.aggression - a.decayPerSecond);

        if (nightmare) BloodMoon.armor(mob);
        HardMechanics.tick(mob, level);
        List<Double> th = a.thresholds;
        double cap = th.isEmpty() ? 0 : th.get(th.size() - 1);
        st.aggression = nightmare ? cap : Math.min(st.aggression, cap);

        int lvl = 0;
        for (int i = 0; i < th.size(); i++) if (st.aggression >= th.get(i)) lvl = i;
        if (moon) lvl = Math.max(lvl, Math.min(maxLevel(), BloodMoon.effectiveMinLevel()));

        if (lvl != st.aggroLevel) change(mob, level, st, lvl);
        if (lvl > 0 && a.particles && (lvl >= maxLevel() || mob.tickCount % 60 == 0)) {
            int n = lvl >= maxLevel() ? 2 : 1;
            level.sendParticles(ParticleTypes.ANGRY_VILLAGER, mob.getX(), mob.getY() + mob.getBbHeight(),
                    mob.getZ(), n, 0.3, 0.15, 0.3, 0.0);
        }
    }

    private static void change(Mob mob, ServerLevel level, MobBrain.State st, int lvl) {
        var a = TacticalConfig.get().aggression;
        int old = st.aggroLevel;
        st.aggroLevel = lvl;

        float frac = mob.getMaxHealth() > 0 ? mob.getHealth() / mob.getMaxHealth() : 1.0F;
        set(mob, Attributes.MOVEMENT_SPEED, SPEED_ID, at(a.speedBonus, lvl), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        set(mob, Attributes.ATTACK_DAMAGE, DAMAGE_ID, at(a.damageBonus, lvl), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        set(mob, Attributes.MAX_HEALTH, HEALTH_ID, at(a.healthBonus, lvl), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        set(mob, Attributes.FOLLOW_RANGE, FOLLOW_ID, at(a.followRangeBonus, lvl), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        set(mob, Attributes.KNOCKBACK_RESISTANCE, KNOCKBACK_ID, at(a.knockbackResistance, lvl), AttributeModifier.Operation.ADD_VALUE);
        mob.setHealth(Math.max(1.0F, frac * mob.getMaxHealth())); // сохраняем долю здоровья при смене максимума

        if (lvl > old) {
            level.sendParticles(ParticleTypes.ANGRY_VILLAGER, mob.getX(), mob.getY() + mob.getBbHeight(),
                    mob.getZ(), 3 + lvl * 2, 0.4, 0.3, 0.4, 0.0);
            if (a.levelUpSound && lvl >= maxLevel()) {
                level.playSound(null, mob.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 0.6F, 0.8F);
            }
        }
    }

    private static double at(List<Double> list, int lvl) {
        if (list.isEmpty()) return 0.0;
        return list.get(Math.min(lvl, list.size() - 1));
    }

    private static void set(Mob mob, Holder<Attribute> attr, Identifier id, double value, AttributeModifier.Operation op) {
        AttributeInstance inst = mob.getAttribute(attr);
        if (inst == null) return; // например, у крипера нет ATTACK_DAMAGE
        inst.removeModifier(id);
        if (value != 0.0) inst.addTransientModifier(new AttributeModifier(id, value, op));
    }
}
