package dev.tacticalmobs.config;

import java.util.*;
import static dev.tacticalmobs.config.Defaults.list;

/** Класс «джаггернаут»: медленный танк, ломающий блоки почти мгновенно. */
public class Juggernaut {
    public boolean enabled = true;
    /** Шанс для подходящего моба; в кровавую и кошмарную ночь вдвое выше. */
    public double chance = 0.01;
    public List<String> mobs = list("minecraft:zombie", "minecraft:husk");
    public String name = "Джаггернаут";
    /** Здоровье обычного зомби 20. */
    public double health = 100;
    /** 0.2 = на 20% медленнее. */
    public double slowdown = 0.2;
    public int breakTicks = 3;
}
