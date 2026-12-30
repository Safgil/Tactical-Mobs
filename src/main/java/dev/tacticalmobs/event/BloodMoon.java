package dev.tacticalmobs.event;

import dev.tacticalmobs.util.Lang;
import dev.tacticalmobs.TacticalMobs;
import dev.tacticalmobs.ai.Aggression;
import dev.tacticalmobs.ai.MobBrain;
import dev.tacticalmobs.net.NightmarePayload;
import dev.tacticalmobs.util.MobUtil;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.util.Ids;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.UUID;

/**
 * Кровавая луна. Ночь становится кровавой детерминированно (от сида мира и номера дня), поэтому
 * ничего не нужно сохранять: после перезапуска сервера посреди ночи событие продолжится.
 * Эффекты: сообщение и рык, красная полоса, мобы в ярости (см. Aggression) и стягиваются к игрокам.
 */
public final class BloodMoon {
    private static final long DAY = 24000L;
    private static final long NIGHT_START = 13000L;
    private static final long NIGHT_END = 23000L;

    private static boolean active;
    private static boolean nightmare;
    private static int musicTimer;
    private static long forcedLeft;               // тики кошмара, запущенного командой
    private static long stoppedDay = Long.MIN_VALUE; // ночь, отменённая командой /nightmare stop
    private static final long FORCED_TICKS = NIGHT_END - NIGHT_START;
    private static final String ARMOR_TAG = "tacticalmobs_nightmare_armor";
    private static ServerBossEvent bar;
    private static int huntCounter;
    private static int spawnCounter;
    private static int waveNo;
    private static long lastTod;
    private static final java.util.Map<UUID, Integer> NEAR_CACHE = new java.util.HashMap<>();

    private BloodMoon() {}

    public static boolean active() {
        return active;
    }

    /** /nightmare: кошмар начинается сразу, в любое время суток, и длится как одна ночь. */
    static boolean startNightmare(MinecraftServer server) {
        if (!TacticalConfig.get().features.bloodMoon) return false;
        if (active) end(server, false);
        forcedLeft = FORCED_TICKS;
        stoppedDay = Long.MIN_VALUE;
        begin(server, server.overworld());
        return true;
    }

    /** /nightmare stop: завершает текущее событие, без наград. */
    static boolean stopNow(MinecraftServer server) {
        if (!active) return false;
        forcedLeft = 0;
        stoppedDay = Math.floorDiv(server.overworld().getOverworldClockTime(), DAY);
        end(server, false);
        return true;
    }

    /** При остановке сервера: принудительный кошмар не переносится в другой мир. */
    public static void resetForced() {
        forcedLeft = 0;
        stoppedDay = Long.MIN_VALUE;
    }

    public static boolean nightmare() {
        return active && nightmare;
    }

    /** Броня мобу в кошмарную ночь, один раз за жизнь. Из мобов не выпадает. */
    public static void armor(Mob mob) {
        var n = TacticalConfig.get().nightmare;
        if (n.armorMobs.stream().noneMatch(id -> MobUtil.isType(mob, id))) return;
        if (!mob.addTag(ARMOR_TAG)) return;
        wear(mob, EquipmentSlot.CHEST, Items.IRON_CHESTPLATE, 1.0);
        wear(mob, EquipmentSlot.HEAD, Items.IRON_HELMET, n.armorPieceChance);
        wear(mob, EquipmentSlot.LEGS, Items.CHAINMAIL_LEGGINGS, n.armorPieceChance);
        wear(mob, EquipmentSlot.FEET, Items.CHAINMAIL_BOOTS, n.armorPieceChance);
    }

    private static void wear(Mob mob, EquipmentSlot slot, Item item, double chance) {
        if (!mob.getItemBySlot(slot).isEmpty() || mob.getRandom().nextDouble() >= chance) return;
        mob.setItemSlot(slot, new ItemStack(item));
        mob.setDropChance(slot, 0.0F);
    }

