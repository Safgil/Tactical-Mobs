package dev.tacticalmobs.config;

import java.util.*;
import static dev.tacticalmobs.config.Defaults.list;

public class Tactics {
    public double callForHelpRadius = 20;
    public double retreatHealthFraction = 0.25;
    public int coverSearchRadius = 10;
    public int webCooldownTicks = 400;
    public int webDespawnTicks = 200;
    public double webMaxDistance = 8;
    public int lightSabotageMaxLevel = 7;
    public int lightSabotageRadius = 8;
    public List<String> lightBlocks = list(
            "minecraft:torch", "minecraft:wall_torch", "minecraft:soul_torch", "minecraft:soul_wall_torch",
            "minecraft:lantern", "minecraft:soul_lantern");
    /** Полный угол «конуса обзора» игрока, в котором крипер считает себя замеченным. */
    public double creeperViewConeDegrees = 100;
    public double creeperMinApproachDistance = 3.5;
    /** Стрелок отскакивает, если игрок ближе этой дистанции. */
    public double kiteTriggerDistance = 5.0;
    public double kiteRetreatDistance = 10;
    public int kiteCooldownTicks = 80;
    /** Фланговый обход: расстояние от игрока, угол от линии «моб - игрок», границы дистанции. */
    public double flankDistance = 5.0;
    public double flankAngleDegrees = 55;
    public double flankMinDistance = 7;
    public double flankMaxDistance = 24;
    /** Сколько тиков моб ищет игрока в последней точке, где его видел. */
    public int lastSeenSearchTicks = 400;
}
