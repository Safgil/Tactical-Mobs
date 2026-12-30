package dev.tacticalmobs.content;

import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.util.Ids;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Способности предметов из списка «100 крафтов», этапы 1–3 (№1–75); №76–100 в CraftsStage4. Опознаются по custom_data tm_unique. */
public final class Crafts100 {
    private static final Map<String, Long> COOLDOWN = new HashMap<>();
    private static final Map<String, Integer> COUNTER = new HashMap<>();
    private static final Map<String, Long> GIANT = new HashMap<>();
    private static final Map<String, Long> VAMPIRE = new HashMap<>();
    /** Точка песочных часов: где стоял и когда запомнил. */
    private record Mark(ServerLevel level, Vec3 pos, long time) {}
    private static final Map<String, Mark> MARKS = new HashMap<>();
    private static final int MAX_SOULS = 5;

    private Crafts100() {}

    private static boolean enabled() {
        return TacticalConfig.get().content.artifacts;
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            COOLDOWN.clear();
            COUNTER.clear();
            GIANT.clear();
            VAMPIRE.clear();
            MARKS.clear();
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 20 != 0 || !enabled()) return;
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (!p.isSpectator()) passives(p);
            }
        });
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (!enabled() || !(player instanceof ServerPlayer p) || !(level instanceof ServerLevel sl)) {
                return InteractionResult.PASS;
            }
            ItemStack stack = p.getItemInHand(hand);
            String what = Artifacts.id(stack);
            return consume(p, sl, stack, what) || use(p, sl, what) ? InteractionResult.SUCCESS : InteractionResult.PASS;
        });
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
            if (!enabled() || blocked || taken <= 0) return;
            if (entity instanceof ServerPlayer p) {
                if (source.getEntity() instanceof Mob m && m instanceof Enemy) hurtBy(p, m, taken);
            } else if (entity instanceof Mob m && m instanceof Enemy && source.getEntity() instanceof ServerPlayer p) {
                if (holds(p, "vampire_totem")) {
                    // при полном здоровье лечить нечего: вместо этого щит, не чаще раза в 10 секунд
                    if (p.getHealth() < p.getMaxHealth()) p.heal(Math.min(4.0F, taken * 0.15F));
                    else if (ready(p, "vampire_shield", 200)) effect(p, MobEffects.ABSORPTION, 200, 0);
                }
                if (VAMPIRE.getOrDefault(p.getUUID().toString(), 0L) > p.level().getGameTime()) {
                    float heal = Math.min(4.0F, taken * 0.2F);
                    p.heal(heal);
                    for (ServerPlayer o : p.level().getEntitiesOfClass(ServerPlayer.class, p.getBoundingBox().inflate(8.0),
                            o -> o != p && o.isAlive() && !o.isSpectator())) {
                        o.heal(heal * 0.5F);
                    }
                }
                hit(p, m, source);
            }
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
                !(enabled() && entity instanceof ServerPlayer p && source.is(DamageTypeTags.IS_FALL)
                        && holds(p, "traveler_amulet")));
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) ->
                !(enabled() && entity instanceof ServerPlayer p && phoenix(p, source)));
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (enabled() && entity instanceof ServerPlayer dead && dead.experienceLevel > 0) {
                Store.set("xp." + dead.getUUID(), Integer.toString(dead.experienceLevel));
            }
            if (enabled() && entity instanceof Mob m && m instanceof Enemy
                    && source.getEntity() instanceof ServerPlayer p) killed(p, source);
        });
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, be) -> {
            if (enabled() && player instanceof ServerPlayer p && level instanceof ServerLevel sl && !p.isCreative()) {
                mined(p, sl, pos, state);
            }
        });
    }

    /** Множитель урона ближнего боя; вызывается из PerkDamageMixin. */
    public static float damageMultiplier(LivingEntity victim, DamageSource source) {
        if (!enabled()) return 1.0F;
        if (victim instanceof ServerPlayer defender) {
            return incoming(defender, source) * CraftsStage4.incoming(defender, source)
                    * GearPerks.incoming(defender, source);
        }
        if (!(victim instanceof Enemy) || !(source.getEntity() instanceof ServerPlayer p)) return 1.0F;
        float armor = 1.0F + 0.05F * pieces(p, "hunter_armor");
        if (p.getHealth() < p.getMaxHealth() * 0.5F) armor += 0.1F * pieces(p, "berserker_armor");
        armor *= GearPerks.outgoing(victim, p, source);
        return source.getDirectEntity() == p ? armor * weaponMultiplier(victim, p) : armor;
    }

    private static float incoming(ServerPlayer p, DamageSource source) {
        if (source.is(DamageTypeTags.IS_FIRE)) return 1.0F - 0.15F * pieces(p, "dragon_armor");
        if (source.is(DamageTypeTags.IS_EXPLOSION)) return 1.0F - 0.12F * pieces(p, "guardian_armor");
        return 1.0F;
    }

    private static float weaponMultiplier(LivingEntity victim, ServerPlayer p) {
        switch (Artifacts.id(p.getMainHandItem())) {
            case "blood_blade" -> {
                return p.getHealth() > 2.0F ? 1.5F : 1.0F;
            }
            case "emerald_sword" -> {
                return victim.getArmorValue() > 0 ? 1.4F : 1.0F;
            }
            case "berserker_axe" -> {
                return 1.0F + 0.8F * (1.0F - p.getHealth() / p.getMaxHealth());
            }
            case "reaper_scythe" -> {
                return victim.isInvertedHealAndHarm() ? 1.8F : 1.0F;
            }
            case "shadow_daggers" -> {
                // удар в спину: игрок находится позади взгляда цели
                Vec3 toPlayer = p.position().subtract(victim.position()).normalize();
                return victim.getLookAngle().dot(toPlayer) < -0.3 ? 1.8F : 1.0F;
            }
            default -> {
                return 1.0F;
            }
        }
    }

    /** Сколько надето частей комплекта (0–4). */
    private static int pieces(ServerPlayer p, String set) {
        int n = 0;
        if (Artifacts.id(p.getItemBySlot(EquipmentSlot.HEAD)).equals(set + "_helmet")) n++;
        if (Artifacts.id(p.getItemBySlot(EquipmentSlot.CHEST)).equals(set + "_chestplate")) n++;
        if (Artifacts.id(p.getItemBySlot(EquipmentSlot.LEGS)).equals(set + "_leggings")) n++;
        if (Artifacts.id(p.getItemBySlot(EquipmentSlot.FEET)).equals(set + "_boots")) n++;
        return n;
    }

    /** Тотемы и амулеты работают из левой руки. */
    private static boolean holds(ServerPlayer p, String what) {
        return Artifacts.id(p.getOffhandItem()).equals(what);
    }

    /** Броня мага: -8% перезарядки за каждую часть. */
    static float cooldownFactor(ServerPlayer p) {
        return 1.0F - 0.08F * pieces(p, "mage_armor");
    }

    private static void passive(ServerPlayer p, Holder<MobEffect> effect, int amplifier) {
        p.addEffect(new MobEffectInstance(effect, 300, amplifier, true, false));
    }

    private static boolean phoenix(ServerPlayer p, DamageSource source) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || pieces(p, "phoenix_armor") < 4
                || !DeathSaves.available(p) || !ready(p, "phoenix_armor", 12000)) return false;
        DeathSaves.used(p);
        p.setHealth(p.getMaxHealth() * 0.5F);
        p.clearFire();
        effect(p, MobEffects.REGENERATION, 200, 1);
        effect(p, MobEffects.FIRE_RESISTANCE, 400, 0);
        for (Mob m : foes(p, p, 6.0)) {
            m.igniteForSeconds(5);
            push(m, p.position(), 1.4, 0.5);
        }
        p.sendSystemMessage(Component.translatable("§6Броня феникса спасла тебя! Снова через 10 минут."));
        return true;
    }

    private static void hurtBy(ServerPlayer p, Mob attacker, float taken) {
        int ice = pieces(p, "ice_armor");
        if (ice > 0) effect(attacker, MobEffects.SLOWNESS, 40 + 20 * ice, 1);
        if (holds(p, "reflection_amulet")) magic(p, attacker, taken * 0.3F);
        // рывок после удара: 3 секунды Скорости III, не чаще раза в 10 секунд
        if (holds(p, "speed_totem") && ready(p, "speed_totem", 200)) effect(p, MobEffects.SPEED, 60, 2);
        if (holds(p, "thunder_totem") && p.level() instanceof ServerLevel level && ready(p, "thunder_totem", 100)) {
            Artifacts.lightning(p, level, attacker);
        }
    }

    private static void effect(LivingEntity e, Holder<MobEffect> effect, int ticks, int amplifier) {
        e.addEffect(new MobEffectInstance(effect, ticks, amplifier));
    }

    private static List<Mob> foes(ServerPlayer p, LivingEntity center, double radius) {
        return p.level().getEntitiesOfClass(Mob.class, center.getBoundingBox().inflate(radius),
                m -> m instanceof Enemy && m.isAlive());
    }

    private static void magic(ServerPlayer p, Mob m, float damage) {
        if (p.level() instanceof ServerLevel level) m.hurtServer(level, level.damageSources().indirectMagic(p, p), damage);
    }

    private static void push(Mob m, Vec3 from, double strength, double up) {
        double dx = m.getX() - from.x, dz = m.getZ() - from.z;
        double d = Math.max(0.1, Math.hypot(dx, dz));
        m.push(dx / d * strength, up, dz / d * strength);
    }

    private static void burst(ServerLevel level, LivingEntity at, SimpleParticleType type, double spread) {
        level.sendParticles(type, at.getX(), at.getY() + 0.8, at.getZ(), 40, spread, 0.5, spread, 0.05);
    }

    private static boolean ready(ServerPlayer p, String what, int ticks) {
        String key = p.getUUID() + what;
        long now = p.level().getGameTime();
        if (now < COOLDOWN.getOrDefault(key, 0L)) return false;
        COOLDOWN.put(key, now + ticks);
        return true;
    }

    private static void passives(ServerPlayer p) {
        String main = Artifacts.id(p.getMainHandItem());
        if (main.equals("shadow_daggers")) {
            p.addEffect(new MobEffectInstance(MobEffects.SPEED, 40, 0, true, false));
        }
        if (main.equals("ice_pickaxe")) {
            for (Mob m : foes(p, p, 5.0)) effect(m, MobEffects.SLOWNESS, 40, 1);
        }
        if (pieces(p, "hunter_armor") >= 2) passive(p, MobEffects.SPEED, 0);
        if (pieces(p, "explorer_armor") >= 2) {
            passive(p, MobEffects.SPEED, 0);
            passive(p, MobEffects.NIGHT_VISION, 0);
        }
        if (holds(p, "speed_totem")) passive(p, MobEffects.SPEED, 1);
        if (holds(p, "immortal_totem")) passive(p, MobEffects.RESISTANCE, 0);
        if (holds(p, "miner_amulet") && !p.level().canSeeSky(p.blockPosition())) passive(p, MobEffects.NIGHT_VISION, 0);
        if (holds(p, "hunter_amulet")) {
            for (Mob m : foes(p, p, 20.0)) effect(m, MobEffects.GLOWING, 40, 0);
        }
        knockback(p, 0.25 * pieces(p, "void_armor"));
        if (GIANT.getOrDefault(p.getUUID().toString(), 0L) <= p.level().getGameTime()) size(p, 0.0);
        if (Artifacts.id(p.getMainHandItem()).equals("soul_lantern") || holds(p, "soul_lantern")) {
            for (Mob m : foes(p, p, 7.0)) {
                if (m.getMaxHealth() <= 20.0F) push(m, p.position(), 0.9, 0.2);
            }
        }
    }

    private static void knockback(ServerPlayer p, double value) {
        AttributeInstance inst = p.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (inst == null) return;
        var id = Ids.of("tacticalmobs", "void_armor");
        inst.removeModifier(id);
        if (value > 0) inst.addTransientModifier(new AttributeModifier(id, value, AttributeModifier.Operation.ADD_VALUE));
    }

    private static void size(ServerPlayer p, double bonus) {
        AttributeInstance inst = p.getAttribute(Attributes.SCALE);
        if (inst == null) return;
        var id = Ids.of("tacticalmobs", "giant_potion");
        inst.removeModifier(id);
        if (bonus > 0) inst.addTransientModifier(new AttributeModifier(id, bonus, AttributeModifier.Operation.ADD_VALUE));
    }

    /** Зелья и гранаты: одноразовые, срабатывают по ПКМ. */
    private static boolean consume(ServerPlayer p, ServerLevel level, ItemStack stack, String what) {
        String key = p.getUUID().toString();
        switch (what) {
            case "giant_potion" -> {
                GIANT.put(key, level.getGameTime() + 1200);
                size(p, 0.6);
                effect(p, MobEffects.STRENGTH, 1200, 0);
                effect(p, MobEffects.RESISTANCE, 1200, 0);
            }
            case "lightning_speed_potion" -> {
                effect(p, MobEffects.SPEED, 1800, 2);
                effect(p, MobEffects.HASTE, 1800, 1);
            }
            case "vampirism_potion" -> VAMPIRE.put(key, level.getGameTime() + 1800);
            case "stone_skin_potion" -> {
                effect(p, MobEffects.RESISTANCE, 1800, 1);
                effect(p, MobEffects.FIRE_RESISTANCE, 1800, 0);
            }
            case "night_hunter_potion" -> {
                effect(p, MobEffects.NIGHT_VISION, 3600, 0);
                effect(p, MobEffects.SPEED, 3600, 0);
                effect(p, MobEffects.STRENGTH, 3600, 0);
            }
            case "freeze_grenade", "chaos_grenade", "smoke_bomb", "fire_bomb" -> grenade(p, level, what);
            default -> {
                return false;
            }
        }
        level.playSound(null, p.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.3F, 1.8F);
        if (!p.isCreative()) stack.shrink(1);
        return true;
    }

    private static void grenade(ServerPlayer p, ServerLevel level, String what) {
        HitResult hit = p.pick(24.0, 1.0F, false);
        Vec3 at = hit.getLocation();
        List<Mob> mobs = level.getEntitiesOfClass(Mob.class, new AABB(at, at).inflate(4.0),
                m -> m instanceof Enemy && m.isAlive());
        for (Mob m : mobs) {
            switch (what) {
                case "freeze_grenade" -> {
                    effect(m, MobEffects.SLOWNESS, 120, 5);
                    magic(p, m, 5.0F);
                }
                case "chaos_grenade" -> {
                    switch (p.getRandom().nextInt(4)) {
                        case 0 -> effect(m, MobEffects.POISON, 160, 1);
                        case 1 -> effect(m, MobEffects.WEAKNESS, 200, 1);
                        case 2 -> m.push(0, 1.2, 0);
                        default -> magic(p, m, 10.0F);
                    }
                }
                case "smoke_bomb" -> {
                    m.setTarget(null);
                    effect(m, MobEffects.SLOWNESS, 80, 1);
                }
                default -> {
                    m.igniteForSeconds(8);
                    magic(p, m, 6.0F);
                }
            }
        }
        if (what.equals("smoke_bomb")) effect(p, MobEffects.INVISIBILITY, 160, 0);
        var particle = what.equals("freeze_grenade") ? ParticleTypes.CLOUD : what.equals("fire_bomb") ? ParticleTypes.FLAME
                : what.equals("smoke_bomb") ? ParticleTypes.LARGE_SMOKE : ParticleTypes.PORTAL;
        level.sendParticles(particle, at.x, at.y + 0.5, at.z, 120, 2.0, 1.0, 2.0, 0.02);
    }

    private static boolean say(ServerPlayer p, Component text) {
        p.sendSystemMessage(Component.empty().append(text).withStyle(net.minecraft.ChatFormatting.GRAY));
        return true;
    }

    private static boolean free(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                && level.getBlockState(pos).getFluidState().isEmpty();
    }

    private static void warp(ServerPlayer p, ServerLevel level, double x, double y, double z) {
        level.sendParticles(ParticleTypes.PORTAL, p.getX(), p.getY() + 1.0, p.getZ(), 30, 0.4, 0.8, 0.4, 0.5);
        p.stopRiding();
        p.teleportTo(x, y, z);
        p.fallDistance = 0;
    }

    /** Рывок: идём по взгляду блок за блоком и останавливаемся перед стеной. */
    private static void dash(ServerPlayer p, ServerLevel level) {
        Vec3 look = p.getLookAngle();
        BlockPos best = null;
        for (int d = 1; d <= 10; d++) {
            BlockPos to = BlockPos.containing(p.getX() + look.x * d, p.getY() + look.y * d, p.getZ() + look.z * d);
            if (!free(level, to) || !free(level, to.above())) break;
            best = to;
        }
        if (best != null) warp(p, level, best.getX() + 0.5, best.getY(), best.getZ() + 0.5);
    }

    private static void hourglass(ServerPlayer p, ServerLevel level) {
        String key = p.getUUID().toString();
        Mark mark = MARKS.remove(key);
        if (mark != null && mark.level() == level && level.getGameTime() - mark.time() <= 600) {
            warp(p, level, mark.pos().x, mark.pos().y, mark.pos().z);
            return;
        }
        MARKS.put(key, new Mark(level, p.position(), level.getGameTime()));
        COOLDOWN.remove(p.getUUID() + "hourglass"); // вернуться можно сразу
        say(p, Component.translatable("Место запомнено на 30 секунд."));
    }

    private static void randomEffect(ServerPlayer p, ServerLevel level) {
        switch (p.getRandom().nextInt(6)) {
            case 0 -> effect(p, MobEffects.STRENGTH, 400, 1);
            case 1 -> effect(p, MobEffects.SPEED, 400, 2);
            case 2 -> effect(p, MobEffects.SLOWNESS, 200, 1);
            case 3 -> p.heal(10.0F);
            case 4 -> {
                for (Mob m : foes(p, p, 8.0)) m.igniteForSeconds(6);
            }
            default -> {
                for (Mob m : foes(p, p, 8.0)) m.push(0, 1.1, 0);
            }
        }
        burst(level, p, ParticleTypes.PORTAL, 1.0);
    }

    private static void rebirth(ServerPlayer p) {
        int lost = Integer.parseInt(Store.get("xp." + p.getUUID(), "0"));
        if (lost <= 0) {
            say(p, Component.translatable("Возвращать нечего."));
            return;
        }
        Store.remove("xp." + p.getUUID());
        p.giveExperienceLevels((lost + 1) / 2);
        say(p, Component.translatable("Возвращено уровней: %s", (lost + 1) / 2));
    }

    private static void findMob(ServerPlayer p) {
        Mob best = null;
        for (Mob m : foes(p, p, 64.0)) {
            if (best == null || m.distanceToSqr(p) < best.distanceToSqr(p)) best = m;
        }
        if (best == null) {
            say(p, Component.translatable("Врагов рядом нет."));
            return;
        }
        effect(best, MobEffects.GLOWING, 200, 0);
        say(p, Component.translatable("Ближайший враг: %s — %s %s %s", best.getName().getString(), best.getBlockX(), best.getBlockY(), best.getBlockZ()));
    }

    private static void findChest(ServerPlayer p, ServerLevel level) {
        BlockPos from = p.blockPosition(), best = null;
        for (BlockPos pos : BlockPos.betweenClosed(from.offset(-24, -16, -24), from.offset(24, 16, 24))) {
            String path = BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).getPath();
            if (!path.endsWith("chest") || path.equals("ender_chest")) continue;
            if (best == null || pos.distSqr(from) < best.distSqr(from)) best = pos.immutable();
        }
        say(p, best == null ? Component.translatable("Сундуков поблизости нет.") : Component.translatable("Ближайший сундук: %s %s %s", best.getX(), best.getY(), best.getZ()));
    }

    private static void flask(ServerPlayer p, ServerLevel level) {
        p.clearFire();
        if (level.dimension() == Level.NETHER || !p.mayBuild()
                || !(p.pick(5.0, 1.0F, false) instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
        BlockPos to = hit.getBlockPos().relative(hit.getDirection());
        if (level.getBlockState(to).isAir()) level.setBlockAndUpdate(to, Blocks.WATER.defaultBlockState());
    }

    private static boolean use(ServerPlayer p, ServerLevel level, String what) {
        int seconds = switch (what) {
            case "earthquake_shovel" -> p.isCrouching() ? 10 : 0;
            case "inferno_blade" -> 12;
            case "frost_blade" -> 15;
            case "soul_reaver" -> 10;
            case "dragon_blade" -> 6;
            case "wanderer_boomerang" -> 4;
            case "wind_staff" -> 6;
            case "time_stop_watch" -> 30;
            case "teleport_crystal" -> 5;
            case "gravity_sphere" -> 15;
            case "repulsion_sphere" -> 10;
            case "hourglass" -> 20;
            case "deception_mirror" -> 30;
            case "instability_cube" -> 20;
            case "rebirth_crystal" -> 10;
            case "invisibility_rune" -> 45;
            case "hunter_compass" -> 10;
            case "treasure_compass" -> 20;
            case "traveler_backpack", "endless_flask" -> 1;
            default -> 0;
        };
        if (seconds == 0) return false;
        String key = p.getUUID() + what;
        long left = COOLDOWN.getOrDefault(key, 0L) - level.getGameTime();
        if (left > 0) {
            p.sendSystemMessage(Component.translatable("§7Перезарядка: %s с", (left / 20 + 1)));
            return true;
        }
        COOLDOWN.put(key, level.getGameTime() + Math.round(seconds * 20 * cooldownFactor(p)));

        switch (what) {
            case "earthquake_shovel" -> {
                for (Mob m : foes(p, p, 6.0)) {
                    magic(p, m, 6.0F);
                    push(m, p.position(), 1.1, 0.6);
                }
                burst(level, p, ParticleTypes.CLOUD, 3.0);
            }
            case "inferno_blade" -> {
                for (Mob m : foes(p, p, 5.0)) {
                    m.igniteForSeconds(6);
                    magic(p, m, 5.0F);
                }
                burst(level, p, ParticleTypes.FLAME, 2.5);
            }
            case "frost_blade" -> {
                for (Mob m : foes(p, p, 7.0)) {
                    effect(m, MobEffects.SLOWNESS, 100, 4);
                    magic(p, m, 4.0F);
                }
                burst(level, p, ParticleTypes.CLOUD, 3.5);
            }
            case "soul_reaver" -> {
                Integer souls = COUNTER.remove(p.getUUID() + "souls");
                float damage = 4.0F + 3.0F * (souls == null ? 0 : souls);
                for (Mob m : foes(p, p, 7.0)) magic(p, m, damage);
                burst(level, p, ParticleTypes.PORTAL, 3.5);
            }
            case "dragon_blade" -> fireball(p, level);
            case "time_stop_watch" -> {
                for (Mob m : foes(p, p, 12.0)) {
                    effect(m, MobEffects.SLOWNESS, 160, 6);
                    effect(m, MobEffects.WEAKNESS, 160, 1);
                }
                burst(level, p, ParticleTypes.END_ROD, 4.0);
            }
            case "teleport_crystal" -> dash(p, level);
            case "gravity_sphere" -> {
                Vec3 center = p.position().add(p.getLookAngle().scale(6.0));
                for (Mob m : foes(p, p, 14.0)) {
                    Vec3 d = center.subtract(m.position());
                    if (d.lengthSqr() > 0.25) m.push(d.normalize().x * 1.2, 0.35, d.normalize().z * 1.2);
                }
                level.sendParticles(ParticleTypes.PORTAL, center.x, center.y + 1.0, center.z, 60, 1.0, 1.0, 1.0, 0.3);
            }
            case "repulsion_sphere" -> {
                for (Mob m : foes(p, p, 8.0)) push(m, p.position(), 2.0, 0.6);
                burst(level, p, ParticleTypes.CLOUD, 3.0);
            }
            case "hourglass" -> hourglass(p, level);
            case "deception_mirror" -> {
                Gadgets.decoy(level, p, p.position());
                effect(p, MobEffects.INVISIBILITY, 120, 0);
                burst(level, p, ParticleTypes.LARGE_SMOKE, 0.6);
            }
            case "instability_cube" -> randomEffect(p, level);
            case "rebirth_crystal" -> rebirth(p);
            case "invisibility_rune" -> {
                effect(p, MobEffects.INVISIBILITY, 300, 0);
                for (Mob m : foes(p, p, 24.0)) {
                    if (m.getTarget() == p) m.setTarget(null);
                }
            }
            case "hunter_compass" -> findMob(p);
            case "treasure_compass" -> findChest(p, level);
            case "traveler_backpack" -> {
                ItemStack bag = Artifacts.id(p.getMainHandItem()).equals(what) ? p.getMainHandItem() : p.getOffhandItem();
                Backpack.open(p, bag);
            }
            case "endless_flask" -> flask(p, level);
            case "wanderer_boomerang" -> boomerang(p, level);
            case "wind_staff" -> {
                Vec3 look = p.getLookAngle();
                for (Mob m : foes(p, p, 8.0)) {
                    if (m.position().subtract(p.position()).normalize().dot(look) < 0.5) continue;
                    magic(p, m, 3.0F);
                    push(m, p.position(), 1.8, 0.5);
                }
                for (int i = 2; i <= 8; i++) {
                    level.sendParticles(ParticleTypes.CLOUD, p.getX() + look.x * i, p.getY() + 1.4 + look.y * i,
                            p.getZ() + look.z * i, 8, 0.4, 0.3, 0.4, 0.02);
                }
            }
            default -> { }
        }
        level.playSound(null, p.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.3F, 1.6F);
        return true;
    }

    /** Бумеранг бьёт всех на пути туда и обратно и из руки не пропадает. */
    private static void boomerang(ServerPlayer p, ServerLevel level) {
        Vec3 look = p.getLookAngle();
        Vec3 from = p.position().add(0, 1.4, 0);
        for (Mob m : foes(p, p, 12.0)) {
            Vec3 to = m.position().add(0, 1.0, 0).subtract(from);
            double along = to.dot(look);
            if (along > 0 && along <= 10 && to.subtract(look.scale(along)).length() < 1.5 && p.hasLineOfSight(m)) {
                magic(p, m, 8.0F);
            }
        }
        for (int i = 1; i <= 10; i++) {
            Vec3 at = from.add(look.scale(i));
            level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 4, 0.2, 0.1, 0.2, 0.01);
        }
    }

    /** Из ProjectileMixin: стрела лука призрака прошла в стену и бьёт первого врага за ней. */
    public static boolean ghostArrow(ServerLevel level, ServerPlayer p, ItemStack bow, Vec3 start, Vec3 motion) {
        if (!enabled() || !Artifacts.id(bow).equals("ghost_bow")) return false;
        Vec3 dir = motion.normalize();
        for (double d = 0.5; d <= 12.0; d += 0.5) {
            Vec3 at = start.add(dir.scale(d));
            level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 1, 0.0, 0.0, 0.0, 0.0);
            List<Mob> found = level.getEntitiesOfClass(Mob.class, new AABB(at, at).inflate(0.5),
                    m -> m instanceof Enemy && m.isAlive());
            if (!found.isEmpty()) {
                magic(p, found.get(0), 8.0F);
                break;
            }
        }
        return true;
    }

    /** Огненный снаряд: летит по взгляду до первого врага или стены. */
    private static void fireball(ServerPlayer p, ServerLevel level) {
        Vec3 look = p.getLookAngle();
        Vec3 from = p.position().add(0, 1.5, 0);
        for (int i = 1; i <= 24; i++) {
            Vec3 at = from.add(look.scale(i));
            BlockPos pos = BlockPos.containing(at);
            if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) return;
            level.sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 6, 0.15, 0.15, 0.15, 0.01);
            for (Mob m : foes(p, p, 26.0)) {
                if (!m.getBoundingBox().inflate(0.5).contains(at)) continue;
                for (Mob other : foes(p, m, 2.5)) {
                    other.igniteForSeconds(5);
                    magic(p, other, 9.0F);
                }
                return;
            }
        }
    }

    private static void hit(ServerPlayer p, Mob m, DamageSource source) {
        // дополнительный урон наших предметов идёт магией и сюда повторно не попадает
        if (source.is(DamageTypes.INDIRECT_MAGIC) || source.getDirectEntity() != p
                || !(p.level() instanceof ServerLevel level)) return;
        String weapon = Artifacts.id(source.getWeaponItem());
        switch (weapon) {
            case "inferno_blade" -> m.igniteForSeconds(4);
            case "blood_blade" -> {
                if (p.getHealth() > 2.0F && !p.isCreative()) p.setHealth(p.getHealth() - 1.0F);
            }
            case "storm_katana" -> {
                if (COUNTER.merge(p.getUUID() + "katana", 1, Integer::sum) >= 5) {
                    COUNTER.remove(p.getUUID() + "katana");
                    Artifacts.lightning(p, level, m);
                }
            }
            case "colossus_sword" -> {
                if (!ready(p, weapon, 20)) return;
                for (Mob other : foes(p, m, 3.0)) {
                    if (other != m) magic(p, other, 6.0F);
                }
                burst(level, m, ParticleTypes.CLOUD, 1.5);
            }
            case "titan_hammer" -> {
                if (!ready(p, weapon, 60)) return;
                for (Mob other : foes(p, m, 5.0)) {
                    if (other != m) magic(p, other, 5.0F);
                    push(other, p.position(), 1.2, 0.5);
                }
                burst(level, m, ParticleTypes.CLOUD, 2.5);
            }
            case "thunder_hammer" -> {
                if (!ready(p, weapon, 100)) return;
                for (Mob other : foes(p, m, 4.0)) {
                    if (other != m) magic(p, other, 8.0F);
                }
                Artifacts.lightning(p, level, m);
            }
            case "storm_pickaxe" -> zap(p, level);
            case "poison_dagger" -> {
                effect(m, MobEffects.POISON, 100, 1);
                if (m.isInvertedHealAndHarm()) effect(m, MobEffects.WITHER, 100, 0); // нежить яда не боится
            }
            default -> { }
        }
    }

    private static void zap(ServerPlayer p, ServerLevel level) {
        List<Mob> mobs = foes(p, p, 5.0);
        if (mobs.isEmpty() || !ready(p, "storm_pickaxe", 100)) return;
        for (Mob m : mobs) {
            magic(p, m, 5.0F);
            burst(level, m, ParticleTypes.END_ROD, 0.3);
        }
    }

    private static void killed(ServerPlayer p, DamageSource source) {
        int shadow = pieces(p, "shadow_armor");
        if (shadow >= 2) effect(p, MobEffects.INVISIBILITY, 40 * shadow, 0);
        if (holds(p, "luck_amulet") && p.getRandom().nextFloat() < 0.08F) {
            Loot.giveOneOf(p, "minecraft:emerald:2", "minecraft:gold_ingot:2", "minecraft:diamond:1",
                    "minecraft:golden_apple:1");
        }
        switch (Artifacts.id(source.getWeaponItem())) {
            case "void_sword" -> p.heal(4.0F);
            case "soul_reaver" -> COUNTER.merge(p.getUUID() + "souls", 1, (a, b) -> Math.min(MAX_SOULS, a + b));
            default -> { }
        }
    }

    private static boolean isOre(BlockState state) {
        String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        return path.endsWith("_ore") || path.equals("ancient_debris");
    }

    private static void mined(ServerPlayer p, ServerLevel level, BlockPos pos, BlockState state) {
        ItemStack tool = p.getMainHandItem();
        boolean natural = !PlacedOres.placed(level, pos);
        switch (Artifacts.id(tool)) {
            case "crystal_pickaxe" -> {
                if (!natural || !isOre(state) || p.getRandom().nextFloat() >= 0.15F) return;
                for (ItemStack drop : Block.getDrops(state, level, pos, null, p, tool)) {
                    // с шёлковым касанием выпадает сам блок: его не удваиваем, иначе бесконечная руда
                    if (drop.getItem() != state.getBlock().asItem()) Block.popResource(level, pos, drop);
                }
            }
            case "golden_luck_pickaxe" -> {
                if (!natural || !isOre(state) || p.getRandom().nextFloat() >= 0.2F) return;
                Loot.giveOneOf(p, "minecraft:raw_iron:1", "minecraft:raw_iron:1", "minecraft:raw_gold:1",
                        "minecraft:lapis_lazuli:2", "minecraft:redstone:2", "minecraft:diamond:1");
            }
            case "emerald_pickaxe" -> {
                if (p.getRandom().nextFloat() < 0.1F) tool.setDamageValue(Math.max(0, tool.getDamageValue() - 8));
            }
            case "rune_pickaxe" -> {
                if (natural && isOre(state)) ExperienceOrb.award(level, Vec3.atCenterOf(pos), 3 + p.getRandom().nextInt(4));
            }
            case "storm_pickaxe" -> zap(p, level);
            case "destroyer_pickaxe" -> {
                if (p.isCrouching()) square(p, level, pos);
            }
            default -> { }
        }
    }

    /** 3×3 в плоскости, на которую смотрит игрок. Блоки с содержимым и неразрушимые не трогаются. */
    private static void square(ServerPlayer p, ServerLevel level, BlockPos center) {
        ItemStack tool = p.getMainHandItem();
        Vec3 look = p.getLookAngle();
        for (int a = -1; a <= 1; a++) {
            for (int b = -1; b <= 1; b++) {
                if (a == 0 && b == 0) continue;
                BlockPos pos = Math.abs(look.y) > 0.7 ? center.offset(a, 0, b)
                        : Math.abs(look.x) > Math.abs(look.z) ? center.offset(0, a, b) : center.offset(a, b, 0);
                BlockState state = level.getBlockState(pos);
                float hardness = state.getDestroySpeed(level, pos);
                if (tool.isEmpty() || state.isAir() || state.hasBlockEntity() || hardness < 0 || hardness >= 50
                        || !tool.isCorrectToolForDrops(state)) continue;
                Block.dropResources(state, level, pos, null, p, tool);
                level.removeBlock(pos, false);
                tool.hurtAndBreak(1, p, EquipmentSlot.MAINHAND);
            }
        }
    }
}
