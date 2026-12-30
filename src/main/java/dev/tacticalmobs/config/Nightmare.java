package dev.tacticalmobs.config;

import java.util.*;
import static dev.tacticalmobs.config.Defaults.list;

/** Кошмарная луна: редкий усиленный вариант кровавой (нужен features.bloodMoon). */
public class Nightmare {
    public double chance = 0.05;
    /** Каждая ночь кошмарная (для проверки). */
    public boolean forceAlways = false;
    /** Повелитель кошмара: босс кошмарной ночи. */
    public boolean boss = true;
    /** Через сколько секунд после начала ночи он появляется. */
    public int bossDelaySeconds = 90;
    public String startMessage = "Небо зеленеет. Начинается кошмар...";
    public String endMessage = "Кошмар окончен.";
    public String barTitle = "Кошмарная луна";
    public String music = "minecraft:music_disc.pigstep";
    /** Длина трека в секундах: после неё музыка запускается снова. */
    public int musicSeconds = 150;
    /** Шанс каждой из частей брони; нагрудник выдаётся всегда. */
    public double armorPieceChance = 0.5;
    /** Награды кошмарной ночи (щедрее кровавой, опыта вдвое больше). */
    public List<Reward> rewardTable = new ArrayList<>(List.of(
            new Reward("minecraft:diamond", 1.0, 2, 5),
            new Reward("minecraft:experience_bottle", 1.0, 8, 16),
            new Reward("minecraft:golden_apple", 0.7, 1, 4),
            new Reward("minecraft:gold_block", 0.55, 1, 4),
            new Reward("minecraft:iron_block", 0.55, 2, 6),
            new Reward("minecraft:emerald", 0.5, 5, 12),
            new Reward("minecraft:golden_carrot", 0.5, 8, 16),
            new Reward("minecraft:ender_pearl", 0.45, 3, 8),
            new Reward("minecraft:obsidian", 0.4, 4, 12),
            new Reward("minecraft:spectral_arrow", 0.4, 16, 48),
            new Reward("minecraft:blaze_rod", 0.35, 2, 6),
            new Reward("minecraft:netherite_scrap", 0.3, 1, 2),
            new Reward("minecraft:ghast_tear", 0.25, 1, 4),
            new Reward("minecraft:ender_eye", 0.25, 2, 5),
            new Reward("minecraft:emerald_block", 0.2, 1, 3),
            new Reward("minecraft:totem_of_undying", 0.2, 1, 1),
            new Reward("minecraft:diamond_pickaxe", 0.15, 1, 1),
            new Reward("minecraft:diamond_sword", 0.15, 1, 1),
            new Reward("minecraft:diamond_chestplate", 0.12, 1, 1),
            new Reward("minecraft:diamond_helmet", 0.12, 1, 1),
            new Reward("minecraft:diamond_leggings", 0.12, 1, 1),
            new Reward("minecraft:diamond_boots", 0.12, 1, 1),
            new Reward("minecraft:shulker_shell", 0.12, 1, 2),
            new Reward("minecraft:wind_charge", 0.25, 4, 12),
            new Reward("minecraft:breeze_rod", 0.15, 1, 4),
            new Reward("minecraft:diamond_block", 0.1, 1, 2),
            new Reward("minecraft:trident", 0.08, 1, 1),
            new Reward("minecraft:enchanted_golden_apple", 0.08, 1, 1),
            new Reward("minecraft:wither_skeleton_skull", 0.06, 1, 1),
            new Reward("minecraft:netherite_upgrade_smithing_template", 0.06, 1, 1),
            new Reward("minecraft:netherite_ingot", 0.05, 1, 1),
            new Reward("minecraft:music_disc_pigstep", 0.05, 1, 1),
            new Reward("minecraft:heart_of_the_sea", 0.05, 1, 1),
            new Reward("minecraft:echo_shard", 0.1, 1, 3),
            new Reward("minecraft:elytra", 0.02, 1, 1),
            new Reward("minecraft:mace", 0.02, 1, 1),
            new Reward("minecraft:nether_star", 0.02, 1, 1)));
    public List<String> armorMobs = list(
            "minecraft:zombie", "minecraft:husk", "minecraft:drowned", "minecraft:zombie_villager",
            "minecraft:skeleton", "minecraft:stray", "minecraft:bogged");
}
