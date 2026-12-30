package dev.tacticalmobs.content;

import dev.tacticalmobs.TacticalMobs;
import dev.tacticalmobs.ai.MobBrain;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.util.Ids;
import dev.tacticalmobs.util.MobUtil;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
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
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Особые мобы: командир, шаман, щитоносец, курьер и босс. Роль хранится модификатором здоровья. */
public final class Roles {
    public enum Role {
        COMMANDER("Командир", 1.0), SHAMAN("Шаман", 0.5), SHIELD("Щитоносец", 0.5),
        COURIER("Курьер", 0.5), BOSS("Владыка кровавой луны", 9.0),
        BELLRINGER("Звонарь", 0.25), THIEF("Вор", 0.5), DOUBLE("Двойник", 1.0), BOMBER("Подрывник", 0.5),
        NECRO("Некромант", 1.0), HUNTER("Призрачный охотник", 1.0), GUARDIAN("Хрустальный страж", 1.5),
        RIDER("Костяной всадник", 0.5),
        HOOKMAN("Крюкач", 0.5), BANNER("Знаменосец", 1.0), ARSONIST("Поджигатель", 0.5),
        FROSTLORD("Ледяной владыка", 6.0), CHIEF("Главарь воров", 4.0), MATRIARCH("Матка пауков", 8.0),
        NIGHTMARE("Повелитель кошмара", 11.0);

        public final String title;
        final double health;

        Role(String title, double health) {
            this.title = title;
            this.health = health;
        }

        public String key() { return name().toLowerCase(java.util.Locale.ROOT); }
    }

    private static final String ROLLED = "tacticalmobs_role_rolled";

    private Roles() {}

    public static boolean is(Mob mob, Role role) {
        AttributeInstance hp = mob.getAttribute(Attributes.MAX_HEALTH);
        return hp != null && hp.hasModifier(Ids.of(TacticalMobs.MOD_ID, "role_" + role.key()));
    }

    public static Role of(Mob mob) {
        for (Role r : Role.values()) if (is(mob, r)) return r;
        return null;
    }

    /** При загрузке моба: один раз за жизнь бросаем кубик на роль. */
    public static void roll(Mob mob) {
        var c = TacticalConfig.get().content;
        if (!mob.addTag(ROLLED)) return;
        if (Uniques.roll(mob) || !c.specialMobs) return;
        if (!MobUtil.isType(mob, "minecraft:zombie", "minecraft:husk", "minecraft:skeleton", "minecraft:stray")) return;
        double m = Presets.mobs();
        double r = mob.getRandom().nextDouble();
        boolean melee = MobUtil.isType(mob, "minecraft:zombie", "minecraft:husk");
        if (r < c.commanderChance * m) apply(mob, Role.COMMANDER);
        else if (melee && r < (c.commanderChance + c.shamanChance) * m) apply(mob, Role.SHAMAN);
        else if (melee && r < (c.commanderChance + c.shamanChance + c.shieldChance) * m) apply(mob, Role.SHIELD);
    }

