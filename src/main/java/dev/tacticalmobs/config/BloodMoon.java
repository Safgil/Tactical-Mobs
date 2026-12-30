package dev.tacticalmobs.config;

import java.util.*;
import static dev.tacticalmobs.config.Defaults.list;

public class BloodMoon {
    /** Шанс, что наступающая ночь окажется кровавой (считается от сида мира и номера дня, без сохранения). */
    public double chance = 0.15;
    /** Только в ночи полнолуния (каждая 8-я). */
    public boolean onlyFullMoon = false;
    /** Каждая ночь кровавая (для проверки). */
    public boolean forceAlways = false;
    /** Писать в лог состояние луны раз в 5 секунд (время суток, выпала ли кровавая ночь). */
    public boolean debug = false;
    /** Минимальный уровень агрессии у мобов в течение кровавой луны и множитель набора очков. */
    public int minAggressionLevel = 3;
    public double aggressionGainMultiplier = 3.0;
    /** Очки агрессии в секунду, даже если цели нет. */
    public double passiveGainPerSecond = 2.0;
    /** Мобы в этом радиусе от игрока идут к нему, даже не видя его. */
    public double huntRadius = 48;
    public int huntIntervalTicks = 100;
    /** В кровавую и кошмарную ночь копатели знают, где игрок, даже под землёй и без видимости. */
    public boolean diggersSensePlayers = true;
    /** Радиус этого чутья (в блоках). Прокоп в такую ночь работает минимум на этом расстоянии. */
    public double digSenseRadius = 48;
    /** Дополнительный спавн мобов около игроков на поверхности во время луны. */
    public boolean extraSpawns = true;
    /** Спавнить независимо от освещённости (факелы и свет не мешают). false = обычные ванильные правила света. */
    public boolean ignoreLight = true;
    public int spawnIntervalTicks = 100;
    /** Сколько мобов появляется за один успешный заход (случайно от min до max). */
    public int spawnGroupMin = 1;
    public int spawnGroupMax = 3;
    public int spawnAttempts = 4;
    public double spawnMinDistance = 24;
    public double spawnMaxDistance = 40;
    /** Если рядом с игроком (64 блока) уже столько враждебных мобов, новые не появляются. */
    public int maxMobsNearPlayer = 55;
    /** Кто появляется; повтор записи = больший шанс. */
    public List<String> spawnMobs = list(
            "minecraft:zombie", "minecraft:zombie", "minecraft:zombie", "minecraft:husk",
            "minecraft:skeleton", "minecraft:skeleton", "minecraft:spider", "minecraft:creeper");
    /** Команда /nextbloodmoon: показывает, когда будет ближайшая кровавая ночь. */
    public boolean nextCommand = true;
    /** Закат-предупреждение: за ~1500 тиков до кровавой ночи сообщение, колокол и красные частицы. */
    public boolean duskWarning = true;
    public int duskStartTick = 11500;
    public String duskMessage = "Небо на западе наливается красным. Сегодня ночью взойдёт кровавая луна.";
    /** Награда тем, кто дожил до рассвета: опыт и предметы (формат "id:количество"); растёт с силой ночи. */
    public boolean rewards = true;
    public boolean rewardOnlySurvivors = true;
    public int rewardXp = 60;
    /** Награды кровавой ночи: шанс 0..1 и случайное количество от min до max. */
    public List<Reward> rewardTable = new ArrayList<>(List.of(
            new Reward("minecraft:gold_ingot", 1.0, 2, 5),
            new Reward("minecraft:experience_bottle", 0.8, 3, 8),
            new Reward("minecraft:iron_ingot", 0.6, 3, 10),
            new Reward("minecraft:copper_ingot", 0.5, 5, 16),
            new Reward("minecraft:coal", 0.5, 6, 16),
            new Reward("minecraft:arrow", 0.5, 8, 32),
            new Reward("minecraft:bread", 0.45, 3, 8),
            new Reward("minecraft:cooked_beef", 0.4, 3, 8),
            new Reward("minecraft:bone", 0.4, 3, 10),
            new Reward("minecraft:string", 0.35, 3, 10),
            new Reward("minecraft:gunpowder", 0.35, 2, 8),
            new Reward("minecraft:redstone", 0.35, 5, 16),
            new Reward("minecraft:lapis_lazuli", 0.35, 4, 12),
            new Reward("minecraft:emerald", 0.35, 2, 6),
            new Reward("minecraft:leather", 0.3, 2, 8),
            new Reward("minecraft:obsidian", 0.25, 2, 6),
            new Reward("minecraft:golden_carrot", 0.25, 3, 8),
            new Reward("minecraft:golden_apple", 0.25, 1, 2),
            new Reward("minecraft:ender_pearl", 0.2, 1, 4),
            new Reward("minecraft:slime_ball", 0.2, 2, 6),
            new Reward("minecraft:amethyst_shard", 0.2, 3, 10),
            new Reward("minecraft:quartz", 0.2, 4, 12),
            new Reward("minecraft:glowstone_dust", 0.2, 4, 12),
            new Reward("minecraft:spectral_arrow", 0.18, 6, 16),
            new Reward("minecraft:diamond", 0.15, 1, 3),
            new Reward("minecraft:blaze_rod", 0.12, 1, 3),
            new Reward("minecraft:phantom_membrane", 0.12, 1, 3),
            new Reward("minecraft:name_tag", 0.08, 1, 1),
            new Reward("minecraft:saddle", 0.08, 1, 1),
            new Reward("minecraft:iron_horse_armor", 0.06, 1, 1),
            new Reward("minecraft:ghast_tear", 0.06, 1, 2),
            new Reward("minecraft:golden_horse_armor", 0.05, 1, 1),
            new Reward("minecraft:music_disc_13", 0.04, 1, 1),
            new Reward("minecraft:music_disc_cat", 0.04, 1, 1),
            new Reward("minecraft:totem_of_undying", 0.03, 1, 1),
            new Reward("minecraft:diamond_horse_armor", 0.02, 1, 1),
            new Reward("minecraft:trident", 0.01, 1, 1)));
    public String noSleepMessage = "Сегодня не уснуть: луна не даёт сомкнуть глаз.";
    public String rewardMessage = "Рассвет. Вы пережили кровавую ночь: +{xp} опыта и награда.";
    /** Воскрешение: убитый (не огнём) моб ночи с таким шансом поднимается один раз с долей здоровья. */
    public double resurrectChance = 0.10;
    public double resurrectHealthFraction = 0.5;
    /** Далёкие рыки, скрип дверей и сердцебиение; шанс в секунду на игрока растёт от начала ночи к концу. */
    public boolean ambientSounds = true;
    public double soundChanceStart = 0.05;
    public double soundChanceEnd = 0.30;
    /** Красные частицы над игроками под открытым небом. */
    public boolean redParticles = true;
    /** Лужи крови на месте убитых мобов: замедляют игрока. */
    public boolean puddles = true;
    public int puddleSeconds = 20;
    public int puddleMax = 48;
    public double puddleRadius = 1.3;
    /** Периодическая «Тьма» для игроков под открытым небом. */
    public boolean darknessPulse = true;
    public int darknessIntervalSeconds = 25;
    public int darknessTicks = 80;
    /** Нарастание от ночи к ночи: сила = 1 + пережитые ночи * perNight (до maxFactor), +1 к минимальному уровню агрессии за каждые N ночей. */
    public boolean escalate = true;
    public double escalatePerNight = 0.15;
    public double escalateMaxFactor = 2.5;
    public int escalateLevelEveryNights = 3;
    public boolean bossBar = true;
    public boolean announce = true;
    public String startMessage = "Кровавая луна поднимается... Мобы чуют вас.";
    public String endMessage = "Кровавая луна зашла.";
    public String barTitle = "Кровавая луна";
}
