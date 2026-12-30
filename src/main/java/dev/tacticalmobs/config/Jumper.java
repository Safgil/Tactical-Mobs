package dev.tacticalmobs.config;

import java.util.*;
import static dev.tacticalmobs.config.Defaults.list;

/** Класс «джампер»: редкий моб, способный перепрыгивать препятствия и подниматься примерно на 10 блоков. */
public class Jumper {
    public boolean enabled = true;
    public double chance = 0.008;
    public List<String> mobs = list("minecraft:zombie", "minecraft:husk", "minecraft:zombie_villager", "minecraft:skeleton", "minecraft:stray");
    public String name = "Джампер";
    public double minDistance = 4.0;
    public double maxDistance = 20.0;
    public double verticalVelocity = 1.35;
    public double horizontalSpeed = 0.85;
    public int cooldownTicks = 100;
}
