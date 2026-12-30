package dev.tacticalmobs.config;

import java.util.*;
import static dev.tacticalmobs.config.Defaults.list;

/** Эндермен: если игрок САМ подошёл очень близко, меняет его местоположение. */
public class Enderman {
    public double triggerDistance = 3.0;
    /** Разозлённый эндермен переносит к игроку мобов, которые дальше summonMinDistance. */
    public boolean summonMobs = true;
    /** Джаггернаут выбирается раньше всех из teleportPriority. */
    public boolean juggernautFirst = true;
    public double summonMinDistance = 10.0;
    /** Задержка перед телепортом (игрок видит частицы и слышит звук). */
    public int windupTicks = 25;
    public int cooldownTicks = 600;
    public double searchRadius = 48;
    /** Радиус поиска игрока, скрытого за препятствием. */
    public double obstructionSearchRadius = 32.0;
    /** Переносить враждебного моба к игроку, скрытому за препятствием. */
    public boolean teleportMobToHiddenPlayer = true;
    /** Если в списке никого нет рядом, телепортировать к любому ближайшему враждебному мобу. */
    public boolean fallbackToAnyHostile = true;
    /** Value-список приоритета: цели проверяются сверху вниз, первым идёт крипер. */
    public List<String> teleportPriority = list(
            "minecraft:creeper", "minecraft:witch", "minecraft:ravager", "minecraft:evoker",
            "minecraft:vindicator", "minecraft:pillager", "minecraft:skeleton", "minecraft:stray",
            "minecraft:husk", "minecraft:drowned", "minecraft:zombie", "minecraft:spider",
            "minecraft:cave_spider", "minecraft:phantom", "minecraft:silverfish", "minecraft:endermite");
}