    public static void apply(Mob mob, Role role) {
        // особые мобы не должны одновременно стать вожаком, джаггернаутом или прыгуном
        mob.addTag(ROLLED);
        mob.addTag("tacticalmobs_leader_rolled");
        mob.addTag("tacticalmobs_juggernaut_rolled");
        mob.addTag("tacticalmobs_jumper_rolled");
        if (Uniques.roles().contains(role)) { // уникальным не выдаём инструменты и блоки
            mob.addTag("tacticalmobs_tool_rolled");
            mob.addTag("tacticalmobs_blocks_rolled");
        }
        AttributeInstance hp = mob.getAttribute(Attributes.MAX_HEALTH);
        if (hp == null) return;
        var id = Ids.of(TacticalMobs.MOD_ID, "role_" + role.key());
        for (Role other : Role.values()) { // роль у моба всегда одна
            if (other != role) hp.removeModifier(Ids.of(TacticalMobs.MOD_ID, "role_" + other.key()));
        }
        if (!hp.hasModifier(id)) {
            hp.addPermanentModifier(new AttributeModifier(id, role.health, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        }
        mob.setHealth(mob.getMaxHealth());
        mob.setCustomName(Component.translatable(role.title));
        mob.setCustomNameVisible(true);
        if (role == Role.BOSS) mob.setPersistenceRequired();
        switch (role) {
            case COMMANDER -> wear(mob, EquipmentSlot.HEAD, "minecraft:iron_helmet");
            case SHAMAN -> wear(mob, EquipmentSlot.HEAD, "minecraft:golden_helmet");
            case SHIELD -> wear(mob, EquipmentSlot.OFFHAND, "minecraft:shield");
            case COURIER -> wear(mob, EquipmentSlot.HEAD, "minecraft:golden_helmet");
            case BOSS -> {
                wear(mob, EquipmentSlot.HEAD, "minecraft:diamond_helmet");
                wear(mob, EquipmentSlot.CHEST, "minecraft:diamond_chestplate");
                wear(mob, EquipmentSlot.MAINHAND, "minecraft:iron_sword");
            }
            default -> { }
        }
    }

    private static void wear(Mob mob, EquipmentSlot slot, String id) {
        var item = Loot.item(id);
        if (item == null) return;
        mob.setItemSlot(slot, new ItemStack(item));
        mob.setDropChance(slot, 0.0F);
    }

    /** Раз в секунду из HardMechanics.tick. */
    public static void tick(Mob mob, ServerLevel level) {
        Role role = of(mob);
        if (role == null) return;
        Uniques.tick(mob, level, role);
        Foes.abilities(mob, level, role);
        if (role == Role.COMMANDER || role == Role.BOSS) {
            for (Mob a : allies(mob, level, 12.0)) {
                a.addEffect(new MobEffectInstance(MobEffects.SPEED, 60, 0));
                a.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 60, 0));
                if (a.getTarget() == null && mob.getTarget() != null) a.setTarget(mob.getTarget());
            }
        } else if (role == Role.SHAMAN && (mob.tickCount / 20) % 3 == 0) {
            for (Mob a : allies(mob, level, 10.0)) {
                if (a.getHealth() >= a.getMaxHealth()) continue;
                a.heal(4.0F);
                level.sendParticles(ParticleTypes.HEART, a.getX(), a.getY() + 2.0, a.getZ(), 2, 0.3, 0.2, 0.3, 0.0);
            }
        } else if (role == Role.COURIER) {
            for (ServerPlayer p : level.players()) {
                if (p.isSpectator() || p.isCreative() || p.distanceToSqr(mob) > 576.0) continue;
                flee(mob, p.position(), 40);
                break;
            }
        }
    }

    private static java.util.List<Mob> allies(Mob mob, ServerLevel level, double r) {
        return level.getEntitiesOfClass(Mob.class, mob.getBoundingBox().inflate(r),
                m -> m != mob && m.isAlive() && m instanceof Enemy);
    }

    public static void flee(Mob mob, Vec3 from, int ticks) {
        MobBrain.State st = MobBrain.of(mob);
        st.forcedPos = from;
        st.forcedAway = true;
        st.forcedUntil = mob.level().getGameTime() + ticks;
    }

    public static void register() {
        // щит отражает снаряды, летящие спереди
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (!(entity instanceof Mob mob) || !(source.getDirectEntity() instanceof Projectile pr) || !is(mob, Role.SHIELD)) return true;
            Vec3 to = pr.position().subtract(mob.position()).multiply(1, 0, 1).normalize();
            if (mob.getLookAngle().multiply(1, 0, 1).normalize().dot(to) < 0.3) return true;
            mob.level().playSound(null, mob.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 0.4F, 1.8F);
            pr.discard();
            return false;
        });
        // смерть командира: отряд паникует и бежит
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (!(entity instanceof Mob mob) || !(mob.level() instanceof ServerLevel level)) return;
            if (!is(mob, Role.COMMANDER)) return;
            for (Mob a : allies(mob, level, 16.0)) {
                if (is(a, Role.BOSS)) continue;
                a.setTarget(null);
                a.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 160, 0));
                flee(a, mob.position(), 120);
            }
        });
    }
}
