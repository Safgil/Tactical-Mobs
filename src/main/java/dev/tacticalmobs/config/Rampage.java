package dev.tacticalmobs.config;

import java.util.*;

/** Буйство на максимальном уровне агрессии: моб ломает ВСЕ блоки, которые мешают добраться до игрока. */
public class Rampage {
    public double maxDistance = 32;
    /** Ломать даже неразрушимые блоки (бедрок, барьеры, командные блоки, рамки портала). */
    public boolean breakUnbreakable = false;
    public int unbreakableTicks = 160;
    /** Время ломания как у игрока (твёрдость * 30 / скорость инструмента), с множителем и пределом. */
    public double breakTimeMultiplier = 3.0;
    public int maxBreakTicks = 300;
}