    /** Раз в секунду: сообщает клиентам цвет неба и заново запускает музыку, когда трек кончился. */
    private static void syncNightmare(MinecraftServer server) {
        var n = TacticalConfig.get().nightmare;
        boolean on = nightmare();
        boolean play = on && musicTimer <= 0;
        if (play) musicTimer = Math.max(10, n.musicSeconds);
        if (on) musicTimer--;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            boolean here = on && p.level() == server.overworld();
            if (ServerPlayNetworking.canSend(p, NightmarePayload.TYPE)) {
                ServerPlayNetworking.send(p, new NightmarePayload(here));
            }
            if (play && here) {
                SoundEvent sound = SoundEvent.createVariableRangeEvent(Ids.parse(n.music));
                p.connection.send(new ClientboundSoundEntityPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound),
                        SoundSource.RECORDS, p, 1.0F, 1.0F, p.getRandom().nextLong()));
            }
        }
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(BloodMoon::onTick);
        BloodNightExtras.register(); // воскрешение, лужи, учёт смертей
        BloodMoonCommand.register(); // /nextbloodmoon
    }

    /** Минимальный уровень агрессии мобов в эту ночь: базовый плюс прибавка от числа пережитых ночей. */
    public static int effectiveMinLevel() {
        if (nightmare()) return Aggression.maxLevel();
        return TacticalConfig.get().bloodMoon.minAggressionLevel + BloodNightExtras.bonusLevel();
    }

    public static void clear() {
        BloodNightExtras.reset();
        if (bar != null) bar.removeAllPlayers();
        bar = null;
        active = false;
        nightmare = false;
        musicTimer = 0;
        huntCounter = 0;
        spawnCounter = 0;
        waveNo = 0;
        NEAR_CACHE.clear();
    }

    /** В кровавую и кошмарную ночь спать нельзя: лёгшего сразу поднимаем (до пропуска ночи нужно 100 тиков). */
    private static void blockSleep(MinecraftServer server) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (!p.isSleeping() || p.level() != server.overworld() || !sleepForbidden(server.overworld())) continue;
            p.stopSleepInBed(true, true);
            p.sendSystemMessage(Component.translatable((TacticalConfig.get().bloodMoon.noSleepMessage).replace("%", "%%")));
        }
    }

    private static boolean sleepForbidden(ServerLevel level) {
        if (active) return true;
        if (!TacticalConfig.get().features.bloodMoon) return false;
        long time = level.getOverworldClockTime();
        long day = Math.floorDiv(time, DAY);
        long tod = Math.floorMod(time, DAY);
        // лечь можно чуть раньше начала ночи (и днём в грозу): это тоже пропустило бы событие
        return (tod >= 12000L || level.isThundering()) && tod < NIGHT_END
                && day != stoppedDay && isBloodNight(level, day);
    }

    private static void onTick(MinecraftServer server) {
        blockSleep(server);
        if (server.getTickCount() % 20 != 0) return;
        syncNightmare(server);
        var cfg = TacticalConfig.get();
        ServerLevel level = server.overworld();
        if (level == null || !cfg.features.bloodMoon) {
            if (active) end(server, false);
            return;
        }

        long time = level.getOverworldClockTime();
        long day = Math.floorDiv(time, DAY);
        long tod = Math.floorMod(time, DAY);
        boolean night = tod >= NIGHT_START && tod < NIGHT_END;
        boolean bloodDay = isBloodNight(level, day);
        boolean should = night && bloodDay && day != stoppedDay;
        boolean forced = forcedLeft > 0;
        if (forced) {
            forcedLeft -= 20;
            should = forcedLeft > 0;
        }
        if (cfg.bloodMoon.debug && server.getTickCount() % 100 == 0) {
            TacticalMobs.LOGGER.info(Lang.t("[bloodmoon] время=%s день=%s тик суток=%s ночь=%s эта ночь кровавая=%s активна=%s", time, day, tod, night, bloodDay, active));
        }

        if (!night) BloodNightExtras.tickDusk(server, level, tod, bloodDay);
        // естественный рассвет: ночь закончилась, а прошлое наблюдение было почти в конце ночи (сон перематывает время)
        boolean natural = !forced && !night && lastTod >= NIGHT_END - 400;
        if (should && !active) begin(server, level);
        else if (!should && active) end(server, natural); // natural: ночь дошла до рассвета (а не пропущена сном)
        // у кошмара по команде своё «время ночи»: от него зависят полоса и эффекты
        if (forcedLeft > 0) tod = NIGHT_END - forcedLeft;
        if (active) lastTod = forcedLeft > 0 ? 0 : tod;
        if (!active) return;

        updateBar(level, tod);
        BloodNightExtras.tickNight(level, tod, server.getTickCount());
        huntCounter += 20;
        if (huntCounter >= cfg.bloodMoon.huntIntervalTicks) {
            huntCounter = 0;
            hunt(level);
        }
        spawnCounter += 20;
        // интервал сокращается с ростом силы ночи (но не чаще раза в 2 секунды)
        int interval = (int) Math.max(40.0, cfg.bloodMoon.spawnIntervalTicks / BloodNightExtras.factor());
        if (cfg.bloodMoon.extraSpawns && spawnCounter >= interval) {
            spawnCounter = 0;
            spawnWave(level);
        }
    }

    /** Дополнительный спавн: у каждого игрока на поверхности в кольце minDistance..maxDistance. */
    private static void spawnWave(ServerLevel level) {
        var b = TacticalConfig.get().bloodMoon;
        if (level.getDifficulty() == Difficulty.PEACEFUL || b.spawnMobs.isEmpty()) return;
        RandomSource rnd = level.getRandom();
        waveNo++;
        double factor = BloodNightExtras.factor();

        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || p.isCreative()) continue;
            // подсчёт мобов вокруг (сканирует большой объём) делаем раз в 3 волны, между ними берём прежнее значение
            int near = NEAR_CACHE.getOrDefault(p.getUUID(), 0);
            if (waveNo % 3 == 1 || !NEAR_CACHE.containsKey(p.getUUID())) {
                near = level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(64.0),
                        m -> m instanceof Enemy && m.isAlive()).size();
                NEAR_CACHE.put(p.getUUID(), near);
            }
            if (near >= b.maxMobsNearPlayer) continue;

            int base = b.spawnGroupMin + rnd.nextInt(Math.max(1, b.spawnGroupMax - b.spawnGroupMin + 1));
            int want = Math.max(1, (int) Math.round(base * factor));
            int spawned = 0;
            for (int attempt = 0; attempt < b.spawnAttempts && spawned < want; attempt++) {
                double ang = rnd.nextDouble() * Math.PI * 2.0;
                double dist = b.spawnMinDistance + rnd.nextDouble() * Math.max(0.0, b.spawnMaxDistance - b.spawnMinDistance);
                int x = Mth.floor(p.getX() + Math.cos(ang) * dist);
                int z = Mth.floor(p.getZ() + Math.sin(ang) * dist);
                if (!level.hasChunkAt(new BlockPos(x, p.getBlockY(), z))) continue;
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                BlockPos pos = new BlockPos(x, y, z);

                EntityType<?> type = BuiltInRegistries.ENTITY_TYPE
                        .getOptional(Ids.parse(b.spawnMobs.get(rnd.nextInt(b.spawnMobs.size())))).orElse(null);
                if (type == null) continue;
                if (!SpawnPlacements.isSpawnPositionOk(type, level, pos)) continue;
                // ванильные правила включают проверку света; при ignoreLight её пропускаем (место всё равно проверено выше)
                if (!b.ignoreLight && !SpawnPlacements.checkSpawnRules(type, level, EntitySpawnReason.EVENT, pos, rnd)) continue;

                Entity e = type.spawn(level, pos, EntitySpawnReason.EVENT);
                if (e == null) continue;
                spawned++;
                if (e instanceof Mob m) {
                    // сразу идут к игроку, дальше подхватывает обычная охота
                    MobBrain.State st = MobBrain.of(m);
                    st.investigatePos = p.position();
                    st.investigateUntil = level.getGameTime() + TacticalConfig.get().sound.investigateTimeoutTicks;
                }
            }
        }
    }

    /**
     * Ближайшая кровавая ночь, которая ещё не закончилась (в пределах 60 суток).
     * Возвращает {день ночи, тиков до начала ночи (<= 0, если уже идёт), тиков до конца ночи, текущий день} или null.
     */
    static long[] findNextBloodNight(ServerLevel level) {
        long time = level.getOverworldClockTime();
        long day = Math.floorDiv(time, DAY);
        long tod = Math.floorMod(time, DAY);
        long first = tod < NIGHT_END ? day : day + 1;
        // после рассвета (23000) "сегодня ночью" — это уже следующая ночь
        long today = Math.floorDiv(time + (DAY - NIGHT_END), DAY);
        for (int i = 0; i < 400; i++) {
            long d = first + i;
            if (d != stoppedDay && isBloodNight(level, d)) { // отменённую /nightmare stop ночь пропускаем
                return new long[]{d, d * DAY + NIGHT_START - time, d * DAY + NIGHT_END - time, today};
            }
        }
        return null;
    }

    /** Для особых ночей: кровавая (или кошмарная) ли ночь с этим номером дня. */
    public static boolean isBloodDay(ServerLevel level, long day) {
        return TacticalConfig.get().features.bloodMoon && isBloodNight(level, day);
    }

    /** Сколько тиков осталось идущей луне (в том числе запущенной командой). */
    static long ticksLeft(ServerLevel level) {
        if (forcedLeft > 0) return forcedLeft;
        return Math.max(0L, NIGHT_END - Math.floorMod(level.getOverworldClockTime(), DAY));
    }

    private static boolean isBloodNight(ServerLevel level, long day) {
        var b = TacticalConfig.get().bloodMoon;
        if (b.forceAlways || isNightmareNight(level, day)) return true;
        if (day < TacticalConfig.get().content.graceDays) return false;
        if (b.onlyFullMoon && Math.floorMod(day, 8L) != 0) return false;
        long h = day * 0x9E3779B97F4A7C15L ^ level.getSeed();
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        double r = (h >>> 11) * 0x1.0p-53; // [0, 1)
        return r < b.chance * dev.tacticalmobs.content.Presets.nights();
    }

    static boolean isNightmareNight(ServerLevel level, long day) {
        var n = TacticalConfig.get().nightmare;
        if (n.forceAlways) return true;
        if (day < TacticalConfig.get().content.graceDays) return false;
        long h = (day + 7919L) * 0xC2B2AE3D27D4EB4FL ^ level.getSeed();
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        return (h >>> 11) * 0x1.0p-53 < n.chance * dev.tacticalmobs.content.Presets.nights();
    }

    private static void begin(MinecraftServer server, ServerLevel level) {
        var b = TacticalConfig.get().bloodMoon;
        var n = TacticalConfig.get().nightmare;
        active = true;
        nightmare = forcedLeft > 0 || isNightmareNight(level, Math.floorDiv(level.getOverworldClockTime(), DAY));
        musicTimer = 0;
        huntCounter = 0;
        if (b.bossBar) {
            bar = new ServerBossEvent(UUID.randomUUID(), Component.translatable((nightmare ? n.barTitle : b.barTitle).replace("%", "%%")),
                    nightmare ? BossEvent.BossBarColor.GREEN : BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
            bar.setDarkenScreen(!nightmare); // затемнение глушит зелёное небо
        }
        if (b.announce) server.getPlayerList().broadcastSystemMessage(Component.translatable((nightmare ? n.startMessage : b.startMessage).replace("%", "%%")), false);
        BloodNightExtras.onBegin(server);
        for (ServerPlayer p : level.players()) {
            level.playSound(null, p.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.AMBIENT, 1.0F, 0.6F);
        }
    }

    private static void end(MinecraftServer server, boolean natural) {
        var b = TacticalConfig.get().bloodMoon;
        boolean wasActive = active;
        boolean wasNightmare = nightmare;
        var n = TacticalConfig.get().nightmare;
        if (wasNightmare) {
            var stop = new ClientboundStopSoundPacket(Ids.parse(n.music), SoundSource.RECORDS);
            for (ServerPlayer p : server.getPlayerList().getPlayers()) p.connection.send(stop);
        }
        if (wasActive && natural) BloodNightExtras.onDawn(server); // награды и счётчик ночей, пока состояние ночи не сброшено
        if (wasActive) dev.tacticalmobs.content.NightPresence.clear("blood"); // после наград
        clear();
        if (wasActive && b.announce) {
            server.getPlayerList().broadcastSystemMessage(Component.translatable((wasNightmare ? n.endMessage : b.endMessage).replace("%", "%%")), false);
        }
    }

    private static void updateBar(ServerLevel level, long tod) {
        if (bar == null) return;
        bar.setProgress(Mth.clamp(1.0F - (tod - NIGHT_START) / (float) (NIGHT_END - NIGHT_START), 0.0F, 1.0F));
        for (ServerPlayer p : level.players()) {
            if (!bar.getPlayers().contains(p)) bar.addPlayer(p);
        }
        for (ServerPlayer p : new ArrayList<>(bar.getPlayers())) {
            if (p.level() != level) bar.removePlayer(p);
        }
    }

    /** Враждебные мобы рядом с игроками идут к ним, даже не видя (через механику расследования шума). */
    private static void hunt(ServerLevel level) {
        var cfg = TacticalConfig.get();
        double r = cfg.bloodMoon.huntRadius;
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || p.isCreative()) continue;
            var mobs = level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(r),
                    m -> m instanceof Enemy && m.isAlive() && m.getTarget() == null);
            for (Mob m : mobs) {
                MobBrain.State st = MobBrain.of(m);
                if (st.investigatePos != null) continue;
                st.investigatePos = p.position();
                st.investigateUntil = level.getGameTime() + cfg.sound.investigateTimeoutTicks;
            }
        }
    }
}
