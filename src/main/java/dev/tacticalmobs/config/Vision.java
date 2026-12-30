package dev.tacticalmobs.config;

import java.util.*;
import static dev.tacticalmobs.config.Defaults.list;

public class Vision {
    /** Блоки, сквозь которые мобы видят. Префикс # = тег блоков. */
    public List<String> seeThroughBlocks = list(
            "#c:glass_blocks", "#c:glass_panes", "#minecraft:leaves", "minecraft:iron_bars");
    /** Блоки, которые мобы ближнего боя умеют ломать. */
    public List<String> breakableBlocks = list(
            "#c:glass_blocks", "#c:glass_panes", "#minecraft:leaves", "#minecraft:wooden_doors",
            "#minecraft:fence_gates", "#minecraft:wooden_fences", "#minecraft:wooden_trapdoors");
    /** Блоки, которые разбиваются попаданием стрелы/трезубца. */
    public List<String> projectileBreakable = list("#c:glass_blocks", "#c:glass_panes");
    /** Дальность «дополнительного» зрения сквозь прозрачные блоки. */
    public double maxSeeDistance = 40.0;
    /** Сколько тиков моб ломает преграду (анимация трещин). */
    public int breakTicks = 40;
}
