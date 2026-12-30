package dev.tacticalmobs.config;

import java.util.*;

/** Включение/выключение отдельных механик. */
public class Features {
    public boolean seeThroughGlass = true;
    public boolean breakBarriers = true;
    public boolean shootGlass = true;
    public boolean soundTracking = true;
    public boolean voiceChat = true;
    public boolean investigate = true;
    public boolean pillaring = true;
    public boolean bridging = true;
    public boolean openDoors = true;
    public boolean pressButtons = true;
    public boolean ignoreFriendlyFire = true;
    public boolean creeperAmbush = true;
    public boolean sprint = true;
    public boolean callForHelp = true;
    public boolean retreatAndHeal = true;
    public boolean coverFromArrows = true;
    public boolean spiderWebCombo = true;
    public boolean lightSabotage = true;
    public boolean creeperSprint = true;
    public boolean endermanSwap = true;
    public boolean kiting = true;
    public boolean flanking = true;
    public boolean searchLastSeen = true;
    public boolean seekShade = true;
    /** Подбирать лежащие блоки, если это выгодно (игрок на высоте / блок по пути). */
    public boolean gatherBlocks = true;
    /** Добывать блоки киркой/лопатой, если блоков нет, а они нужны. */
    public boolean mineBlocks = true;
    /** Прокапывать тоннель к игроку, который спрятался (твёрдость блоков зависит от уровня агрессии, см. dig). */
    public boolean digToTarget = true;
    /** Уважать игровое правило mobGriefing: если оно выключено, мобы ничего не ломают. */
    public boolean respectMobGriefing = true;
    /** Крипер подрывается у стены, за которой спрятался игрок. */
    public boolean creeperBreach = true;
    /** Раз в 5 секунд проверять, не изменился ли файл конфига, и перечитывать его без перезапуска. */
    public boolean hotReload = true;
    /** Выдавать мобам кирки/лопаты при появлении. */
    public boolean spawnWithTools = true;
    /** Уровни агрессии: копятся по ходу охоты и дают бусты характеристик. */
    public boolean aggression = true;
    /** На максимальном уровне агрессии моб ломает любые блоки на пути к игроку. */
    public boolean rampage = true;
    /** Ночное событие «кровавая луна». */
    public boolean bloodMoon = true;
}
