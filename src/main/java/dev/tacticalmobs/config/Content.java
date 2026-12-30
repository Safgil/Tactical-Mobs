package dev.tacticalmobs.config;

import java.util.*;

/** Кровавая луна: некоторые ночи мобы сразу в ярости и стягиваются к игрокам. */
public class Content {
    public boolean specialNights = true;
    /** Сколько первых игровых дней нового мира без особых, кровавых и кошмарных ночей. */
    public int graceDays = 3;
    public double siegeChance = 0.05;
    public double fogChance = 0.05;
    public double stormChance = 0.04;
    public double spiderChance = 0.04;
    public double endChance = 0.03;
    public double goldChance = 0.03;
    public double undermineChance = 0.04;
    public double eclipseChance = 0.04;
    public double jumpersChance = 0.02;
    public double titansChance = 0.015;
    public double thievesChance = 0.03;
    public double silentChance = 0.04;
    public double frostChance = 0.04;
    public double meteorsChance = 0.05;
    /** Крюкач, знаменосец, поджигатель: шанс на игрока каждые 10 секунд ночи. */
    public boolean newFoes = true;
    public double foeChance = 0.08;
    /** Поджигатели выжигают дерево (нужен ещё gamerule mobGriefing). */
    public boolean arson = true;
    /** Боссы в мороз, ночь воров и паучье гнездо. */
    public boolean nightBosses = true;
    /** В особую ночь вместо смерти нокаут, если рядом есть напарник. */
    public boolean revive = true;
    public int reviveSeconds = 30;
    /** Сколько раз за ночь одного игрока можно отправить в нокаут вместо смерти. */
    public int revivesPerNight = 2;
    /** Итоги особой ночи в чат. */
    public boolean dawnReport = true;
    /** Отряд визер-скелетов в Незере. */
    public boolean netherHunt = true;
    /** Заклятый враг: убивший игрока моб возвращается следующей ночью. */
    public boolean nemesis = true;
    /** Ночные набеги на деревню рядом с игроком. */
    public boolean villageRaid = true;
    /** Метеориты в звездопад пробивают кратеры (блоки пропадают навсегда). */
    public boolean meteorCraters = true;
    /** Сколько кратеров самое большее за одну ночь на весь сервер. Остальные метеоры падают без разрушений. */
    public int meteorCratersPerNight = 2;
    /** Шансы метеоритов 1-10 (веса, от маленького к большому). */
    public double[] meteorSizeChances = {22, 18, 15, 12, 10, 8, 6, 4, 3, 2};
    /** Шансы скорости (веса): медленная, средняя, быстрая, максимальная. */
    public double[] meteorSpeedChances = {40, 30, 20, 10};
    public boolean achievements = true;
    /** Кампания кошмара: большие осады раз в campaignDays дней, печати и финал (/campaign). */
    public boolean campaign = true;
    public int campaignDays = 7;
    /** Лагеря мобов, растущие каждую ночь. */
    public boolean camps = true;
    /** Шкала угрозы и охотничьи отряды (/threat). */
    public boolean threat = true;
    /** Турели, шипы и стражи (/defense). */
    public boolean defense = true;
    /** Мобы подстраиваются под тактику игрока (/tactics). */
    public boolean learning = true;
    /** Шанс появления нового лагеря в начале ночи. */
    public double campChance = 0.25;
    /** Сердце базы (магнетит). */
    public boolean heart = true;
    /** Как часто меняется ассортимент лавки (и пополняется запас), в минутах. */
    public int shopRestockMinutes = 10;
    /** Сколько товаров вкладки показывается (не больше 36) на каждой вкладке. */
    public int shopItemsPerTab = 12;
    public int maxMobsNearPlayer = 40;
    public boolean bloodBoss = true;
    public int bossKillsRequired = 20;
    public boolean specialMobs = true;
    public double commanderChance = 0.03;
    public double shamanChance = 0.03;
    public double shieldChance = 0.05;
    public boolean decoy = true;
    public boolean traps = true;
    public int maxTrapsPerPlayer = 16;
    public boolean contracts = true;
    /** Перки за жетоны (/perks). */
    public boolean perks = true;
    /** Эффекты уникальных предметов (/crafts). */
    public boolean artifacts = true;
    /** Редкие уникальные мобы и множители их шанса в особые луны. */
    public boolean uniqueMobs = true;
    /** Шанс подрывника на каждого ночного крипера (0.02 = 2%), до множителей пресета и луны. */
    public double bomberChance = 0.02;
    public double uniqueBloodBonus = 3.0;
    public double uniqueNightmareBonus = 6.0;

    /** Обновление с 2.4: старые шансы по умолчанию уменьшаются, изменённые вручную не трогаем. */
    void rebalanceNights() {
        if (siegeChance == 0.08) siegeChance = 0.05;
        if (fogChance == 0.10) fogChance = 0.05;
        if (stormChance == 0.07) stormChance = 0.04;
        if (spiderChance == 0.07) spiderChance = 0.04;
        if (endChance == 0.05) endChance = 0.03;
        if (goldChance == 0.05) goldChance = 0.03;
    }
}
