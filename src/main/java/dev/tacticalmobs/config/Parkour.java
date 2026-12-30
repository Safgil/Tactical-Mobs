package dev.tacticalmobs.config;

import java.util.*;
import static dev.tacticalmobs.config.Defaults.list;

public class Parkour {
    public List<String> buildBlocks = list(
            "minecraft:cobblestone", "minecraft:dirt", "minecraft:oak_planks", "minecraft:spruce_planks",
            "minecraft:netherrack", "minecraft:cobbled_deepslate", "minecraft:stone");
    /** Дополнительные «строительные» блоки (можно теги #...). Нужны, чтобы моб мог ставить то, что добыл/подобрал. */
    public List<String> extraBuildBlocks = list(
            "#minecraft:base_stone_overworld", "#minecraft:planks", "#minecraft:dirt");
    public int maxBridgeGap = 3;
    public int pillarMaxHeight = 8;
    public int placeCooldownTicks = 6;
    /** Шанс, что моб при появлении получит стак строительных блоков в левую руку. */
    public double giveBlocksChance = 0.15;
    public int giveBlocksCount = 16;
    public String giveBlocksItem = "minecraft:cobblestone";
}
