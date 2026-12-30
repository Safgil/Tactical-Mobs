package dev.tacticalmobs.content;

import dev.tacticalmobs.config.TacticalConfig;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Бонусы полных комплектов брони и собственные свойства зачарованного снаряжения, тотемов и амулетов. */
public final class GearPerks {
    private static final Map<String, Long> COOLDOWN = new HashMap<>();
    /** Ярость берсерка: число стаков и время, когда она гаснет. */
    private record Rage(int stacks, long until) {}
    private static final Map<String, Rage> RAGE = new HashMap<>();
    /** Последнее место, где игрок в броне пустоты стоял на земле. */
    private record Ground(ServerLevel level, Vec3 pos) {}
    private static final Map<String, Ground> GROUND = new HashMap<>();

    private GearPerks() {}

    private static boolean enabled() {
        return TacticalConfig.get().content.artifacts;
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            COOLDOWN.clear();
            RAGE.clear();
            GROUND.clear();
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            int t = server.getTickCount();
            if (t % 5 != 0 || !enabled()) return;
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (p.isSpectator()) continue;
                voidRescue(p);
                if (t % 10 == 0) passives(p);
            }
        });
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
            if (!enabled() || blocked || taken <= 0) return;
            if (entity instanceof ServerPlayer p) {
                hurt(p, source);
            } else if (entity instanceof Mob m && m instanceof Enemy && source.getEntity() instanceof ServerPlayer p
                    && !source.is(DamageTypes.INDIRECT_MAGIC)) {
                hit(p, m, source);
            }
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (enabled() && entity instanceof Mob m && m instanceof Enemy
                    && source.getEntity() instanceof ServerPlayer p) killed(p, m, source);
        });
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, be) -> {
            if (enabled() && player instanceof ServerPlayer p && !p.isCreative()) mined(p, state, !PlacedOres.placed(p.level(), pos));
        });
    }

    /** Во сколько раз тише шаги и падения игрока; мягкие сапоги глушат их. */
    public static double noiseFactor(ServerPlayer p) {
        return enabled() && id(p, EquipmentSlot.FEET).equals("soft_boots") ? 0.35 : 1.0;
    }

    // --- помощники

    private static String id(ServerPlayer p, EquipmentSlot slot) {
        return Artifacts.id(p.getItemBySlot(slot));
    }

    private static boolean full(ServerPlayer p, String set) {
        return id(p, EquipmentSlot.HEAD).equals(set + "_armor_helmet")
                && id(p, EquipmentSlot.CHEST).equals(set + "_armor_chestplate")
                && id(p, EquipmentSlot.LEGS).equals(set + "_armor_leggings")
                && id(p, EquipmentSlot.FEET).equals(set + "_armor_boots");
    }

    private static boolean available(ServerPlayer p, String what) {
        return p.level().getGameTime() >= COOLDOWN.getOrDefault(p.getUUID() + what, 0L);
    }

    private static boolean ready(ServerPlayer p, String what, int ticks) {
        if (!available(p, what)) return false;
        COOLDOWN.put(p.getUUID() + what, p.level().getGameTime() + ticks);
        return true;
    }

    private static void effect(LivingEntity e, Holder<MobEffect> effect, int ticks, int amplifier) {
        e.addEffect(new MobEffectInstance(effect, ticks, amplifier));
    }

    private static void passive(ServerPlayer p, Holder<MobEffect> effect, int ticks, int amplifier) {
        p.addEffect(new MobEffectInstance(effect, ticks, amplifier, true, false));
    }

    private static List<Mob> foes(ServerPlayer p, LivingEntity center, double radius) {
        return p.level().getEntitiesOfClass(Mob.class, center.getBoundingBox().inflate(radius),
                m -> m instanceof Enemy && m.isAlive());
    }

    private static void magic(ServerPlayer p, Mob m, float damage) {
        if (p.level() instanceof ServerLevel level) m.hurtServer(level, level.damageSources().indirectMagic(p, p), damage);
    }

    // --- урон (вызывается из Crafts100.damageMultiplier)

    static float incoming(ServerPlayer p, DamageSource source) {
        if (!source.is(DamageTypeTags.IS_FIRE)) return 1.0F;
        int n = 0;
        if (id(p, EquipmentSlot.HEAD).equals("phoenix_armor_helmet")) n++;
        if (id(p, EquipmentSlot.CHEST).equals("phoenix_armor_chestplate")) n++;
        if (id(p, EquipmentSlot.LEGS).equals("phoenix_armor_leggings")) n++;
        if (id(p, EquipmentSlot.FEET).equals("phoenix_armor_boots")) n++;
        return 1.0F - 0.1F * n;
    }

    static float outgoing(LivingEntity victim, ServerPlayer p, DamageSource source) {
        if (source.is(DamageTypes.INDIRECT_MAGIC)) return 1.0F;
        float k = 1.0F;
        Rage rage = RAGE.get(p.getUUID().toString());
        if (rage != null && rage.until() > p.level().getGameTime() && full(p, "berserker")) k += 0.06F * rage.stacks();
        if (victim.hasEffect(MobEffects.GLOWING)
                && (full(p, "hunter") || Artifacts.id(p.getOffhandItem()).equals("hunter_amulet"))) k += 0.15F;
        if (source.getDirectEntity() == p && (p.isInvisible() || p.isCrouching())
                && full(p, "shadow") && available(p, "shadow_strike")) k *= 1.5F;
        String weapon = Artifacts.id(source.getWeaponItem());
        if (weapon.equals("ranger_bow") && source.getDirectEntity() != p) {
            k *= 1.0F + (float) Math.min(0.3, p.distanceTo(victim) * 0.01);
        }
        if (weapon.equals("sea_spear")
                && (p.isInWater() || p.level().isRainingAt(p.blockPosition()))) k *= 1.4F;
        return k;
    }

    // --- события

    private static void voidRescue(ServerPlayer p) {
        if (!(p.level() instanceof ServerLevel level) || !full(p, "void")) return;
        String key = p.getUUID().toString();
        if (p.onGround()) {
            GROUND.put(key, new Ground(level, p.position()));
            return;
        }
        Ground g = GROUND.get(key);
        if (p.getY() >= level.getMinY() - 8 || g == null || g.level() != level || !ready(p, "void_rescue", 6000)) return;
        p.stopRiding();
        p.teleportTo(g.pos().x, g.pos().y + 1.0, g.pos().z);
        p.fallDistance = 0;
        effect(p, MobEffects.SLOW_FALLING, 200, 0);
    }

    private static void passives(ServerPlayer p) {
        String head = id(p, EquipmentSlot.HEAD);
        String legs = id(p, EquipmentSlot.LEGS);
        String feet = id(p, EquipmentSlot.FEET);
        String main = Artifacts.id(p.getMainHandItem());
        String off = Artifacts.id(p.getOffhandItem());

        if (full(p, "explorer")) {
            passive(p, MobEffects.HASTE, 300, 0);
            passive(p, MobEffects.JUMP_BOOST, 300, 0);
            passive(p, MobEffects.DOLPHINS_GRACE, 40, 0);
        }
        if (p.isCrouching()) {
            if (full(p, "guardian")) {
                passive(p, MobEffects.RESISTANCE, 40, 1);
                for (ServerPlayer o : p.level().getEntitiesOfClass(ServerPlayer.class, p.getBoundingBox().inflate(6.0),
                        o -> o != p && o.isAlive() && !o.isSpectator())) {
                    passive(o, MobEffects.RESISTANCE, 40, 0);
                }
            }
            if (main.equals("bulwark") || off.equals("bulwark")) passive(p, MobEffects.RESISTANCE, 40, 0);
            if (head.equals("guard_helm")) {
                for (Mob m : foes(p, p, 16.0)) effect(m, MobEffects.GLOWING, 40, 0);
            }
            if (legs.equals("shadow_legs") && ready(p, "shadow_legs", 400)) passive(p, MobEffects.INVISIBILITY, 60, 0);
            if (full(p, "dragon") && p.level() instanceof ServerLevel level) {
                List<Mob> near = foes(p, p, 5.0);
                if (!near.isEmpty() && ready(p, "dragon_ring", 300)) {
                    for (Mob m : near) {
                        m.igniteForSeconds(5);
                        magic(p, m, 8.0F);
                    }
                    level.sendParticles(ParticleTypes.FLAME, p.getX(), p.getY() + 0.6, p.getZ(), 120, 2.5, 0.3, 2.5, 0.05);
                }
            }
        }
        if (main.equals("spider_cutter")) p.removeEffect(MobEffects.POISON);
        if (legs.equals("fire_legs") && (p.isOnFire() || p.isInLava())) passive(p, MobEffects.SPEED, 60, 1);
        if (feet.equals("frog_boots") && p.isInWater()) passive(p, MobEffects.DOLPHINS_GRACE, 40, 0);
        if (head.equals("diver_helm") && p.isUnderWater()) {
            passive(p, MobEffects.NIGHT_VISION, 300, 0);
            passive(p, MobEffects.DOLPHINS_GRACE, 40, 0);
        }
        if (off.equals("speed_totem")) passive(p, MobEffects.JUMP_BOOST, 300, 0);
        if (off.equals("luck_amulet")) passive(p, MobEffects.LUCK, 300, 0);
        if (off.equals("traveler_amulet") && p.isInWater()) passive(p, MobEffects.DOLPHINS_GRACE, 40, 0);
        if (off.equals("miner_amulet") && !p.level().canSeeSky(p.blockPosition())) passive(p, MobEffects.HASTE, 300, 0);
    }

    private static void hurt(ServerPlayer p, DamageSource source) {
        if (source.is(DamageTypeTags.IS_EXPLOSION) && id(p, EquipmentSlot.CHEST).equals("blast_vest")) {
            effect(p, MobEffects.REGENERATION, 100, 1);
        }
        if (Artifacts.id(p.getOffhandItem()).equals("immortal_totem") && p.getHealth() < p.getMaxHealth() * 0.3F
                && ready(p, "immortal_totem", 1200)) {
            effect(p, MobEffects.RESISTANCE, 100, 2);
            effect(p, MobEffects.REGENERATION, 100, 1);
        }
        if (!(source.getEntity() instanceof Mob attacker) || !(attacker instanceof Enemy)) return;
        if (id(p, EquipmentSlot.CHEST).equals("thorn_mail")) effect(attacker, MobEffects.WEAKNESS, 100, 0);
        if (full(p, "phoenix")) attacker.igniteForSeconds(4);
        if (full(p, "ice") && p.getHealth() < p.getMaxHealth() * 0.35F && ready(p, "ice_cocoon", 1200)) {
            for (Mob m : foes(p, p, 6.0)) effect(m, MobEffects.SLOWNESS, 100, 6);
            effect(p, MobEffects.RESISTANCE, 100, 1);
        }
    }

    private static void hit(ServerPlayer p, Mob m, DamageSource source) {
        boolean melee = source.getDirectEntity() == p;
        if (full(p, "hunter")) effect(m, MobEffects.GLOWING, 100, 0);
        if (full(p, "void") && ready(p, "void_lift", 120)) effect(m, MobEffects.LEVITATION, 30, 0);
        if (melee) {
            if (full(p, "shadow") && (p.isInvisible() || p.isCrouching())) ready(p, "shadow_strike", 160);
            if (full(p, "mage") && ready(p, "mage_spark", 40)) {
                for (Mob other : foes(p, m, 5.0)) {
                    if (other == m) continue;
                    magic(p, other, 4.0F);
                    break;
                }
            }
        }
        switch (Artifacts.id(source.getWeaponItem())) {
            case "spider_cutter" -> {
                if (BuiltInRegistries.ENTITY_TYPE.getKey(m.getType()).getPath().endsWith("spider")) {
                    effect(m, MobEffects.SLOWNESS, 60, 2);
                }
            }
            case "ember_bow" -> {
                for (Mob other : foes(p, m, 2.5)) other.igniteForSeconds(3);
            }
            case "volley_crossbow" -> effect(p, MobEffects.SPEED, 40, 1);
            case "piercer" -> {
                effect(m, MobEffects.WEAKNESS, 100, 0);
                effect(m, MobEffects.GLOWING, 100, 0);
            }
            default -> { }
        }
    }

    private static void killed(ServerPlayer p, Mob m, DamageSource source) {
        if (full(p, "berserker")) {
            long now = p.level().getGameTime();
            Rage old = RAGE.get(p.getUUID().toString());
            int stacks = old == null || old.until() <= now ? 1 : Math.min(5, old.stacks() + 1);
            RAGE.put(p.getUUID().toString(), new Rage(stacks, now + 160));
            p.heal(1.0F);
        }
        switch (Artifacts.id(source.getWeaponItem())) {
            case "undead_bane" -> {
                if (m.isInvertedHealAndHarm()) p.heal(2.0F);
            }
            case "flame_saber" -> {
                if (!m.isOnFire()) return;
                for (Mob other : foes(p, m, 3.0)) other.igniteForSeconds(3);
            }
            case "hunter_blade" -> p.getFoodData().eat(2, 0.3F);
            case "sweeper" -> effect(p, MobEffects.SPEED, 60, 1);
            case "butcher_axe" -> {
                if (p.getRandom().nextFloat() < 0.15F) Loot.give(p, "minecraft:cooked_beef", 1);
            }
            case "meteor_mace" -> effect(p, MobEffects.RESISTANCE, 80, 1);
            default -> { }
        }
    }

    private static void mined(ServerPlayer p, BlockState state, boolean natural) {
        ItemStack tool = p.getMainHandItem();
        String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        float roll = p.getRandom().nextFloat();
        switch (Artifacts.id(tool)) {
            case "miner_pick" -> {
                if ((path.equals("stone") || path.equals("deepslate")) && roll < 0.04F) effect(p, MobEffects.HASTE, 200, 1);
            }
            case "lucky_pick" -> {
                if (natural && path.endsWith("_ore") && roll < 0.05F) Loot.give(p, "minecraft:emerald", 1);
            }
            case "gentle_pick" -> {
                if (roll < 0.15F) tool.setDamageValue(Math.max(0, tool.getDamageValue() - 4));
            }
            case "digger_shovel" -> {
                if ((path.equals("dirt") || path.equals("sand") || path.equals("gravel")) && roll < 0.02F && ready(p, "treasure", 1200)) {
                    Loot.give(p, "minecraft:gold_nugget", 3);
                }
            }
            default -> { }
        }
    }
}
