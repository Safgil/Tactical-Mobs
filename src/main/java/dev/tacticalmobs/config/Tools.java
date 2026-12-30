package dev.tacticalmobs.config;

import java.util.*;
import static dev.tacticalmobs.config.Defaults.list;

/** Кирки/лопаты у мобов, подбор и добыча блоков. */
public class Tools {
    /** Шанс получить инструмент при появлении (если основная рука пуста). */
    public double giveToolChance = 0.2;
    /** Список инструментов; повтор записи = больший шанс. Кирок тут нет: их получают только сапёры (dig.sapperChance). */
    public List<String> toolItems = list(
            "minecraft:wooden_shovel", "minecraft:stone_shovel", "minecraft:iron_shovel");
    /** Какие блоки моб согласен добывать (чтобы не разносить постройки игрока). Префикс # = тег. */
    public List<String> mineBlocks = list(
            "#minecraft:base_stone_overworld", "minecraft:cobblestone", "minecraft:cobbled_deepslate",
            "minecraft:netherrack", "#minecraft:dirt");
    /**
     * Добавляется к mineBlocks (отдельное поле, чтобы старые конфиги тоже получили эти блоки).
     * В 26.2 тег #minecraft:dirt не включает блоки с травой, поэтому они перечислены явно.
     */
    public List<String> mineBlocksExtra = list(
            "minecraft:grass_block", "minecraft:podzol", "minecraft:mycelium", "minecraft:coarse_dirt");
    /** Моб без кирки/лопаты может копать руками то, что не требует инструмента (земля, трава). */
    public boolean mineByHand = true;
    /** Писать в лог причины решений GatherBlocksGoal (для отладки; много строк). */
    public boolean debug = false;
    /** Сколько блоков моб хочет иметь про запас (добывает/подбирает, пока не наберёт). */
    public int wantedBlocks = 8;
    /** Радиус поиска упавших блоков. */
    public double gatherRadius = 12;
    /** Насколько далеко от линии «моб - игрок» может лежать блок, чтобы считаться «по пути». */
    public double wayCorridor = 3.5;
    /** Радиус поиска блока для добычи вокруг моба. */
    public int mineRadius = 4;
    /** Множитель времени добычи (1.0 = как у игрока без чар) и верхний предел в тиках. */
    public double mineTimeMultiplier = 1.5;
    public int maxMineTicks = 100;
    /** Изнашивать инструмент моба при добыче. */
    public boolean damageTools = true;
    /**
     * Моб умеет ломать блоки над головой: потолок, мешающий пилларить, и блоки сверху как источник материала.
     * Работает, если включён features.mineBlocks и есть подходящий инструмент (или mineByHand для мягких блоков).
     */
    public boolean mineAbove = true;
    /** Разрешить мобу раскапывать блоки, которые он сам поставил (пиллар/мост). По умолчанию нет: иначе башня не растёт. */
    public boolean mineOwnPlacedBlocks = false;
}
