package dev.tacticalmobs.content;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/**
 * Случайные награды за контракты по сложности (1-3).
 * Запись "предмет:мин:макс"; звёздочка перед предметом означает «с чарами».
 */
final class ContractRewards {
    private ContractRewards() {}

    private static final List<String> SIMPLE = List.of(
            "coal:8:20", "iron_ingot:3:8", "copper_ingot:8:20", "gold_ingot:2:5", "redstone:8:20", "lapis_lazuli:6:14",
            "bread:5:10", "cooked_beef:4:10", "cooked_porkchop:4:10", "golden_carrot:2:5", "apple:4:10", "pumpkin_pie:3:6",
            "honey_bottle:2:4", "torch:16:40", "arrow:12:32", "snowball:8:16", "ladder:8:20", "rail:16:32",
            "glass:12:24", "leather:3:8", "string:4:10", "bone_meal:10:24", "gunpowder:2:6", "book:2:5",
            "lantern:3:8", "oak_log:12:32", "clay_ball:10:24", "experience_bottle:3:6", "compass:1:1", "bucket:1:2");

    private static final List<String> MEDIUM = List.of(
            "iron_ingot:10:22", "gold_ingot:6:14", "emerald:4:10", "diamond:1:3", "ender_pearl:2:5", "experience_bottle:8:16",
            "golden_apple:1:3", "golden_carrot:8:14", "obsidian:4:10", "tnt:2:5", "slime_ball:4:10", "quartz:10:24",
            "amethyst_shard:8:18", "glowstone_dust:8:20", "spectral_arrow:16:32", "blaze_rod:2:4", "phantom_membrane:2:4", "name_tag:1:1",
            "saddle:1:1", "spyglass:1:1", "shield:1:1", "anvil:1:1", "cobweb:4:10", "campfire:1:3",
            "powered_rail:8:16", "*iron_sword:1:1", "*iron_pickaxe:1:1", "*iron_chestplate:1:1", "*iron_helmet:1:1", "*bow:1:1",
            "*crossbow:1:1", "*fishing_rod:1:1");

    private static final List<String> VALUABLE = List.of(
            "diamond:4:8", "emerald:12:24", "gold_block:2:4", "iron_block:3:6", "diamond_block:1:1", "netherite_scrap:1:2",
            "golden_apple:3:6", "ender_pearl:8:14", "experience_bottle:20:32", "enchanted_book:1:2", "ender_chest:1:1", "shulker_shell:1:2",
            "totem_of_undying:1:1", "enchanting_table:1:1", "brewing_stand:1:1", "end_crystal:1:2", "nautilus_shell:2:4", "ghast_tear:2:4",
            "diamond_horse_armor:1:1", "*diamond_sword:1:1", "*diamond_pickaxe:1:1", "*diamond_axe:1:1", "*diamond_shovel:1:1",
            "*diamond_helmet:1:1", "*diamond_chestplate:1:1", "*diamond_leggings:1:1", "*diamond_boots:1:1", "*bow:1:1", "*crossbow:1:1");

    private static final List<String> JACKPOT = List.of(
            "netherite_ingot:1:1", "netherite_upgrade_smithing_template:1:1", "enchanted_golden_apple:1:1", "trident:1:1",
            "elytra:1:1", "heart_of_the_sea:1:1", "beacon:1:1", "totem_of_undying:1:1", "*netherite_sword:1:1", "*netherite_pickaxe:1:1");

    /** @param delivered сданный предмет ("minecraft:x") или "-": его в награду не выдаём, иначе контракт можно крутить в плюс. */
    static void give(ServerPlayer p, int difficulty, String delivered) {
        var r = p.getRandom();
        switch (difficulty) {
            case 1 -> {
                one(p, SIMPLE, delivered);
                if (r.nextDouble() < 0.20) one(p, SIMPLE, delivered);
            }
            case 2 -> {
                one(p, MEDIUM, delivered);
                one(p, SIMPLE, delivered);
            }
            default -> {
                one(p, VALUABLE, delivered);
                one(p, MEDIUM, delivered);
                if (r.nextDouble() < 0.08) {
                    p.sendSystemMessage(Component.translatable("§6Редчайшая награда!"));
                    one(p, JACKPOT, delivered);
                }
            }
        }
        int xp = switch (difficulty) {
            case 1 -> 10 + r.nextInt(16);
            case 2 -> 30 + r.nextInt(31);
            default -> 70 + r.nextInt(61);
        };
        p.giveExperiencePoints(xp);
        p.sendSystemMessage(Component.translatable("§a  + опыт x%s", xp));
    }

    private static void one(ServerPlayer p, List<String> pool, String delivered) {
        List<String> allowed = pool.stream()
                .filter(e -> !("minecraft:" + e.substring(0, e.indexOf(':'))).equals(delivered)).toList();
        String[] a = allowed.get(p.getRandom().nextInt(allowed.size())).split(":");
        int min = Integer.parseInt(a[1]);
        int count = min + p.getRandom().nextInt(Integer.parseInt(a[2]) - min + 1);
        if (a[0].startsWith("*")) Loot.giveAll(p, a[0] + ":1");
        else Loot.give(p, "minecraft:" + a[0], count);
    }
}
