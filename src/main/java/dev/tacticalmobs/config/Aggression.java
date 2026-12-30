package dev.tacticalmobs.config;

import java.util.*;
import static dev.tacticalmobs.config.Defaults.dlist;

/**
 * Агрессия: очки копятся, пока моб охотится на игрока и когда его бьёт игрок, и убывают без цели.
 * Все списки «по уровням» имеют длину thresholds.size(): индекс = номер уровня (0 = без буста).
 */
public class Aggression {
    /** Сколько очков нужно для уровня N (индекс = уровень). Последний уровень = максимальный. */
    public List<Double> thresholds = dlist(0, 30, 80, 150, 250);
    /** Общий множитель скорости набора агрессии (охота, укрытие игрока, удары). */
    public double gainMultiplier = 2.5;
    public double gainPerSecondHunting = 1.0;
    public double gainOnHurtByPlayer = 4.0;
    public double decayPerSecond = 0.5;
    /** Бусты по уровням. speed/damage/health/followRange: доля от базового значения (0.25 = +25%). */
    public List<Double> speedBonus = dlist(0, 0.05, 0.10, 0.15, 0.25);
    public List<Double> damageBonus = dlist(0, 0.10, 0.25, 0.50, 1.00);
    public List<Double> healthBonus = dlist(0, 0, 0.10, 0.25, 0.50);
    public List<Double> followRangeBonus = dlist(0, 0.10, 0.25, 0.50, 1.00);
    /** Сопротивление отбрасыванию (прибавляется, 1.0 = полный иммунитет). */
    public List<Double> knockbackResistance = dlist(0, 0, 0.10, 0.30, 0.60);
    public boolean particles = true;
    public boolean levelUpSound = true;
    /** Дополнительные очки в секунду, пока игрок прячется за блоками. */
    public double gainPerSecondHidden = 0.5;
}
