package dev.tacticalmobs.config;

import java.util.*;
import static dev.tacticalmobs.config.Defaults.dlist;

public class Dig {
    /** Ниже этого уровня агрессии моб не копает. */
    public int minAggressionLevel = 2;
    /** Предел твёрдости по уровням агрессии (индекс = уровень). */
    public List<Double> maxHardness = dlist(0.7, 0.7, 0.7, 1.6, 3.0);
    /** Сколько тиков моб помнит клетку, где последний раз видел цель, и копает к ней (600 = 30 с). */
    public int memoryTicks = 600;
    /** Предел твёрдости не ниже этого, когда моб копает на звук (3.0 = камень, булыжник, доски, глубинный сланец). */
    public double soundMinHardness = 0.7;
    /** Дальше этого расстояния до цели моб не копает. */
    public double maxDistance = 40;
    /** Максимум шагов (клеток) за один прокоп. */
    public int maxSteps = 64;
    /** Ниже максимального уровня не вскрывать блоки, рядом с которыми вода или лава. */
    public boolean avoidFluids = true;
    /** Не ломать блоки с данными (сундуки, печи, спавнеры). */
    public boolean skipBlockEntities = true;
    public double timeMultiplier = 6.0;
    public int maxBreakTicks = 400;
    /** Писать в лог решения прокопа и причины, по которым моб не копает (много строк). */
    public boolean debug = false;
    /** Показывать частицами планируемый проход (END_ROD) и целевую клетку (зелёные звёзды). */
    public boolean showParticles = false;
    /** Командный прокоп: один копает, остальные идут следом. */
    public boolean teamDig = true;
    /** Максимум одновременных ходов к одной цели (1-4). Работает при teamDig. */
    public int maxTunnels = 1;
    /** Форма прохода: "funnel" (воронка), "cylinder" (круглый 3x3) или "tunnel" (узкий 1x2). */
    public String shape = "funnel";
    /** Примерно сколько мобов приходится на один ход. */
    public int mobsPerTunnel = 2;
    /** В каком радиусе от игрока считать копателей. */
    public double countRadius = 40;
    /** Насколько боковой ход отходит в сторону от прямого. */
    public int flankRadius = 6;
    /** Во сколько раз быстрее копают и меньше отдыхают между попытками (1.0 = как раньше). */
    public double activity = 1.0;
    /** Предел твёрдости не ниже этого на любом уровне агрессии (0 = без нижней границы). */
    public double minHardness = 0.0;
    /** Сколько шагов копатель работает, прежде чем уступить место другому (0 = не уступать). */
    public int shiftSteps = 8;
    /** Сколько обходных шагов подряд можно сделать, если прямой путь заделан слишком твёрдым блоком. */
    public int maxDetours = 8;
    /** Вода в проходе не отменяет шаг: моб проплывает. */
    public boolean swimThroughWater = true;
    /** Очки агрессии за каждый сломанный при прокопе блок. */
    public double aggressionPerBlock = 0.5;
    /** Копать к последней точке, где видели игрока, если сам он уже вне поля зрения. */
    public boolean digToLastSeen = true;
    /** Твёрдые блоки берут только сапёры (моб с киркой в основной руке) и джаггернаут. Действует и на буйство. */
    public boolean sappersOnly = true;
    /** Предел твёрдости без кирки (0.7 = земля, песок, гравий, стекло; камень уже только сапёрам). */
    public double noToolMaxHardness = 0.7;
    /** Шанс, что добытчик (mobs.miners) появится сапёром с каменной или железной киркой. */
    public double sapperChance = 0.05;
    /** Выбирать самый быстрый путь (дыра, тонкая или мягкая стена), а не ломиться по прямой. */
    public boolean weakSpots = true;
    /** Сколько клеток просматривать при поиске пути: больше = умнее, но тяжелее для сервера. */
    public int searchNodes = 1200;
}
