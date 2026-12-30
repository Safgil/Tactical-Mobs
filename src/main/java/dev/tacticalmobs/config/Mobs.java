package dev.tacticalmobs.config;

import java.util.*;
import static dev.tacticalmobs.config.Defaults.list;

/** Какие мобы получают какие умения (ID сущностей). */
public class Mobs {
    /** Умеют открывать двери и нажимать кнопки/рычаги. */
    public List<String> smartMobs = list(
            "minecraft:zombie", "minecraft:husk", "minecraft:drowned", "minecraft:zombie_villager",
            "minecraft:skeleton", "minecraft:stray", "minecraft:bogged",
            "minecraft:pillager", "minecraft:vindicator", "minecraft:evoker");
    /** Ближний бой: подходят и ломают преграды с анимацией трещин. */
    public List<String> barrierBreakers = list(
            "minecraft:zombie", "minecraft:husk", "minecraft:drowned", "minecraft:zombie_villager",
            "minecraft:vindicator", "minecraft:spider", "minecraft:cave_spider");
    /** Могут получить строительные блоки и строить (пиллар/мосты). */
    public List<String> builders = list(
            "minecraft:zombie", "minecraft:husk", "minecraft:skeleton", "minecraft:stray",
            "minecraft:pillager", "minecraft:vindicator");
    /** Мобы, которые могут появиться с киркой/лопатой в основной руке (должны быть и в builders). */
    public List<String> miners = list("minecraft:zombie", "minecraft:husk");
    /** Мобы, которые на максимальной агрессии ломают любые блоки (см. rampage). */
    public List<String> rampagers = list(
            "minecraft:zombie", "minecraft:husk", "minecraft:drowned", "minecraft:zombie_villager",
            "minecraft:vindicator", "minecraft:ravager", "minecraft:spider", "minecraft:cave_spider",
            "minecraft:skeleton", "minecraft:stray", "minecraft:bogged");
    /** Мобы, которые прокапывают тоннель к спрятавшемуся игроку (см. dig). */
    public List<String> diggers = list(
            "minecraft:zombie", "minecraft:husk", "minecraft:drowned", "minecraft:zombie_villager",
            "minecraft:vindicator", "minecraft:ravager", "minecraft:skeleton", "minecraft:stray",
            "minecraft:bogged", "minecraft:spider", "minecraft:cave_spider");
    /** Мобы, которые саботируют освещение. */
    public List<String> lightSaboteurs = list(
            "minecraft:zombie", "minecraft:husk", "minecraft:skeleton", "minecraft:stray",
            "minecraft:pillager", "minecraft:vindicator");
    /** Стрелки, которые отскакивают, когда игрок подошёл вплотную. */
    public List<String> kiters = list(
            "minecraft:skeleton", "minecraft:stray", "minecraft:bogged", "minecraft:pillager");
    /** Ближники, которые обходят игрока с флангов, если их несколько. */
    public List<String> flankers = list(
            "minecraft:zombie", "minecraft:husk", "minecraft:drowned", "minecraft:zombie_villager",
            "minecraft:vindicator");
    /** Горящие на солнце мобы, которые ищут тень. */
    public List<String> shadeSeekers = list(
            "minecraft:zombie", "minecraft:zombie_villager", "minecraft:skeleton", "minecraft:bogged",
            "minecraft:drowned");
    /** Союзники паука для комбо с паутиной. */
    public List<String> webComboAllies = list(
            "minecraft:zombie", "minecraft:husk", "minecraft:zombie_villager", "minecraft:creeper");
}
