package dev.tacticalmobs.content;

import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.event.BloodMoon;
import dev.tacticalmobs.util.Ids;
import dev.tacticalmobs.util.MobUtil;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Способности «100 крафтов», этап 4 (№76–100). */
public final class CraftsStage4 {
    private static final String BELL_TAG = "tm_cursed_bell";
    private static final Map<String, Long> COOLDOWN = new HashMap<>();
    /** Здоровье и еда за последние 10 секунд (для сферы времени). */
    private record Snapshot(float health, int food, float saturation) {}
    private static final Map<UUID, Deque<Snapshot>> HISTORY = new HashMap<>();
    /** Временный помощник или следующий за игроком крипер. */
    private record Follower(Mob mob, UUID owner, long until, boolean chicken) {}
    private static final Map<UUID, Follower> FOLLOWERS = new HashMap<>();
    private static final Map<UUID, UUID> LOOKED_AT = new HashMap<>();

    private CraftsStage4() {}

    private static boolean enabled() {
        return TacticalConfig.get().content.artifacts;
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> {
            for (Follower f : FOLLOWERS.values()) {
                if (f.chicken()) f.mob().discard();
            }
            FOLLOWERS.clear();
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            COOLDOWN.clear();
            HISTORY.clear();
            LOOKED_AT.clear();
        });
        ServerTickEvents.END_SERVER_TICK.register(CraftsStage4::tick);
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (!enabled() || !(player instanceof ServerPlayer p) || !(level instanceof ServerLevel sl)) {
                return InteractionResult.PASS;
            }
            ItemStack stack = p.getItemInHand(hand);
            String what = Artifacts.id(stack);
            if (what.equals("chaos_fishing_rod")) {
                weirdCatch(p);
                return InteractionResult.PASS; // сама рыбалка остаётся ванильной
            }
            return use(p, sl, stack, what) ? InteractionResult.SUCCESS : InteractionResult.PASS;
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
                !(enabled() && entity instanceof ServerPlayer p && blocks(p, source, amount)));
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
            if (enabled() && entity instanceof ServerPlayer p && source.is(DamageTypeTags.IS_FALL)
                    && worn(p, EquipmentSlot.FEET).equals("thunderstep_boots")
                    && p.level() instanceof ServerLevel level) {
                for (Mob m : foes(p, p, 6.0)) {
                    magic(p, m, 4.0F + taken);
                    push(m, p.position(), 1.2, 0.5);
                }
                burst(level, p, ParticleTypes.CLOUD, 3.0);
            }
        });
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) ->
                !(enabled() && entity instanceof ServerPlayer p && saved(p, source)));
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (enabled() && entity instanceof Mob m && source.getEntity() instanceof ServerPlayer p
                    && m.removeTag(BELL_TAG)) {
                Loot.giveOneOf(p, "minecraft:emerald:1", "minecraft:iron_ingot:2", "minecraft:gold_ingot:1",
                        "minecraft:experience_bottle:2", "minecraft:diamond:1");
            }
        });
    }

    /** Множитель получаемого урона; вызывается из Crafts100.damageMultiplier. */
    static float incoming(ServerPlayer p, DamageSource source) {
        return source.is(DamageTypeTags.IS_FALL) && holds(p, "wanderer_cloak") ? 0.5F : 1.0F;
    }

    private static String worn(ServerPlayer p, EquipmentSlot slot) {
        return Artifacts.id(p.getItemBySlot(slot));
    }

    private static boolean holds(ServerPlayer p, String what) {
        return Artifacts.id(p.getOffhandItem()).equals(what);
    }

    private static boolean ready(ServerPlayer p, String what, int ticks) {
        String key = p.getUUID() + what;
        long now = p.level().getGameTime();
        if (now < COOLDOWN.getOrDefault(key, 0L)) return false;
        COOLDOWN.put(key, now + ticks);
        return true;
    }

    private static void effect(LivingEntity e, Holder<MobEffect> effect, int ticks, int amplifier) {
        e.addEffect(new MobEffectInstance(effect, ticks, amplifier));
    }

    private static void passive(ServerPlayer p, Holder<MobEffect> effect, int amplifier) {
        p.addEffect(new MobEffectInstance(effect, 300, amplifier, true, false));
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

    private static void say(ServerPlayer p, Component text) {
        p.sendSystemMessage(Component.empty().append(text).withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    private static Mob spawn(ServerLevel level, String type, BlockPos pos) {
        var kind = BuiltInRegistries.ENTITY_TYPE.getOptional(Ids.parse("minecraft:" + type)).orElse(null);
        if (kind == null) return null;
        Entity e = kind.spawn(level, pos, EntitySpawnReason.EVENT);
        return e instanceof Mob m ? m : null;
    }

    private static boolean free(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                && level.getBlockState(pos).getFluidState().isEmpty();
    }

    // ---------------------------------------------------------------- щит и тотем

    private static boolean blocks(ServerPlayer p, DamageSource source, float amount) {
        if (amount < 8.0F || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        boolean shield = holds(p, "eternity_shield") || Artifacts.id(p.getMainHandItem()).equals("eternity_shield");
        if (!shield || !ready(p, "eternity_shield", 300)) return false;
        p.level().playSound(null, p.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.6F, 1.2F);
        say(p, Component.translatable("Щит вечности погасил удар. Перезарядка 15 с."));
        return true;
    }

    private static boolean saved(ServerPlayer p, DamageSource source) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || !holds(p, "absolute_totem")
                || !DeathSaves.available(p) || !ready(p, "absolute_totem", 12000)) return false;
        DeathSaves.used(p);
        p.setHealth(p.getMaxHealth());
        p.clearFire();
        effect(p, MobEffects.ABSORPTION, 600, 3);
        effect(p, MobEffects.REGENERATION, 300, 2);
        for (Mob m : foes(p, p, 8.0)) push(m, p.position(), 2.0, 0.6);
        p.sendSystemMessage(Component.translatable("§6Абсолютный тотем спас тебя! Снова через 10 минут."));
        return true;
    }

    // ---------------------------------------------------------------- пассивные

    private static void tick(MinecraftServer server) {
        int t = server.getTickCount();
        if (t % 5 != 0 || !enabled()) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.isSpectator() || !p.isAlive()) continue;
            fast(p);
            if (t % 20 == 0) slow(p);
        }
        if (t % 20 == 0) followers(server);
    }

    /** Раз в четверть секунды: то, что должно откликаться быстро. */
    private static void fast(ServerPlayer p) {
        if (worn(p, EquipmentSlot.FEET).equals("magnetic_boot") && !p.isCrouching()) {
            Vec3 to = p.position().add(0, 0.5, 0);
            for (ItemEntity item : p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(8.0),
                    e -> e.isAlive() && !e.hasPickUpDelay())) {
                Vec3 d = to.subtract(item.position());
                if (d.lengthSqr() > 1.0) item.setDeltaMovement(d.normalize().scale(0.45));
            }
        }
        if (worn(p, EquipmentSlot.CHEST).equals("phoenix_wings") && p.isCrouching() && p.onGround()
                && p.level() instanceof ServerLevel level && ready(p, "phoenix_wings", 600)) {
            effect(p, MobEffects.LEVITATION, 40, 9);
            effect(p, MobEffects.SLOW_FALLING, 300, 0);
            burst(level, p, ParticleTypes.FLAME, 1.0);
            say(p, Component.translatable("Крылья феникса! В воздухе нажми прыжок, чтобы планировать."));
        }
    }

    private static void slow(ServerPlayer p) {
        String head = worn(p, EquipmentSlot.HEAD);
        if (worn(p, EquipmentSlot.FEET).equals("jumper_boots")) passive(p, MobEffects.JUMP_BOOST, 2);
        if (head.equals("underwater_rebreather")) passive(p, MobEffects.WATER_BREATHING, 0);
        if (head.equals("hunter_mask")) showHealth(p);
        if (head.equals("bad_luck_hat") && ready(p, "bad_luck_hat", 600)) luck(p);
        if (head.equals("villager_mask")) {
            passive(p, MobEffects.HERO_OF_THE_VILLAGE, 0);
            for (Mob m : foes(p, p, 32.0)) {
                if (m.getTarget() == p && m.distanceToSqr(p) > 64.0) m.setTarget(null);
            }
        }
        if (head.equals("overlord_crown")) {
            for (Mob pet : p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(24.0),
                    m -> m instanceof TamableAnimal tame && tame.getOwner() == p)) {
                effect(pet, MobEffects.STRENGTH, 60, 1);
                effect(pet, MobEffects.RESISTANCE, 60, 1);
                effect(pet, MobEffects.REGENERATION, 60, 0);
            }
        }
        dragonHeart(p);
        if (holds(p, "absolute_totem")) {
            passive(p, MobEffects.RESISTANCE, 1);
            passive(p, MobEffects.FIRE_RESISTANCE, 0);
            passive(p, MobEffects.WATER_BREATHING, 0);
            passive(p, MobEffects.REGENERATION, 0);
        }
        if (holds(p, "time_sphere") || Artifacts.id(p.getMainHandItem()).equals("time_sphere")) {
            var history = HISTORY.computeIfAbsent(p.getUUID(), k -> new ArrayDeque<>());
            var food = p.getFoodData();
            history.addLast(new Snapshot(p.getHealth(), food.getFoodLevel(), food.getSaturationLevel()));
            while (history.size() > 10) history.removeFirst();
        } else {
            HISTORY.remove(p.getUUID());
        }
    }

    private static void dragonHeart(ServerPlayer p) {
        AttributeInstance inst = p.getAttribute(Attributes.MAX_HEALTH);
        if (inst == null) return;
        var id = Ids.of("tacticalmobs", "dragon_heart");
        boolean want = holds(p, "dragon_heart");
        // модификатор переставляется только при смене состояния, иначе здоровье прыгало бы
        if (want == (inst.getModifier(id) != null)) return;
        if (want) inst.addTransientModifier(new AttributeModifier(id, 10.0, AttributeModifier.Operation.ADD_VALUE));
        else {
            inst.removeModifier(id);
            if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
        }
    }

    private static void showHealth(ServerPlayer p) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        Mob best = null;
        for (Mob m : p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(24.0), Mob::isAlive)) {
            if (m.getBoundingBox().getCenter().subtract(eye).normalize().dot(look) < 0.98 || !p.hasLineOfSight(m)) continue;
            if (best == null || m.distanceToSqr(p) < best.distanceToSqr(p)) best = m;
        }
        // сообщение только при смене цели, чтобы не засорять чат
        if (best != null && !best.getUUID().equals(LOOKED_AT.put(p.getUUID(), best.getUUID()))) {
            say(p, Component.literal(best.getName().getString() + ": §c" + Math.round(best.getHealth()) + "/"
                    + Math.round(best.getMaxHealth()) + " ❤"));
        }
    }

    private static void luck(ServerPlayer p) {
        switch (p.getRandom().nextInt(6)) {
            case 0 -> effect(p, MobEffects.LUCK, 400, 1);
            case 1 -> effect(p, MobEffects.HASTE, 400, 1);
            case 2 -> effect(p, MobEffects.STRENGTH, 300, 0);
            case 3 -> effect(p, MobEffects.UNLUCK, 400, 0);
            case 4 -> effect(p, MobEffects.SLOWNESS, 200, 1);
            default -> effect(p, MobEffects.BLINDNESS, 80, 0);
        }
    }

    private static void followers(MinecraftServer server) {
        for (Iterator<Follower> it = FOLLOWERS.values().iterator(); it.hasNext(); ) {
            Follower f = it.next();
            Mob m = f.mob();
            ServerPlayer p = server.getPlayerList().getPlayer(f.owner());
            if (p == null || !m.isAlive() || m.level() != p.level() || p.level().getGameTime() >= f.until()) {
                if (f.chicken()) m.discard();
                it.remove();
                continue;
            }
            if (f.chicken()) {
                List<Mob> near = foes(p, m, 4.0);
                if (!near.isEmpty()) magic(p, near.get(0), 4.0F);
                m.getNavigation().moveTo(near.isEmpty() ? p : near.get(0), 1.6);
            } else {
                m.setTarget(null);
                m.getNavigation().moveTo(p, 1.0);
            }
        }
    }

    // ---------------------------------------------------------------- по ПКМ

    private static boolean use(ServerPlayer p, ServerLevel level, ItemStack stack, String what) {
        int seconds = switch (what) {
            case "potato_cannon" -> 1;
            case "chicken_staff" -> 60;
            case "apocalypse_horn" -> 120;
            case "creeper_remote" -> 30;
            case "cursed_bell" -> 600;
            case "surprise_bag" -> 1;
            case "excalibur" -> 10;
            case "time_sphere" -> 60;
            case "cataclysm_staff" -> 12;
            case "dimension_blade" -> 8;
            case "cosmos_shard" -> 600;
            default -> 0;
        };
        if (seconds == 0) return false;
        String key = p.getUUID() + what;
        long left = COOLDOWN.getOrDefault(key, 0L) - level.getGameTime();
        if (left > 0) {
            say(p, Component.translatable("Перезарядка: %s с", (left / 20 + 1)));
            return true;
        }
        boolean done = switch (what) {
            case "potato_cannon" -> potato(p, level);
            case "chicken_staff" -> chicken(p, level);
            case "apocalypse_horn" -> horn(p);
            case "creeper_remote" -> creepers(p, level);
            case "cursed_bell" -> bell(p, level);
            case "surprise_bag" -> bag(p, stack);
            case "excalibur" -> wave(p, level);
            case "time_sphere" -> rewind(p);
            case "cataclysm_staff" -> cataclysm(p, level);
            case "dimension_blade" -> rift(p, level);
            case "cosmos_shard" -> cosmos(p, level);
            default -> false;
        };
        // неудачная попытка (нет картошки, некого звать) перезарядку не тратит
        if (done) {
            COOLDOWN.put(key, level.getGameTime() + Math.round(seconds * 20 * Crafts100.cooldownFactor(p)));
            level.playSound(null, p.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.3F, 1.6F);
        }
        return true;
    }

    /** Первый враг на линии взгляда; частицы отмечают полёт. */
    private static boolean potato(ServerPlayer p, ServerLevel level) {
        if (!p.isCreative()) {
            var item = Loot.item("minecraft:potato");
            var inv = p.getInventory();
            boolean took = false;
            for (int i = 0; i < inv.getContainerSize() && !took; i++) {
                ItemStack s = inv.getItem(i);
                if (s.getItem() == item && Artifacts.id(s).isEmpty()) {
                    s.shrink(1);
                    took = true;
                }
            }
            if (!took) {
                say(p, Component.translatable("Нужна картошка."));
                return false;
            }
        }
        Vec3 from = p.getEyePosition(), look = p.getLookAngle();
        for (double d = 1.0; d <= 24.0; d += 0.5) {
            Vec3 at = from.add(look.scale(d));
            BlockPos pos = BlockPos.containing(at);
            if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) break;
            level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 2, 0.05, 0.05, 0.05, 0.0);
            for (Mob m : foes(p, p, 26.0)) {
                if (!m.getBoundingBox().inflate(0.3).contains(at)) continue;
                magic(p, m, 7.0F);
                push(m, p.position(), 0.8, 0.3);
                return true;
            }
        }
        return true;
    }

    private static boolean chicken(ServerPlayer p, ServerLevel level) {
        Mob m = spawn(level, "chicken", p.blockPosition());
        if (m == null) return false;
        FOLLOWERS.put(m.getUUID(), new Follower(m, p.getUUID(), level.getGameTime() + 600, true));
        return true;
    }

    private static boolean horn(ServerPlayer p) {
        List<Mob> mobs = foes(p, p, 48.0);
        for (Mob m : mobs) {
            if (Foes.isBoss(m)) continue;
            m.setTarget(p);
            m.getNavigation().moveTo(p, 1.2);
            effect(m, MobEffects.GLOWING, 300, 0);
        }
        say(p, mobs.isEmpty() ? Component.translatable("Никто не отозвался.") : Component.translatable("На зов идут: %s", mobs.size()));
        return !mobs.isEmpty();
    }

    private static boolean creepers(ServerPlayer p, ServerLevel level) {
        int n = 0;
        for (Mob m : foes(p, p, 24.0)) {
            if (!MobUtil.isType(m, "minecraft:creeper")) continue;
            FOLLOWERS.put(m.getUUID(), new Follower(m, p.getUUID(), level.getGameTime() + 300, false));
            n++;
        }
        say(p, n == 0 ? Component.translatable("Криперов рядом нет.") : Component.translatable("Криперов на связи: %s. Не подпускай их вплотную.", n));
        return n > 0;
    }

    private static boolean bell(ServerPlayer p, ServerLevel level) {
        int spawned = 0;
        for (int i = 0; i < 40 && spawned < 6; i++) {
            BlockPos base = p.blockPosition().offset(p.getRandom().nextInt(17) - 8, 0, p.getRandom().nextInt(17) - 8);
            if (base.distSqr(p.blockPosition()) < 16) continue;
            for (int dy = 2; dy >= -3; dy--) {
                BlockPos pos = base.above(dy);
                if (!free(level, pos) || !free(level, pos.above()) || free(level, pos.below())) continue;
                Mob m = spawn(level, spawned % 3 == 2 ? "skeleton" : "zombie", pos);
                if (m != null) {
                    m.addTag(BELL_TAG);
                    m.setTarget(p);
                    spawned++;
                }
                break;
            }
        }
        say(p, spawned == 0 ? Component.translatable("Здесь некому явиться.") : Component.translatable("Колокольчик зазвенел: идут %s", spawned));
        return spawned > 0;
    }

    private static boolean bag(ServerPlayer p, ItemStack stack) {
        if (!p.isCreative()) stack.shrink(1);
        Loot.giveOneOf(p, "minecraft:diamond:2", "minecraft:emerald:5", "minecraft:golden_apple:2",
                "minecraft:ender_pearl:3", "minecraft:experience_bottle:8", "minecraft:iron_ingot:8",
                "minecraft:cookie:16", "minecraft:dirt:1", "minecraft:poisonous_potato:1", "minecraft:name_tag:1");
        return true;
    }

    private static boolean wave(ServerPlayer p, ServerLevel level) {
        Vec3 look = p.getLookAngle();
        for (Mob m : foes(p, p, 12.0)) {
            if (m.position().subtract(p.position()).normalize().dot(look) < 0.6) continue;
            magic(p, m, 14.0F);
            push(m, p.position(), 1.4, 0.4);
        }
        for (int i = 2; i <= 12; i++) {
            Vec3 at = p.getEyePosition().add(look.scale(i));
            level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 10, i * 0.12, 0.2, i * 0.12, 0.02);
        }
        return true;
    }

    private static boolean rewind(ServerPlayer p) {
        var history = HISTORY.get(p.getUUID());
        if (history == null || history.size() < 2) {
            say(p, Component.translatable("Сфера ещё не запомнила прошлое, подержи её в руке."));
            return false;
        }
        Snapshot old = history.peekFirst();
        // только в плюс: откат не должен отнимать здоровье или еду
        p.setHealth(Math.min(p.getMaxHealth(), Math.max(p.getHealth(), old.health())));
        var food = p.getFoodData();
        food.setFoodLevel(Math.max(food.getFoodLevel(), old.food()));
        food.setSaturation(Math.max(food.getSaturationLevel(), old.saturation()));
        history.clear();
        return true;
    }

    private static boolean cataclysm(ServerPlayer p, ServerLevel level) {
        Vec3 at = p.pick(24.0, 1.0F, false).getLocation();
        List<Mob> mobs = level.getEntitiesOfClass(Mob.class, new net.minecraft.world.phys.AABB(at, at).inflate(5.0),
                m -> m instanceof Enemy && m.isAlive());
        int element = p.getRandom().nextInt(3);
        for (Mob m : mobs) {
            if (element == 0) {
                m.igniteForSeconds(8);
                magic(p, m, 10.0F);
            } else if (element == 1) {
                effect(m, MobEffects.SLOWNESS, 140, 5);
                magic(p, m, 8.0F);
            } else {
                Artifacts.lightning(p, level, m);
            }
        }
        var particle = element == 0 ? ParticleTypes.FLAME : element == 1 ? ParticleTypes.CLOUD : ParticleTypes.END_ROD;
        level.sendParticles(particle, at.x, at.y + 0.5, at.z, 150, 2.5, 1.0, 2.5, 0.05);
        return true;
    }

    /** Рывок по взгляду до 10 блоков, враги вдоль пути получают урон. */
    private static boolean rift(ServerPlayer p, ServerLevel level) {
        Vec3 look = p.getLookAngle(), from = p.position();
        BlockPos best = null;
        for (int d = 1; d <= 10; d++) {
            BlockPos to = BlockPos.containing(from.x + look.x * d, from.y + look.y * d, from.z + look.z * d);
            if (!free(level, to) || !free(level, to.above())) break;
            best = to;
        }
        if (best == null) {
            say(p, Component.translatable("Впереди стена."));
            return false;
        }
        Vec3 end = new Vec3(best.getX() + 0.5, best.getY(), best.getZ() + 0.5);
        Vec3 path = end.subtract(from);
        for (Mob m : foes(p, p, 12.0)) {
            Vec3 rel = m.position().subtract(from);
            double k = Math.max(0.0, Math.min(1.0, rel.dot(path) / Math.max(0.01, path.lengthSqr())));
            if (rel.subtract(path.scale(k)).length() < 2.0) magic(p, m, 12.0F);
        }
        for (int i = 0; i <= 20; i++) {
            Vec3 at = from.add(path.scale(i / 20.0));
            level.sendParticles(ParticleTypes.PORTAL, at.x, at.y + 1.0, at.z, 10, 0.3, 0.6, 0.3, 0.3);
        }
        p.stopRiding();
        p.teleportTo(end.x, end.y, end.z);
        p.fallDistance = 0;
        return true;
    }

    private static boolean cosmos(ServerPlayer p, ServerLevel level) {
        MinecraftServer server = level.getServer();
        if (level != server.overworld()) {
            say(p, Component.translatable("Осколок работает только в Верхнем мире."));
            return false;
        }
        String command;
        if (p.isCrouching()) {
            // нельзя перемотать кровавую ночь вместе с её боссом
            if (BloodMoon.active()) {
                say(p, Component.translatable("Кровавая луна не даёт менять время."));
                return false;
            }
            long tod = Math.floorMod(level.getOverworldClockTime(), 24000L);
            command = tod < 12000 ? "time set night" : "time set day";
        } else {
            command = level.isRaining() ? "weather clear" : "weather rain";
        }
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
        return true;
    }

    /** Улов удочки хаоса: поплавок должен пролежать в воде не меньше 5 секунд. */
    private static void weirdCatch(ServerPlayer p) {
        var hook = p.fishing;
        if (hook == null || !hook.isInWater() || hook.tickCount < 100 || !ready(p, "chaos_fishing_rod", 400)) return;
        Loot.giveOneOf(p, "minecraft:slime_ball:3", "minecraft:ender_pearl:1", "minecraft:tnt:1",
                "minecraft:emerald:2", "minecraft:cake:1", "minecraft:bone:5", "minecraft:diamond:1");
    }
}
