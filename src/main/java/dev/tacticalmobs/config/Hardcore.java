package dev.tacticalmobs.config;

import java.util.*;
import static dev.tacticalmobs.config.Defaults.list;

/** Дополнительные усложнения. */
public class Hardcore {
    /** Вожак: двойное здоровье, ближние мобы получают скорость и силу. В кошмар встречается вдвое чаще. */
    public boolean leaders = true;
    public double leaderChance = 0.05;
    public double leaderRadius = 12;
    public String leaderName = "Вожак";
    /** Прыжок на игрока с 3-7 блоков; шанс в секунду. */
    public boolean leap = true;
    public double leapChance = 0.2;
    public List<String> leapMobs = list("minecraft:zombie", "minecraft:husk", "minecraft:zombie_villager");
    /** Захват: прямой удар моба может замедлить игрока. */
    public boolean grab = true;
    public double grabChance = 0.3;
    public int grabTicks = 40;
}
