package dev.tacticalmobs.event;

import dev.tacticalmobs.util.Lang;
import dev.tacticalmobs.config.Reward;
import dev.tacticalmobs.TacticalMobs;
import dev.tacticalmobs.ai.MobBrain;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.util.Ids;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Дополнения кровавой ночи: закат-предупреждение, звуки, красные частицы, пульсирующая тьма, лужи крови,
 * воскрешение мобов, награда на рассвете и нарастание от ночи к ночи.
 *
 * Оптимизация: всё работает от общего секундного тика BloodMoon (раз в 20 тиков), частицы и эффекты только
 * для игроков под открытым небом, число луж и очередь воскрешений ограничены, счётчик ночей живёт в памяти
 * и пишется в файл один раз за ночь (на рассвете), никакого сканирования мира здесь нет.
 */
public final class BloodNightExtras {
    private BloodNightExtras() {}

    private static final long NIGHT_START = 13000L;
    private static final long NIGHT_END = 23000L;

    private record Puddle(BlockPos pos, long until) {}
    private record Rise(BlockPos pos, EntityType<?> type, long due) {}

    private static final List<Puddle> PUDDLES = new ArrayList<>();
    private static final List<Rise> RISES = new ArrayList<>();
    private static final Set<UUID> RISEN = new HashSet<>();
    private static final Set<UUID> DIED_TONIGHT = new HashSet<>();

    private static boolean duskDone;
    private static boolean loaded;
    private static int nights;

    public static void register() {
        ServerLivingEntityEvents.AFTER_DEATH.register(BloodNightExtras::onDeath);
    }

    /** Сброс временного состояния ночи (счётчик ночей не трогаем). */
    public static void reset() {
        PUDDLES.clear();
        RISES.clear();
        RISEN.clear();
        DIED_TONIGHT.clear();
    }

    // ------------------------------------------------------------------ нарастание от ночи к ночи

    /** Множитель силы ночи: 1 + пережитые ночи * perNight, не больше maxFactor. */
    public static double factor() {
        var b = TacticalConfig.get().bloodMoon;
        if (!b.escalate) return 1.0;
        ensureLoaded();
        return Math.min(b.escalateMaxFactor, 1.0 + nights * b.escalatePerNight);
    }

    /** Прибавка к минимальному уровню агрессии: +1 за каждые levelEveryNights ночей. */
    public static int bonusLevel() {
        var b = TacticalConfig.get().bloodMoon;
        if (!b.escalate || b.escalateLevelEveryNights <= 0) return 0;
        ensureLoaded();
        return nights / b.escalateLevelEveryNights;
    }

    public static int nights() {
        ensureLoaded();
        return nights;
    }

    private static final String STATE_FILE = "tacticalmobs-bloodnights.txt";

    /** Счётчик у каждого мира свой и лежит в папке сохранения. */
    private static Path stateFile(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve(STATE_FILE);
    }

    /** Забыть счётчик при остановке сервера: следующий мир прочитает свой. */
    public static void unload() {
        loaded = false;
        nights = 0;
    }

    private static void ensureLoaded() {
        MinecraftServer server = TacticalMobs.server();
        if (loaded || server == null) return;
        loaded = true;
        try {
            Path p = stateFile(server);
            // общий счётчик из прошлых версий достаётся первому открытому миру
            Path old = FabricLoader.getInstance().getConfigDir().resolve(STATE_FILE);
            if (!Files.exists(p) && Files.exists(old)) Files.move(old, p);
            if (Files.exists(p)) nights = Math.max(0, Integer.parseInt(Files.readString(p).trim()));
        } catch (Exception e) {
            TacticalMobs.LOGGER.warn(Lang.t("Не удалось прочитать счётчик кровавых ночей: %s", e.toString()));
        }
    }

