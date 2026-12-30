package dev.tacticalmobs.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.tacticalmobs.TacticalMobs;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * JSON-конфиг: config/tacticalmobs.json.
 * Новые поля автоматически дописываются в файл при следующем запуске.
 * Для применения изменений перезапусти игру/сервер.
 */
public final class TacticalConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Data data = new Data();

    private TacticalConfig() {}

    public static Data get() {
        return data;
    }

    private static long loadedMtime;
    private static boolean unreadable; // в файле ошибка: перед перезаписью нужна копия

    /** Перечитывает конфиг, если файл изменился. Ошибка разбора не сбрасывает текущие настройки. */
    public static boolean reloadIfChanged() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve("tacticalmobs.json");
        try {
            if (!Files.exists(path)) return false;
            long m = Files.getLastModifiedTime(path).toMillis();
            if (m == loadedMtime) return false;
            loadedMtime = m;
            try (Reader r = Files.newBufferedReader(path)) {
                Data loaded = GSON.fromJson(r, Data.class);
                if (loaded == null) return false;
                loaded.normalize();
                data = loaded;
            }
            unreadable = false;
            return true;
        } catch (Exception e) {
            unreadable = true;
            TacticalMobs.LOGGER.error("Не удалось перечитать конфиг, оставляю прежние настройки", e);
            return false;
        }
    }

    /** Записывает текущие настройки в файл (меню /tmsettings). */
    public static boolean save() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve("tacticalmobs.json");
        if (unreadable && Files.exists(path) && !dev.tacticalmobs.util.Backup.copy(path)) return false;
        try {
            try (Writer w = Files.newBufferedWriter(path)) {
                GSON.toJson(data, w);
            }
            unreadable = false;
            loadedMtime = Files.getLastModifiedTime(path).toMillis();
            return true;
        } catch (Exception e) {
            TacticalMobs.LOGGER.error("Не удалось сохранить конфиг", e);
            return false;
        }
    }

    public static void load() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve("tacticalmobs.json");
        try {
            if (Files.exists(path)) {
                try (Reader r = Files.newBufferedReader(path)) {
                    Data loaded = GSON.fromJson(r, Data.class);
                    if (loaded != null) {
                        loaded.normalize();
                        data = loaded;
                    }
                }
            } else {
                data.configVersion = 7; // новый конфиг: переносить старые настройки не нужно
            }
            Files.createDirectories(path.getParent());
            try (Writer w = Files.newBufferedWriter(path)) {
                GSON.toJson(data, w);
            }
            loadedMtime = Files.getLastModifiedTime(path).toMillis();
        } catch (Exception e) {
            unreadable = true;
            TacticalMobs.LOGGER.error("Не удалось прочитать конфиг, использую значения по умолчанию", e);
            data = new Data();
        }
    }

    // ------------------------------------------------------------------

    public static class Data {
        /** Пресет сложности одной строкой: "easy", "normal" или "hardcore". */
        /** Служебное поле для переноса старых настроек. Не меняй. */
        public int configVersion = 0;
        public String preset = "normal";
        public Content content = new Content();
        public Features features = new Features();
        public Mobs mobs = new Mobs();
        public Vision vision = new Vision();
        public Sound sound = new Sound();
        public Voice voice = new Voice();
        public Parkour parkour = new Parkour();
        public Tools tools = new Tools();
        public Dig dig = new Dig();
        public Bridge bridge = new Bridge();
        public CreeperBreach creeperBreach = new CreeperBreach();
        public Restore restore = new Restore();
        public Aggression aggression = new Aggression();
        public Rampage rampage = new Rampage();
        public BloodMoon bloodMoon = new BloodMoon();
        public Nightmare nightmare = new Nightmare();
        public Hardcore hardcore = new Hardcore();
        public Juggernaut juggernaut = new Juggernaut();
        public Jumper jumper = new Jumper();
        public Sprint sprint = new Sprint();
        public Tactics tactics = new Tactics();
        public Enderman enderman = new Enderman();

        /** Защита от null в старых/вручную отредактированных JSON-конфигах. */
        private void normalize() {
            if (preset == null) preset = "normal";
            if (content == null) content = new Content();
            if (features == null) features = new Features();
            if (mobs == null) mobs = new Mobs();
            if (vision == null) vision = new Vision();
            if (sound == null) sound = new Sound();
            if (voice == null) voice = new Voice();
            if (parkour == null) parkour = new Parkour();
            if (tools == null) tools = new Tools();
            if (dig == null) dig = new Dig();
            if (bridge == null) bridge = new Bridge();
            if (creeperBreach == null) creeperBreach = new CreeperBreach();
            if (restore == null) restore = new Restore();
            if (aggression == null) aggression = new Aggression();
            if (rampage == null) rampage = new Rampage();
            if (configVersion < 2) { // старые конфиги: бедрок больше не ломается (можно включить обратно)
                rampage.breakUnbreakable = false;
                configVersion = 2;
            }
            if (bloodMoon == null) bloodMoon = new BloodMoon();
            if (nightmare == null) nightmare = new Nightmare();
            if (hardcore == null) hardcore = new Hardcore();
            if (juggernaut == null) juggernaut = new Juggernaut();
            if (jumper == null) jumper = new Jumper();
            if (sprint == null) sprint = new Sprint();
            if (tactics == null) tactics = new Tactics();
            if (enderman == null) enderman = new Enderman();

            if (mobs.smartMobs == null) mobs.smartMobs = new Mobs().smartMobs;
            if (mobs.barrierBreakers == null) mobs.barrierBreakers = new Mobs().barrierBreakers;
            if (mobs.builders == null) mobs.builders = new Mobs().builders;
            if (mobs.miners == null) mobs.miners = new Mobs().miners;
            if (mobs.rampagers == null) mobs.rampagers = new Mobs().rampagers;
            if (mobs.diggers == null) mobs.diggers = new Mobs().diggers;
            if (mobs.lightSaboteurs == null) mobs.lightSaboteurs = new Mobs().lightSaboteurs;
            if (mobs.kiters == null) mobs.kiters = new Mobs().kiters;
            if (mobs.flankers == null) mobs.flankers = new Mobs().flankers;
            if (mobs.shadeSeekers == null) mobs.shadeSeekers = new Mobs().shadeSeekers;
            if (mobs.webComboAllies == null) mobs.webComboAllies = new Mobs().webComboAllies;
            if (vision.seeThroughBlocks == null) vision.seeThroughBlocks = new Vision().seeThroughBlocks;
            if (vision.breakableBlocks == null) vision.breakableBlocks = new Vision().breakableBlocks;
            if (vision.projectileBreakable == null) vision.projectileBreakable = new Vision().projectileBreakable;
            if (parkour.buildBlocks == null) parkour.buildBlocks = new Parkour().buildBlocks;
            if (parkour.extraBuildBlocks == null) parkour.extraBuildBlocks = new Parkour().extraBuildBlocks;
            if (tools.toolItems == null) tools.toolItems = new Tools().toolItems;
            if (tools.mineBlocks == null) tools.mineBlocks = new Tools().mineBlocks;
            if (tools.mineBlocksExtra == null) tools.mineBlocksExtra = new Tools().mineBlocksExtra;
            if (dig.maxHardness == null || dig.maxHardness.isEmpty()) dig.maxHardness = new Dig().maxHardness;
            if (aggression.thresholds == null || aggression.thresholds.isEmpty()) aggression.thresholds = new Aggression().thresholds;
            if (aggression.speedBonus == null || aggression.speedBonus.isEmpty()) aggression.speedBonus = new Aggression().speedBonus;
            if (aggression.damageBonus == null || aggression.damageBonus.isEmpty()) aggression.damageBonus = new Aggression().damageBonus;
            if (aggression.healthBonus == null || aggression.healthBonus.isEmpty()) aggression.healthBonus = new Aggression().healthBonus;
            if (aggression.followRangeBonus == null || aggression.followRangeBonus.isEmpty()) aggression.followRangeBonus = new Aggression().followRangeBonus;
            if (aggression.knockbackResistance == null || aggression.knockbackResistance.isEmpty()) aggression.knockbackResistance = new Aggression().knockbackResistance;
            if (bloodMoon.spawnMobs == null) bloodMoon.spawnMobs = new BloodMoon().spawnMobs;
            if (bloodMoon.rewardTable == null) bloodMoon.rewardTable = new BloodMoon().rewardTable;
            if (nightmare.rewardTable == null) nightmare.rewardTable = new Nightmare().rewardTable;

            if (configVersion < 3) {
                restore.dropChance = 0.25;
                content.rebalanceNights();
                configVersion = 3;
            }

            if (configVersion < 4) { // реже джамперы и джаггернауты; изменённые вручную значения не трогаем
                if (jumper.chance == 0.025) jumper.chance = 0.008;
                if (juggernaut.chance == 0.03) juggernaut.chance = 0.01;
                if (content.jumpersChance == 0.04) content.jumpersChance = 0.02;
                if (content.titansChance == 0.03) content.titansChance = 0.015;
                configVersion = 4;
            }

            if (configVersion < 5) { // копание стало жёстче; изменённые вручную значения не трогаем
                if (dig.minAggressionLevel == 0) dig.minAggressionLevel = 1;
                if (dig.maxHardness.equals(java.util.List.of(0.7, 1.6, 3.0, 50.0, -1.0))) dig.maxHardness = new Dig().maxHardness;
                if (dig.soundMinHardness == 3.0) dig.soundMinHardness = 0.7;
                if (dig.timeMultiplier == 1.0) dig.timeMultiplier = 2.0;
                if (dig.maxBreakTicks == 100) dig.maxBreakTicks = 200;
                if (dig.activity == 2.5) dig.activity = 1.0;
                if (dig.minHardness == 1.6) dig.minHardness = 0.0;
                if (dig.noToolMaxHardness == 3.0) dig.noToolMaxHardness = 1.6;
                if (dig.sapperChance == 0.2) dig.sapperChance = 0.1;
                configVersion = 5;
            }

            if (configVersion < 6) { // мобы всё ещё копались слишком легко; изменённые вручную значения не трогаем
                if (dig.minAggressionLevel == 1) dig.minAggressionLevel = 2;
                if (dig.maxHardness.equals(java.util.List.of(0.7, 0.7, 1.6, 3.0, -1.0))) dig.maxHardness = new Dig().maxHardness;
                if (dig.timeMultiplier == 2.0) dig.timeMultiplier = 4.0;
                if (dig.maxBreakTicks == 200) dig.maxBreakTicks = 400;
                if (dig.maxTunnels == 4) dig.maxTunnels = 2;
                if (dig.noToolMaxHardness == 1.6) dig.noToolMaxHardness = 0.7;
                if (rampage.breakTimeMultiplier == 1.0) rampage.breakTimeMultiplier = 3.0;
                if (rampage.maxBreakTicks == 100) rampage.maxBreakTicks = 300;
                if (tools.toolItems.equals(java.util.List.of(
                        "minecraft:wooden_pickaxe", "minecraft:wooden_pickaxe", "minecraft:stone_pickaxe",
                        "minecraft:stone_pickaxe", "minecraft:iron_pickaxe",
                        "minecraft:wooden_shovel", "minecraft:stone_shovel", "minecraft:iron_shovel"))) {
                    tools.toolItems = new Tools().toolItems;
                }
                configVersion = 6;
            }

            if (configVersion < 7) { // копают всё ещё легко; изменённые вручную значения не трогаем
                if (dig.timeMultiplier == 4.0) dig.timeMultiplier = 6.0;
                if (dig.maxTunnels == 2) dig.maxTunnels = 1;
                if (dig.sapperChance == 0.1) dig.sapperChance = 0.05;
                configVersion = 7;
            }

            // Защита ключевых числовых параметров от отрицательных/бесконечных значений.
            parkour.giveBlocksChance = clamp01(parkour.giveBlocksChance);
            parkour.giveBlocksCount = Math.max(1, Math.min(64, parkour.giveBlocksCount));
            sound.hearingMultiplier = Math.max(0.0, Math.min(10.0, finiteOr(sound.hearingMultiplier, 1.0)));
            sound.noiseLifetimeTicks = Math.max(1, Math.min(1200, sound.noiseLifetimeTicks));
            sound.investigateTimeoutTicks = Math.max(1, Math.min(72000, sound.investigateTimeoutTicks));
            sound.lookAroundTicks = Math.max(1, Math.min(1200, sound.lookAroundTicks));
            dig.memoryTicks = Math.max(1, Math.min(72000, dig.memoryTicks));
            dig.soundMinHardness = Math.max(0.0, Math.min(50.0, finiteOr(dig.soundMinHardness, 3.0)));
            dig.maxDistance = Math.max(2.0, Math.min(256.0, finiteOr(dig.maxDistance, 40.0)));
            dig.maxSteps = Math.max(1, Math.min(512, dig.maxSteps));
            dig.maxBreakTicks = Math.max(1, Math.min(1200, dig.maxBreakTicks));
            dig.minAggressionLevel = Math.max(0, Math.min(4, dig.minAggressionLevel));
            dig.noToolMaxHardness = Math.max(0.0, Math.min(50.0, finiteOr(dig.noToolMaxHardness, 3.0)));
            dig.sapperChance = clamp01(dig.sapperChance);
            dig.searchNodes = Math.max(100, Math.min(10000, dig.searchNodes));
            restore.chance = clamp01(restore.chance);
            restore.dropChance = clamp01(restore.dropChance);
            restore.delaySeconds = Math.max(0, Math.min(86400, restore.delaySeconds));
            restore.maxEntries = Math.max(1, Math.min(100000, restore.maxEntries));
        }

        private static double clamp01(double value) {
            return Math.max(0.0, Math.min(1.0, finiteOr(value, 0.0)));
        }

        private static double finiteOr(double value, double fallback) {
            return Double.isFinite(value) ? value : fallback;
        }
    }

}
