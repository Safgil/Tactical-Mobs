package dev.tacticalmobs.config;

import java.util.*;

/**
 * Прокоп к спрятавшемуся игроку. Что можно ломать, зависит от уровня агрессии:
 * maxHardness[уровень] = предел твёрдости блока (земля 0.5, камень 1.5, глубинный сланец 3, обсидиан 50),
 * -1 = без предела. Неразрушимые блоки (бедрок) только на максимальном уровне и при rampage.breakUnbreakable.
 */
public class Bridge {
    /** Разведка лавы и воды между мобом и целью и стройка моста. Работает для mobs.builders при features.bridging. */
    public boolean enabled = true;
    /** Самая широкая переправа, за которую моб берётся (не больше 62: блоки должны уместиться в стак). */
    public int maxWidth = 24;
    /** Дальше этого расстояния по горизонтали разведка не делается. */
    public double maxScan = 32;
    /** Строить мост и через воду, если блоков уже хватает. Ради воды блоки не добываются. */
    public boolean overWater = true;
    public int minWaterWidth = 3;
    /** Ради моста через лаву моб может добывать камень из tools.mineBlocks голыми руками. */
    public boolean handMining = true;
    /** Радиус поиска блоков, когда они нужны для моста через лаву. */
    public int mineRadius = 8;
    /** Писать в лог решения о переправе. */
    public boolean debug = false;
}
