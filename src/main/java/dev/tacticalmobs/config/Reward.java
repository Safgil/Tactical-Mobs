package dev.tacticalmobs.config;

import java.util.*;

public class Reward {
    public String item;
    public double chance;
    public int min;
    public int max;

    public Reward() {}

    public Reward(String item, double chance, int min, int max) {
        this.item = item;
        this.chance = chance;
        this.min = min;
        this.max = max;
    }
}
