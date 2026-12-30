package dev.tacticalmobs.config;

import java.util.*;

/** Восстановление блоков, сломанных мобами. */
public class Restore {
    public boolean enabled = true;
    /** Вероятность, что сломанный мобом блок будет восстановлен (0.10 = 10%). */
    public double chance = 0.10;
    /** Шанс, что сломанный (не восстанавливаемый и не подобранный мобом) блок выпадет предметом. */
    public double dropChance = 0.25;
    public int delaySeconds = 300;
    public int maxEntries = 4096;
}