    private static void save() {
        MinecraftServer server = TacticalMobs.server();
        if (server == null) return;
        try {
            Files.writeString(stateFile(server), Integer.toString(nights));
        } catch (Exception e) {
            TacticalMobs.LOGGER.warn(Lang.t("Не удалось сохранить счётчик кровавых ночей: %s", e.toString()));
        }
    }

    // ------------------------------------------------------------------ начало и конец ночи

    public static void onBegin(MinecraftServer server) {
        var b = TacticalConfig.get().bloodMoon;
        reset();
        ensureLoaded();
        if (b.escalate && nights > 0 && b.announce) {
            int pct = (int) Math.round((factor() - 1.0) * 100.0);
            server.getPlayerList().broadcastSystemMessage(Component.translatable(
                    "Это уже %s-я кровавая луна: мобов больше на %s%%, они злее.", nights + 1, pct), false);
        }
    }

    /** Ночь прошла до конца: считаем её и выдаём награды. */
    public static void onDawn(MinecraftServer server) {
        var b = TacticalConfig.get().bloodMoon;
        ensureLoaded();
        double f = factor();
        nights++;
        save(); // единственная запись на диск за ночь

        ServerLevel level = server.overworld();
        if (level == null) return;
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || p.isCreative() || DIED_TONIGHT.contains(p.getUUID())
                    || !dev.tacticalmobs.content.NightPresence.enough("blood", p)) continue;
            dev.tacticalmobs.content.Contracts.nightSurvived(p, BloodMoon.nightmare() ? "nightmare" : "blood", false);
            dev.tacticalmobs.content.Achievements.grant(p, BloodMoon.nightmare() ? "nightmare" : "blood_moon");
        }
        if (!b.rewards) return;
        boolean nightmare = BloodMoon.nightmare();
        var table = nightmare ? TacticalConfig.get().nightmare.rewardTable : b.rewardTable;
        int xp = (int) Math.round(b.rewardXp * f * (nightmare ? 2 : 1));
        int mult = Math.max(1, (int) Math.floor(f));
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator()) continue;
            if (b.rewardOnlySurvivors && DIED_TONIGHT.contains(p.getUUID())) {
                p.sendSystemMessage(Component.translatable("Рассвет. Вы не пережили эту ночь без потерь, награды нет."));
                continue;
            }
            if (!dev.tacticalmobs.content.NightPresence.enough("blood", p)) {
                p.sendSystemMessage(Component.translatable("Рассвет. Вы пропустили большую часть ночи, награды нет."));
                continue;
            }
            p.giveExperiencePoints(xp);
            p.sendSystemMessage(Component.translatable(b.rewardMessage.replace("%", "%%").replace("{xp}", "%s"), xp));
            for (var reward : table) roll(p, reward, mult); // каждый игрок бросает свои шансы
        }
    }

    private static void roll(ServerPlayer p, Reward r, int mult) {
        try {
            RandomSource rnd = p.getRandom();
            if (rnd.nextDouble() >= r.chance) return;
            Item item = BuiltInRegistries.ITEM.getOptional(Ids.parse(r.item)).orElse(null);
            if (item == null) return;
            int count = (r.min + rnd.nextInt(Math.max(1, r.max - r.min + 1))) * mult;
            if (count <= 0) return;
            p.sendSystemMessage(Component.literal("  + ").append(new ItemStack(item).getHoverName()).append(" x" + count));
            while (count > 0) { // тотемы и т.п. не складываются, выдаём по стакам
                int n = Math.min(count, new ItemStack(item).getMaxStackSize());
                count -= n;
                ItemStack stack = new ItemStack(item, n);
                if (!p.getInventory().add(stack)) p.drop(stack, false);
            }
        } catch (Exception e) {
            TacticalMobs.LOGGER.warn(Lang.t("Не удалось выдать награду '%s': %s", r.item, e.toString()));
        }
    }

    // ------------------------------------------------------------------ закат

    /** Вызывается раз в секунду днём: предупреждение за ~1500 тиков до кровавой ночи. */
    public static void tickDusk(MinecraftServer server, ServerLevel level, long tod, boolean bloodDay) {
        var b = TacticalConfig.get().bloodMoon;
        if (!b.duskWarning) return;
        if (tod < b.duskStartTick) {
            duskDone = false;
            return;
        }
        if (!bloodDay || tod >= NIGHT_START) return;

        if (!duskDone) {
            duskDone = true;
            if (b.announce) server.getPlayerList().broadcastSystemMessage(Component.translatable((b.duskMessage).replace("%", "%%")), false);
            for (ServerPlayer p : level.players()) {
                level.playSound(null, p.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.AMBIENT, 2.0F, 0.5F);
            }
        }
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || !level.canSeeSky(p.blockPosition())) continue;
            level.sendParticles(ParticleTypes.CRIMSON_SPORE, p.getX(), p.getY() + 5, p.getZ(), 8, 6, 2, 6, 0.0);
        }
    }

    // ------------------------------------------------------------------ ночь (раз в секунду)

    public static void tickNight(ServerLevel level, long tod, int serverTicks) {
        var b = TacticalConfig.get().bloodMoon;
        dev.tacticalmobs.content.NightPresence.tick("blood", level,
                Math.floorDiv(level.getOverworldClockTime(), 24000L), tod);
        float progress = Mth.clamp((tod - NIGHT_START) / (float) (NIGHT_END - NIGHT_START), 0.0F, 1.0F);
        RandomSource rnd = level.getRandom();
        boolean pulse = b.darknessPulse && b.darknessIntervalSeconds > 0
                && serverTicks % (b.darknessIntervalSeconds * 20) == 0;

        for (ServerPlayer p : level.players()) {
            if (p.isSpectator()) continue;
            boolean openSky = level.canSeeSky(p.blockPosition());
            if (b.ambientSounds) ambient(level, p, progress, rnd);
            if (b.redParticles && openSky) {
                level.sendParticles(ParticleTypes.CRIMSON_SPORE, p.getX(), p.getY() + 6, p.getZ(), 10, 7, 2, 7, 0.0);
            }
            if (pulse && openSky && !p.isCreative()) {
                p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, b.darknessTicks, 0, false, false));
            }
        }
        tickPuddles(level, b);
        tickRises(level, b);
    }

    private static final SoundEvent[] FAR_SOUNDS = {
            SoundEvents.ZOMBIE_AMBIENT, SoundEvents.SKELETON_AMBIENT, SoundEvents.WOODEN_DOOR_OPEN,
            SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, SoundEvents.ENDER_DRAGON_GROWL
    };

    /** Далёкие рыки и скрип дверей, а ближе к рассвету ещё и сердцебиение; частота растёт с ходом ночи. */
    private static void ambient(ServerLevel level, ServerPlayer p, float progress, RandomSource rnd) {
        var b = TacticalConfig.get().bloodMoon;
        double chance = Mth.lerp(progress, b.soundChanceStart, b.soundChanceEnd);
        if (rnd.nextDouble() < chance) {
            double ang = rnd.nextDouble() * Math.PI * 2.0;
            double dist = 10.0 + rnd.nextDouble() * 10.0;
            BlockPos at = BlockPos.containing(p.getX() + Math.cos(ang) * dist, p.getY(), p.getZ() + Math.sin(ang) * dist);
            SoundEvent s = FAR_SOUNDS[rnd.nextInt(FAR_SOUNDS.length)];
            float pitch = 0.6F + rnd.nextFloat() * 0.5F;
            level.playSound(null, at, s, SoundSource.AMBIENT, 0.8F, pitch);
        }
        if (progress > 0.5F && rnd.nextDouble() < 0.15 * progress) {
            level.playSound(null, p.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.AMBIENT, 0.6F, 1.0F);
        }
    }

    // ------------------------------------------------------------------ лужи крови

    private static void addPuddle(ServerLevel level, BlockPos pos) {
        var b = TacticalConfig.get().bloodMoon;
        if (!b.puddles || PUDDLES.size() >= b.puddleMax) return;
        PUDDLES.add(new Puddle(pos.immutable(), level.getGameTime() + b.puddleSeconds * 20L));
    }

    private static void tickPuddles(ServerLevel level, dev.tacticalmobs.config.BloodMoon b) {
        if (PUDDLES.isEmpty()) return;
        long now = level.getGameTime();
        PUDDLES.removeIf(pd -> pd.until() < now);
        double r2 = b.puddleRadius * b.puddleRadius;
        for (Puddle pd : PUDDLES) {
            double cx = pd.pos().getX() + 0.5;
            double cy = pd.pos().getY();
            double cz = pd.pos().getZ() + 0.5;
            level.sendParticles(ParticleTypes.CRIMSON_SPORE, cx, cy + 0.1, cz, 3, 0.4, 0.05, 0.4, 0.0);
            for (ServerPlayer p : level.players()) {
                if (p.isSpectator() || Math.abs(p.getY() - cy) > 1.5) continue;
                double dx = p.getX() - cx;
                double dz = p.getZ() - cz;
                if (dx * dx + dz * dz <= r2) {
                    p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 0, false, true));
                }
            }
        }
    }

    // ------------------------------------------------------------------ смерть мобов: лужа и воскрешение

    private static void onDeath(LivingEntity entity, DamageSource source) {
        if (!BloodMoon.active()) return;
        if (entity instanceof ServerPlayer sp) {
            DIED_TONIGHT.add(sp.getUUID());
            return;
        }
        if (!(entity instanceof Mob m) || !(m instanceof Enemy)) return;
        if (!(m.level() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        var b = TacticalConfig.get().bloodMoon;
        addPuddle(level, m.blockPosition());

        if (b.resurrectChance <= 0 || RISES.size() >= 32 || RISEN.contains(m.getUUID())) return;
        if (dev.tacticalmobs.content.Roles.of(m) != null || HardMechanics.isJuggernaut(m)) return; // боссы и особые мобы не встают
        if (source.is(DamageTypeTags.IS_FIRE)) return; // огонь окончательно убивает
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(m.getType()).toString();
        if (!b.spawnMobs.contains(id)) return; // воскресают только обычные мобы ночи, не боссы
        if (level.getRandom().nextDouble() >= b.resurrectChance) return;
        RISES.add(new Rise(m.blockPosition(), m.getType(), level.getGameTime() + 40));
    }

    private static void tickRises(ServerLevel level, dev.tacticalmobs.config.BloodMoon b) {
        if (RISES.isEmpty()) return;
        long now = level.getGameTime();
        for (Rise r : new ArrayList<>(RISES)) {
            if (r.due() > now) continue;
            RISES.remove(r);
            Entity e = r.type().spawn(level, r.pos(), EntitySpawnReason.EVENT);
            if (!(e instanceof Mob m)) continue;
            RISEN.add(m.getUUID());
            m.setHealth(Math.max(1.0F, m.getMaxHealth() * (float) b.resurrectHealthFraction));
            level.sendParticles(ParticleTypes.SOUL, m.getX(), m.getY() + 0.8, m.getZ(), 12, 0.3, 0.5, 0.3, 0.02);
            ServerPlayer nearest = null;
            double best = Double.MAX_VALUE;
            for (ServerPlayer p : level.players()) {
                double d = p.distanceToSqr(m);
                if (!p.isSpectator() && d < best) {
                    best = d;
                    nearest = p;
                }
            }
            if (nearest != null) {
                MobBrain.State st = MobBrain.of(m);
                st.investigatePos = nearest.position();
                st.investigateUntil = now + TacticalConfig.get().sound.investigateTimeoutTicks;
            }
        }
    }
}
