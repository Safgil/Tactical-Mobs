package dev.tacticalmobs.config;

import java.util.*;

public class Sprint {
    /** +35% к скорости. */
    public double speedBonus = 0.35;
    /** Небольшой спринт крипера (+15%). Крипер бежит, только когда игрок на него не смотрит. */
    public double creeperSpeedBonus = 0.15;
    public int maxStaminaTicks = 100;
    public double regenPerTick = 0.5;
    public int minStaminaToStart = 40;
    public double minDistance = 5;
    public double maxDistance = 28;
}
