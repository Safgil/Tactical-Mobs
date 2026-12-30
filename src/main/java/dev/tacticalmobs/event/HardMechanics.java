package dev.tacticalmobs.event;

import dev.tacticalmobs.config.Hardcore;
import dev.tacticalmobs.TacticalMobs;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.util.Ids;
import dev.tacticalmobs.util.MobUtil;
import dev.tacticalmobs.ai.MobBrain;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Усложнения: вожаки стай, прыжок на игрока и захват при ударе. */
public final class HardMechanics {
    private HardMechanics() {}

    private static final String ROLLED = "tacticalmobs_leader_rolled";
    private static final Identifier LEADER = Ids.of(TacticalMobs.MOD_ID, "leader_health");

    public static void register() {
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
            var h = TacticalConfig.get().hardcore;
            if (blocked || !h.grab || !(entity instanceof Player player)) return;
            // только прямой удар моба, не стрела и не взрыв
            if (!(source.getDirectEntity() instanceof Mob mob) || !(mob instanceof Enemy)) return;
            if (mob.getRandom().nextDouble() < h.grabChance) {
                player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, h.grabTicks, 1));
            }
        });
    }

    /** Раз в секунду для каждого враждебного моба. */
    public static void tick(Mob mob, ServerLevel level) {
        var h = TacticalConfig.get().hardcore;
        dev.tacticalmobs.content.Roles.tick(mob, level);
        juggernautRoll(mob);
        if (isJuggernaut(mob)) return; // танк не бывает вожаком и не прыгает
        jumperRoll(mob);
        if (isJumper(mob)) { jumperLeap(mob, level); return; }
        if (h.leaders) leader(mob, level, h);
        if (h.leap) leap(mob, h);
    }

    private static final Identifier JUG_HEALTH = Ids.of(TacticalMobs.MOD_ID, "juggernaut_health");
    private static final Identifier JUG_SPEED = Ids.of(TacticalMobs.MOD_ID, "juggernaut_speed");
    private static final Identifier JUG_KNOCKBACK = Ids.of(TacticalMobs.MOD_ID, "juggernaut_knockback");
    private static final String JUG_ROLLED = "tacticalmobs_juggernaut_rolled";
    private static final Identifier JUMPER_MARK = Ids.of(TacticalMobs.MOD_ID, "jumper");
    private static final String JUMPER_ROLLED = "tacticalmobs_jumper_rolled";

    public static boolean isJuggernaut(Mob mob) {
        AttributeInstance hp = mob.getAttribute(Attributes.MAX_HEALTH);
        return hp != null && hp.hasModifier(JUG_HEALTH);
    }

    private static void juggernautRoll(Mob mob) {
        var j = TacticalConfig.get().juggernaut;
        if (!j.enabled || !mob.addTag(JUG_ROLLED)) return;
        if (!MobUtil.isType(mob, j.mobs.toArray(String[]::new))) return;
        double chance = j.chance * (BloodMoon.active() ? 2.0 : 1.0);
        if (mob.getRandom().nextDouble() < chance) makeJuggernaut(mob);
    }

    public static void makeJuggernaut(Mob mob) {
        var j = TacticalConfig.get().juggernaut;
        mob.addTag(JUG_ROLLED);
        add(mob, Attributes.MAX_HEALTH, JUG_HEALTH, j.health / 20.0 - 1.0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        add(mob, Attributes.MOVEMENT_SPEED, JUG_SPEED, -j.slowdown, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        add(mob, Attributes.KNOCKBACK_RESISTANCE, JUG_KNOCKBACK, 1.0, AttributeModifier.Operation.ADD_VALUE);
        mob.setHealth(mob.getMaxHealth());
        mob.setCustomName(Component.translatable(j.name.replace("%", "%%")));
        mob.setCustomNameVisible(true);
        mob.setPersistenceRequired();
        wear(mob, EquipmentSlot.HEAD, Items.IRON_HELMET);
        wear(mob, EquipmentSlot.CHEST, Items.IRON_CHESTPLATE);
        wear(mob, EquipmentSlot.LEGS, Items.IRON_LEGGINGS);
        wear(mob, EquipmentSlot.FEET, Items.IRON_BOOTS);
    }

    private static void add(Mob mob, Holder<Attribute> attr, Identifier id, double value, AttributeModifier.Operation op) {
        AttributeInstance inst = mob.getAttribute(attr);
        if (inst != null && !inst.hasModifier(id)) inst.addPermanentModifier(new AttributeModifier(id, value, op));
    }

    private static void wear(Mob mob, EquipmentSlot slot, Item item) {
        mob.setItemSlot(slot, new ItemStack(item));
        mob.setDropChance(slot, 0.0F);
    }

    /** Джампер — редкий вариант враждебного моба с прыжком примерно на 10 блоков. */
    public static boolean isJumper(Mob mob) {
        // метка на атрибуте сохраняется вместе с мобом и переживает перезагрузку чанка
        AttributeInstance hp = mob.getAttribute(Attributes.MAX_HEALTH);
        return hp != null && hp.hasModifier(JUMPER_MARK);
    }

    private static void jumperRoll(Mob mob) {
        var j = TacticalConfig.get().jumper;
        if (!j.enabled) return;
        if (!mob.addTag(JUMPER_ROLLED)) {
            // прыгуны из прошлых версий помечены только тегом: переносим метку на атрибут
            if (!isJumper(mob)) {
                String old = JUMPER_MARK.toString();
                if (mob.addTag(old)) mob.removeTag(old);
                else markJumper(mob);
            }
            return;
        }
        if (!MobUtil.isType(mob, j.mobs.toArray(String[]::new))) return;
        double chance = j.chance * (BloodMoon.nightmare() ? 2.0 : BloodMoon.active() ? 1.5 : 1.0);
        if (mob.getRandom().nextDouble() >= chance) return;
        markJumper(mob);
        mob.setCustomName(Component.translatable(j.name.replace("%", "%%")));
        mob.setCustomNameVisible(true);
        mob.setPersistenceRequired();
    }

    /** Прыгун для «Ночи прыгунов». Не persistent: толпа должна деспавниться как обычные мобы. */
    public static void makeJumper(Mob mob) {
        mob.addTag(JUG_ROLLED);
        mob.addTag(JUMPER_ROLLED);
        if (isJuggernaut(mob)) return;
        markJumper(mob);
        mob.setCustomName(Component.translatable(TacticalConfig.get().jumper.name.replace("%", "%%")));
    }

    private static void markJumper(Mob mob) {
        add(mob, Attributes.MAX_HEALTH, JUMPER_MARK, 0.0, AttributeModifier.Operation.ADD_VALUE);
    }

    private static void jumperLeap(Mob mob, ServerLevel level) {
        var j = TacticalConfig.get().jumper;
        if (!j.enabled || !(mob.getTarget() instanceof Player target) || !target.isAlive() || !mob.onGround()) return;
        long now = level.getGameTime();
        MobBrain.State state = MobBrain.of(mob);
        if (now < state.jumperCooldownUntil) return;
        double distance = mob.distanceTo(target);
        if (distance < j.minDistance || distance > j.maxDistance) return;
        Vec3 horizontal = target.position().subtract(mob.position()).multiply(1, 0, 1);
        if (horizontal.lengthSqr() < 1.0E-5) return;
        horizontal = horizontal.normalize();
        // При обычной гравитации вертикальная скорость около 1.35 даёт высоту порядка 10 блоков.
        mob.setDeltaMovement(horizontal.x * j.horizontalSpeed, j.verticalVelocity, horizontal.z * j.horizontalSpeed);
        state.jumperCooldownUntil = now + j.cooldownTicks;
    }

    private static void leader(Mob mob, ServerLevel level, Hardcore h) {
        if (mob.addTag(ROLLED) && !MobUtil.isType(mob, "minecraft:creeper")) {
            double chance = h.leaderChance * (BloodMoon.nightmare() ? 2.0 : 1.0);
            if (mob.getRandom().nextDouble() < chance) {
                mob.setCustomName(Component.translatable(h.leaderName.replace("%", "%%")));
                mob.setCustomNameVisible(true);
                boost(mob);
            }
        }
        AttributeInstance health = mob.getAttribute(Attributes.MAX_HEALTH);
        // вожака узнаём по его прибавке здоровья: она сохраняется вместе с мобом
        if (health == null || !health.hasModifier(LEADER) || !(mob.getTarget() instanceof Player)) return;
        for (Mob ally : level.getEntitiesOfClass(Mob.class, mob.getBoundingBox().inflate(h.leaderRadius),
                m -> m != mob && m.isAlive() && m instanceof Enemy)) {
            ally.addEffect(new MobEffectInstance(MobEffects.SPEED, 60, 0));
            ally.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 60, 0));
            if (ally.getTarget() == null) ally.setTarget(mob.getTarget()); // вожак наводит стаю
        }
    }

    private static void boost(Mob mob) {
        AttributeInstance hp = mob.getAttribute(Attributes.MAX_HEALTH);
        if (hp == null) return;
        hp.addPermanentModifier(new AttributeModifier(LEADER, 1.0,
                AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        mob.setHealth(mob.getMaxHealth());
    }

    private static void leap(Mob mob, Hardcore h) {
        if (!MobUtil.isType(mob, h.leapMobs.toArray(String[]::new))) return;
        LivingEntity t = mob.getTarget();
        if (!(t instanceof Player) || !mob.onGround() || mob.getRandom().nextDouble() >= h.leapChance) return;
        double d = mob.distanceTo(t);
        if (d < 3.0 || d > 7.0 || !mob.hasLineOfSight(t)) return;
        Vec3 dir = t.position().subtract(mob.position()).multiply(1, 0, 1).normalize();
        mob.setDeltaMovement(dir.x * 0.75, 0.45, dir.z * 0.75);
    }
}
