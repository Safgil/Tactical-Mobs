package dev.tacticalmobs.config;

import java.util.*;

/**
 * Внезапный взрыв крипера: если игрок спрятался за блоками, крипер выбирает точку у стены на расстоянии
 * minSpotDistance..maxSpotDistance от игрока, где меньше всего его сородичей, тихо подходит и поджигает фитиль.
 */
public class CreeperBreach {
    public int minAggressionLevel = 0;
    /** Расстояние от точки взрыва до игрока (в блоках). */
    public double minSpotDistance = 2.0;
    public double maxSpotDistance = 4.5;
    /** Допустимая толщина стены между точкой и игроком (в блоках). */
    public int maxWall = 3;
    /** Не работает, если крипер дальше этого расстояния от игрока. */
    public double maxDistance = 28;
    /** Радиус, в котором считаются сородичи (другие криперы и точки, выбранные ими). */
    public double kinRadius = 7;
    public boolean debug = false;
}
