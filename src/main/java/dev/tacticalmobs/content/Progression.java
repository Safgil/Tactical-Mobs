package dev.tacticalmobs.content;

import net.minecraft.ChatFormatting;
import dev.tacticalmobs.config.TacticalConfig;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/** Жетоны, лавка и уровень охотника. */
public final class Progression {
    private static final int[] LEVELS = {100, 300, 700, 1500, 3000};
    private static final String[] PERKS = {"tacticalmobs.hunter.perk0", "tacticalmobs.hunter.perk1", "tacticalmobs.hunter.perk2", "tacticalmobs.hunter.perk3", "tacticalmobs.hunter.perk4"};

    private record Good(String icon, int price, String spec) {}

    private record Category(String title, String icon, List<Good> goods) {}

    // девять вкладок, в каждой до 36 товаров (столько помещается в окне)
    private static final List<Category> SHOP = List.of(
            new Category("tacticalmobs.shop.cat.0", "bread", List.of(
                    new Good("torch", 1, "torch:64"),
                    new Good("cooked_beef", 2, "cooked_beef:8"),
                    new Good("cooked_porkchop", 2, "cooked_porkchop:8"),
                    new Good("cooked_chicken", 2, "cooked_chicken:8"),
                    new Good("bread", 2, "bread:16"),
                    new Good("golden_carrot", 2, "golden_carrot:12"),
                    new Good("pumpkin_pie", 1, "pumpkin_pie:12"),
                    new Good("cake", 1, "cake:1"),
                    new Good("honey_bottle", 2, "honey_bottle:4"),
                    new Good("golden_apple", 3, "golden_apple:2"),
                    new Good("milk_bucket", 1, "milk_bucket:1"),
                    new Good("water_bucket", 1, "water_bucket:1"),
                    new Good("arrow", 1, "arrow:48"),
                    new Good("spectral_arrow", 2, "spectral_arrow:24"),
                    new Good("snowball", 1, "snowball:16"),
                    new Good("firework_rocket", 2, "firework_rocket:16"),
                    new Good("experience_bottle", 3, "experience_bottle:12"),
                    new Good("bone_meal", 1, "bone_meal:32"),
                    new Good("coal", 2, "coal:16"),
                    new Good("oak_log", 2, "oak_log:16"),
                    new Good("book", 2, "book:8"),
                    new Good("glass", 1, "glass:32"),
                    new Good("compass", 1, "compass:1"),
                    new Good("clock", 1, "clock:1"),
                    new Good("map", 1, "map:3"),
                    new Good("cooked_mutton", 2, "cooked_mutton:8"),
                    new Good("cooked_salmon", 2, "cooked_salmon:8"),
                    new Good("baked_potato", 3, "baked_potato:16"),
                    new Good("cookie", 1, "cookie:16"),
                    new Good("mushroom_stew", 1, "mushroom_stew:1"),
                    new Good("rabbit_stew", 2, "rabbit_stew:1"),
                    new Good("glow_berries", 2, "glow_berries:16"),
                    new Good("spectral_arrow", 2, "spectral_arrow:16,torch:16"))),
            new Category("tacticalmobs.shop.cat.1", "bell", List.of(
                    new Good("lodestone", 6, "heart"),
                    new Good("oak_pressure_plate", 1, "oak_pressure_plate:4"),
                    new Good("bell", 2, "bell:1"),
                    new Good("cobweb", 2, "cobweb:8"),
                    new Good("obsidian", 5, "obsidian:4"),
                    new Good("tnt", 3, "tnt:4"),
                    new Good("flint_and_steel", 1, "flint_and_steel:1"),
                    new Good("campfire", 1, "campfire:3"),
                    new Good("lantern", 1, "lantern:8"),
                    new Good("glowstone", 2, "glowstone:16"),
                    new Good("sea_lantern", 3, "sea_lantern:8"),
                    new Good("redstone_lamp", 2, "redstone_lamp:4"),
                    new Good("stone", 2, "stone:32"),
                    new Good("cobbled_deepslate", 2, "cobbled_deepslate:32"),
                    new Good("stone_bricks", 2, "stone_bricks:64"),
                    new Good("cobblestone_wall", 1, "cobblestone_wall:32"),
                    new Good("iron_bars", 3, "iron_bars:32"),
                    new Good("iron_door", 2, "iron_door:2"),
                    new Good("ladder", 1, "ladder:32"),
                    new Good("scaffolding", 2, "scaffolding:32"),
                    new Good("rail", 3, "rail:32"),
                    new Good("powered_rail", 4, "powered_rail:8"),
                    new Good("piston", 3, "piston:8"),
                    new Good("dispenser", 2, "dispenser:2"),
                    new Good("hopper", 4, "hopper:2"),
                    new Good("oak_door", 1, "oak_door:4"),
                    new Good("oak_fence", 2, "oak_fence:32"),
                    new Good("oak_trapdoor", 1, "oak_trapdoor:8"),
                    new Good("iron_trapdoor", 3, "iron_trapdoor:4"),
                    new Good("end_stone_bricks", 4, "end_stone_bricks:32"),
                    new Good("nether_bricks", 3, "nether_bricks:32"),
                    new Good("magma_block", 3, "magma_block:8"),
                    new Good("soul_sand", 3, "soul_sand:16"),
                    new Good("respawn_anchor", 12, "respawn_anchor:1"),
                    new Good("anvil", 6, "anvil:1"),
                    new Good("smithing_table", 2, "smithing_table:1"))),
            new Category("tacticalmobs.shop.cat.2", "iron_chestplate", List.of(
                    new Good("shield", 2, "shield:1"),
                    new Good("iron_sword", 4, "*iron_sword:1"),
                    new Good("iron_axe", 4, "*iron_axe:1"),
                    new Good("iron_pickaxe", 4, "*iron_pickaxe:1"),
                    new Good("iron_shovel", 2, "*iron_shovel:1"),
                    new Good("bow", 4, "*bow:1"),
                    new Good("crossbow", 4, "*crossbow:1"),
                    new Good("iron_helmet", 3, "*iron_helmet:1"),
                    new Good("iron_chestplate", 5, "*iron_chestplate:1"),
                    new Good("iron_leggings", 4, "*iron_leggings:1"),
                    new Good("iron_boots", 3, "*iron_boots:1"),
                    new Good("diamond_sword", 10, "*diamond_sword:1"),
                    new Good("diamond_axe", 10, "*diamond_axe:1"),
                    new Good("diamond_pickaxe", 10, "*diamond_pickaxe:1"),
                    new Good("diamond_shovel", 6, "*diamond_shovel:1"),
                    new Good("diamond_helmet", 9, "*diamond_helmet:1"),
                    new Good("diamond_chestplate", 12, "*diamond_chestplate:1"),
                    new Good("diamond_leggings", 11, "*diamond_leggings:1"),
                    new Good("diamond_boots", 9, "*diamond_boots:1"),
                    new Good("fishing_rod", 3, "*fishing_rod:1"),
                    new Good("trident", 20, "*trident:1"),
                    new Good("turtle_helmet", 6, "turtle_helmet:1"),
                    new Good("diamond_horse_armor", 7, "diamond_horse_armor:1"),
                    new Good("saddle", 3, "saddle:1"),
                    new Good("spyglass", 2, "spyglass:1"),
                    new Good("golden_helmet", 2, "*golden_helmet:1"),
                    new Good("chainmail_chestplate", 3, "*chainmail_chestplate:1"),
                    new Good("diamond_spear", 10, "*diamond_spear:1"),
                    new Good("iron_spear", 4, "*iron_spear:1"),
                    new Good("mace", 35, "mace:1"),
                    new Good("elytra", 60, "elytra:1"),
                    new Good("brush", 1, "brush:1"),
                    new Good("leather_boots", 2, "*leather_boots:1"),
                    new Good("iron_horse_armor", 4, "iron_horse_armor:1"),
                    new Good("wind_charge", 3, "wind_charge:8"),
                    new Good("recovery_compass", 8, "recovery_compass:1"))),
            new Category("tacticalmobs.shop.cat.3", "diamond", List.of(
                    new Good("iron_ingot", 3, "iron_ingot:8"),
                    new Good("gold_ingot", 3, "gold_ingot:6"),
                    new Good("copper_ingot", 2, "copper_ingot:12"),
                    new Good("redstone", 3, "redstone:24"),
                    new Good("lapis_lazuli", 3, "lapis_lazuli:12"),
                    new Good("quartz", 3, "quartz:24"),
                    new Good("amethyst_shard", 2, "amethyst_shard:16"),
                    new Good("emerald", 4, "emerald:12"),
                    new Good("diamond", 6, "diamond:3"),
                    new Good("ender_pearl", 3, "ender_pearl:4"),
                    new Good("slime_ball", 2, "slime_ball:8"),
                    new Good("blaze_rod", 5, "blaze_rod:4"),
                    new Good("ghast_tear", 5, "ghast_tear:2"),
                    new Good("phantom_membrane", 4, "phantom_membrane:4"),
                    new Good("nautilus_shell", 6, "nautilus_shell:2"),
                    new Good("heart_of_the_sea", 15, "heart_of_the_sea:1"),
                    new Good("shulker_shell", 16, "shulker_shell:2"),
                    new Good("ender_chest", 10, "ender_chest:1"),
                    new Good("name_tag", 3, "name_tag:1"),
                    new Good("enchanted_book", 5, "enchanted_book:1"),
                    new Good("totem_of_undying", 15, "totem_of_undying:1"),
                    new Good("netherite_scrap", 18, "netherite_scrap:1"),
                    new Good("netherite_ingot", 45, "netherite_ingot:1"),
                    new Good("netherite_upgrade_smithing_template", 25, "netherite_upgrade_smithing_template:1"),
                    new Good("enchanted_golden_apple", 30, "enchanted_golden_apple:1"),
                    new Good("raw_iron_block", 5, "raw_iron_block:2"),
                    new Good("echo_shard", 9, "echo_shard:2"),
                    new Good("breeze_rod", 7, "breeze_rod:4"),
                    new Good("honeycomb_block", 4, "honeycomb_block:4"),
                    new Good("prismarine_crystals", 3, "prismarine_crystals:16"),
                    new Good("glowstone_dust", 3, "glowstone_dust:24"),
                    new Good("nether_star", 90, "nether_star:1"),
                    new Good("dragon_breath", 8, "dragon_breath:4"),
                    new Good("heavy_core", 30, "heavy_core:1"),
                    new Good("trial_key", 10, "trial_key:1"),
                    new Good("ominous_bottle", 5, "ominous_bottle:1"))),
            new Category("tacticalmobs.shop.cat.4", "brewing_stand", List.of(
                    new Good("potion", 2, "potion/healing:1"),
                    new Good("potion", 3, "potion/strong_healing:1"),
                    new Good("potion", 3, "potion/regeneration:1"),
                    new Good("potion", 4, "potion/strong_regeneration:1"),
                    new Good("potion", 2, "potion/swiftness:1"),
                    new Good("potion", 3, "potion/long_swiftness:1"),
                    new Good("potion", 4, "potion/strength:1"),
                    new Good("potion", 5, "potion/strong_strength:1"),
                    new Good("potion", 3, "potion/fire_resistance:1"),
                    new Good("potion", 4, "potion/long_fire_resistance:1"),
                    new Good("potion", 2, "potion/night_vision:1"),
                    new Good("potion", 3, "potion/long_night_vision:1"),
                    new Good("potion", 2, "potion/water_breathing:1"),
                    new Good("potion", 4, "potion/invisibility:1"),
                    new Good("potion", 3, "potion/slow_falling:1"),
                    new Good("potion", 2, "potion/leaping:1"),
                    new Good("potion", 5, "potion/turtle_master:1"),
                    new Good("splash_potion", 3, "splash/healing:1"),
                    new Good("splash_potion", 3, "splash/weakness:1"),
                    new Good("splash_potion", 3, "splash/slowness:1"),
                    new Good("brewing_stand", 5, "brewing_stand:1"),
                    new Good("blaze_powder", 4, "blaze_powder:8"),
                    new Good("nether_wart", 3, "nether_wart:8"),
                    new Good("glass_bottle", 1, "glass_bottle:16"),
                    new Good("potion", 5, "potion/long_invisibility:1"),
                    new Good("potion", 4, "potion/long_slow_falling:1"),
                    new Good("potion", 3, "potion/long_water_breathing:1"),
                    new Good("potion", 3, "potion/strong_leaping:1"),
                    new Good("splash_potion", 3, "splash/harming:1"),
                    new Good("splash_potion", 3, "splash/poison:1"),
                    new Good("splash_potion", 4, "splash/regeneration:1"),
                    new Good("cauldron", 2, "cauldron:1"),
                    new Good("fermented_spider_eye", 2, "fermented_spider_eye:4"),
                    new Good("magma_cream", 3, "magma_cream:4"),
                    new Good("glistering_melon_slice", 3, "glistering_melon_slice:4"))),
            new Category("tacticalmobs.shop.cat.5", "wheat", List.of(
                    new Good("wheat_seeds", 1, "wheat_seeds:32"),
                    new Good("beetroot_seeds", 1, "beetroot_seeds:16"),
                    new Good("pumpkin_seeds", 1, "pumpkin_seeds:8"),
                    new Good("melon_seeds", 1, "melon_seeds:8"),
                    new Good("cocoa_beans", 2, "cocoa_beans:8"),
                    new Good("oak_sapling", 1, "oak_sapling:8"),
                    new Good("spruce_sapling", 1, "spruce_sapling:8"),
                    new Good("cherry_sapling", 3, "cherry_sapling:4"),
                    new Good("mangrove_propagule", 2, "mangrove_propagule:4"),
                    new Good("brown_mushroom", 2, "brown_mushroom:8"),
                    new Good("red_mushroom", 2, "red_mushroom:8"),
                    new Good("lily_pad", 1, "lily_pad:16"),
                    new Good("lead", 2, "lead:2"),
                    new Good("shears", 1, "shears:1"),
                    new Good("composter", 1, "composter:2"),
                    new Good("beehive", 4, "beehive:1"),
                    new Good("honeycomb", 3, "honeycomb:8"),
                    new Good("axolotl_bucket", 8, "axolotl_bucket:1"),
                    new Good("tropical_fish_bucket", 4, "tropical_fish_bucket:1"),
                    new Good("turtle_egg", 7, "turtle_egg:2"),
                    new Good("sniffer_egg", 20, "sniffer_egg:1"),
                    new Good("wolf_armor", 6, "wolf_armor:1"),
                    new Good("armadillo_scute", 3, "armadillo_scute:6"))),
            new Category("tacticalmobs.shop.cat.6", "repeater", List.of(
                    new Good("redstone_torch", 1, "redstone_torch:16"),
                    new Good("repeater", 3, "repeater:8"),
                    new Good("comparator", 3, "comparator:4"),
                    new Good("observer", 3, "observer:4"),
                    new Good("sticky_piston", 3, "sticky_piston:4"),
                    new Good("target", 1, "target:2"),
                    new Good("lever", 1, "lever:8"),
                    new Good("tripwire_hook", 1, "tripwire_hook:4"),
                    new Good("daylight_detector", 3, "daylight_detector:2"),
                    new Good("note_block", 2, "note_block:4"),
                    new Good("dropper", 2, "dropper:4"),
                    new Good("barrel", 1, "barrel:4"),
                    new Good("chest", 1, "chest:8"),
                    new Good("trapped_chest", 2, "trapped_chest:2"),
                    new Good("minecart", 3, "minecart:2"),
                    new Good("chest_minecart", 3, "chest_minecart:1"),
                    new Good("hopper_minecart", 4, "hopper_minecart:1"),
                    new Good("tnt_minecart", 3, "tnt_minecart:1"),
                    new Good("detector_rail", 3, "detector_rail:8"),
                    new Good("activator_rail", 3, "activator_rail:8"),
                    new Good("crafter", 5, "crafter:1"),
                    new Good("honey_block", 3, "honey_block:4"),
                    new Good("lightning_rod", 2, "lightning_rod:2"),
                    new Good("copper_bulb", 3, "copper_bulb:4"))),
            new Category("tacticalmobs.shop.cat.7", "painting", List.of(
                    new Good("painting", 1, "painting:4"),
                    new Good("item_frame", 1, "item_frame:8"),
                    new Good("glow_item_frame", 2, "glow_item_frame:4"),
                    new Good("armor_stand", 1, "armor_stand:2"),
                    new Good("white_banner", 2, "white_banner:4"),
                    new Good("candle", 2, "candle:8"),
                    new Good("end_rod", 4, "end_rod:8"),
                    new Good("soul_lantern", 2, "soul_lantern:8"),
                    new Good("bookshelf", 3, "bookshelf:6"),
                    new Good("prismarine", 3, "prismarine:32"),
                    new Good("quartz_block", 5, "quartz_block:16"),
                    new Good("terracotta", 2, "terracotta:32"),
                    new Good("mud_bricks", 2, "mud_bricks:32"),
                    new Good("deepslate_tiles", 2, "deepslate_tiles:32"),
                    new Good("blackstone", 2, "blackstone:32"),
                    new Good("cherry_log", 3, "cherry_log:16"),
                    new Good("mangrove_log", 2, "mangrove_log:16"),
                    new Good("tinted_glass", 3, "tinted_glass:8"),
                    new Good("amethyst_block", 4, "amethyst_block:8"),
                    new Good("crying_obsidian", 5, "crying_obsidian:4"),
                    new Good("jukebox", 5, "jukebox:1"),
                    new Good("music_disc_cat", 6, "music_disc_cat:1"),
                    new Good("music_disc_pigstep", 14, "music_disc_pigstep:1"))),
            new Category("tacticalmobs.shop.cat.8", "goat_horn", List.of(
                    new Good("goat_horn", 6, "goat_horn:1"),
                    new Good("bundle", 3, "bundle:1"),
                    new Good("shulker_box", 30, "shulker_box:1"),
                    new Good("lodestone", 5, "lodestone:1"),
                    new Good("conduit", 28, "conduit:1"),
                    new Good("sponge", 8, "sponge:4"),
                    new Good("packed_ice", 4, "packed_ice:32"),
                    new Good("blue_ice", 5, "blue_ice:8"),
                    new Good("sculk_sensor", 5, "sculk_sensor:2"),
                    new Good("calibrated_sculk_sensor", 6, "calibrated_sculk_sensor:1"),
                    new Good("skeleton_skull", 8, "skeleton_skull:1"),
                    new Good("creeper_head", 10, "creeper_head:1"),
                    new Good("zombie_head", 8, "zombie_head:1"),
                    new Good("piglin_head", 10, "piglin_head:1"),
                    new Good("dragon_head", 40, "dragon_head:1"),
                    new Good("ochre_froglight", 4, "ochre_froglight:4"),
                    new Good("verdant_froglight", 4, "verdant_froglight:4"),
                    new Good("pearlescent_froglight", 4, "pearlescent_froglight:4"),
                    new Good("music_disc_otherside", 12, "music_disc_otherside:1"),
                    new Good("music_disc_relic", 12, "music_disc_relic:1"),
                    new Good("sentry_armor_trim_smithing_template", 8, "sentry_armor_trim_smithing_template:1"),
                    new Good("wild_armor_trim_smithing_template", 10, "wild_armor_trim_smithing_template:1"),
                    new Good("silence_armor_trim_smithing_template", 30, "silence_armor_trim_smithing_template:1"))));

    private Progression() {}

    static int tokens(ServerPlayer p) {
        return Store.getInt("tok." + p.getUUID());
    }

    static void addTokens(ServerPlayer p, int n) {
        Store.set("tok." + p.getUUID(), tokens(p) + n);
        if (n > 0) p.sendSystemMessage(Component.translatable("tacticalmobs.tokens.gain", n, tokens(p)).withStyle(ChatFormatting.YELLOW));
    }

    /** delivered: сданный предмет ("minecraft:x") или "-". Товары из лавки не удваиваются: иначе их выгодно скупать. */
    static int contractTokens(ServerPlayer p, int difficulty, String delivered) {
        int base = difficulty >= 3 ? 4 : difficulty;
        String name = delivered.substring(delivered.indexOf(':') + 1) + ":";
        boolean sold = SHOP.stream().anyMatch(c -> c.goods().stream().anyMatch(g -> g.spec().startsWith(name)));
        if (!sold) base *= 2;
        return base + (level(p.getUUID()) >= 5 ? 1 : 0);
    }

    private static int total(UUID id) {
        return Store.getInt("rec." + id + ".total");
    }

    public static int level(UUID id) {
        int points = total(id), level = 0;
        for (int need : LEVELS) if (points >= need) level++;
        return level;
    }

    /** Очки комбо копятся между ночами. */
    public static void addPoints(ServerPlayer p, int points) {
        int before = level(p.getUUID());
        Store.set("rec." + p.getUUID() + ".total", total(p.getUUID()) + points);
        int now = level(p.getUUID());
        if (now > before) {
            p.sendSystemMessage(Component.translatable("tacticalmobs.hunter.levelup", now, Component.translatable(PERKS[now - 1])).withStyle(ChatFormatting.GOLD));
        }
    }

    public static int timeoutBonusTicks(UUID id) {
        int level = level(id);
        return level >= 3 ? 200 : level >= 1 ? 100 : 0;
    }

    static int rerollLimit(ServerPlayer p) {
        return level(p.getUUID()) >= 2 ? 2 : 1;
    }

    private static int price(ServerPlayer p, Good g) {
        return level(p.getUUID()) >= 4 ? (int) Math.ceil(g.price() * 0.9) : g.price();
    }

    /** Название товара на языке клиента: берётся у самого предмета, особые случаи из lang. */
    private static Component goodName(Good g) {
        String key = switch (g.spec()) {
            case "heart" -> "tacticalmobs.good.heart";
            case "spectral_arrow:16,torch:16" -> "tacticalmobs.good.set";
            case "netherite_upgrade_smithing_template:1" -> "tacticalmobs.good.netherite_template";
            case "sentry_armor_trim_smithing_template:1" -> "tacticalmobs.good.trim_sentry";
            case "wild_armor_trim_smithing_template:1" -> "tacticalmobs.good.trim_wild";
            case "silence_armor_trim_smithing_template:1" -> "tacticalmobs.good.trim_silence";
            case "music_disc_cat:1" -> "tacticalmobs.good.disc_cat";
            case "music_disc_pigstep:1" -> "tacticalmobs.good.disc_pigstep";
            case "music_disc_otherside:1" -> "tacticalmobs.good.disc_otherside";
            case "music_disc_relic:1" -> "tacticalmobs.good.disc_relic";
            default -> null;
        };
        if (key != null) return Component.translatable(key);
        String[] parts = g.spec().split(":");
        String id = parts[0];
        int count = Integer.parseInt(parts[1]);
        ItemStack potion = Loot.potion(id);
        boolean enchanted = id.startsWith("*");
        var item = Loot.item("minecraft:" + (enchanted ? id.substring(1) : id));
        Component name;
        if (potion != null) {
            name = potion.getItemName();
            if (id.contains("/strong_")) name = Component.empty().append(name).append(" II");
            if (id.contains("/long_")) name = Component.translatable("tacticalmobs.good.long", name);
        } else {
            name = item != null ? new ItemStack(item).getItemName() : Component.literal(id);
        }
        if (enchanted) name = Component.translatable("tacticalmobs.good.enchanted", name);
        return count > 1 ? Component.empty().append(name).append(" ×" + count) : name;
    }

    static void shop(ServerPlayer p) {
        int[] tab = {0};
        Gui.open(p, Component.translatable("tacticalmobs.shop.title"), gui -> {
            for (int i = 0; i < SHOP.size(); i++) {
                Category c = SHOP.get(i);
                int index = i;
                Component title = tab[0] == i
                        ? Gui.tr(ChatFormatting.GREEN, "tacticalmobs.tab.selected", Component.translatable(c.title()))
                        : Gui.tr(ChatFormatting.WHITE, c.title());
                gui.button(i, Gui.icon(c.icon(), title, Gui.tr(ChatFormatting.GRAY, "tacticalmobs.tab.hint")), () -> tab[0] = index);
            }
            gui.put(45, Gui.icon("emerald", Gui.tr(ChatFormatting.YELLOW, "tacticalmobs.tokens", tokens(p)), Gui.tr(ChatFormatting.GRAY, "tacticalmobs.tokens.hint")));
            long left = restockTicks() - gameTime(p) % restockTicks();
            long seconds = left / 20;
            gui.button(53, Gui.icon("clock", Gui.tr(ChatFormatting.AQUA, "tacticalmobs.shop.restock", seconds / 60 + ":" + String.format("%02d", seconds % 60)),
                    Gui.tr(ChatFormatting.GRAY, "tacticalmobs.shop.refresh")), () -> { });
            List<Good> goods = assortment(p, tab[0]);
            for (int i = 0; i < goods.size(); i++) {
                Good g = goods.get(i);
                int cost = price(p, g);
                int stock = stock(p, g);
                Component state = stock == 0 ? Gui.tr(ChatFormatting.RED, "tacticalmobs.shop.soldout")
                        : tokens(p) >= cost ? Gui.tr(ChatFormatting.GREEN, "tacticalmobs.shop.buy") : Gui.tr(ChatFormatting.RED, "tacticalmobs.notokens");
                ItemStack potion = stock == 0 ? null : Loot.potion(g.spec().split(":")[0]);
                Object[] lore = {Gui.tr(ChatFormatting.YELLOW, "tacticalmobs.price", cost), Gui.tr(ChatFormatting.GRAY, "tacticalmobs.shop.stock", stock, maxStock(g)), state};
                ItemStack icon = potion != null ? Gui.decorate(potion, Component.empty().append(goodName(g)).withStyle(ChatFormatting.WHITE), lore)
                        : Gui.icon(stock == 0 ? "gray_dye" : g.icon(), Component.empty().append(goodName(g)).withStyle(ChatFormatting.WHITE), lore);
                gui.button(9 + i, icon, () -> buy(p, g));
            }
        });
    }

    // ------------------------------------------------------------------ ассортимент и завоз

    private static long rotation(ServerPlayer p) {
        return gameTime(p) / restockTicks();
    }

    /**
     * Что сейчас продаётся на вкладке. Набор общий для всех игроков и вычисляется из номера смены,
     * поэтому не меняется от повторного открытия окна и перезапуска. Дорогое попадается реже.
     */
    private static List<Good> assortment(ServerPlayer p, int tab) {
        String salt = Store.get("shop.salt", "");
        if (salt.isEmpty()) {
            salt = Long.toString(new Random().nextLong());
            Store.set("shop.salt", salt);
        }
        Random r = new Random((salt + "|" + rotation(p) + "|" + tab).hashCode() * 0x9E3779B97F4A7C15L);
        List<Good> all = SHOP.get(tab).goods();
        List<Good> pool = new ArrayList<>(all);
        List<Good> picked = new ArrayList<>();
        int size = Math.max(1, Math.min(TacticalConfig.get().content.shopItemsPerTab, Math.min(36, all.size())));
        for (Good g : all) { // сердце базы продаётся всегда
            if (g.spec().equals("heart")) {
                pool.remove(g);
                picked.add(g);
            }
        }
        while (picked.size() < size && !pool.isEmpty()) {
            int total = pool.stream().mapToInt(Progression::weight).sum();
            int roll = r.nextInt(total);
            for (int i = 0; i < pool.size(); i++) {
                roll -= weight(pool.get(i));
                if (roll < 0) {
                    picked.add(pool.remove(i));
                    break;
                }
            }
        }
        return all.stream().filter(picked::contains).toList();
    }

    private static int weight(Good g) {
        return g.price() <= 5 ? 5 : g.price() <= 12 ? 3 : 1;
    }

    private static long lastRotation = -1;

    /** Сообщает игрокам о смене ассортимента. */
    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            if (s.getTickCount() % 20 != 0 || s.overworld() == null) return;
            long now = s.overworld().getGameTime() / restockTicks();
            if (lastRotation >= 0 && now != lastRotation) {
                for (ServerPlayer p : s.getPlayerList().getPlayers()) {
                    p.sendSystemMessage(Component.translatable("tacticalmobs.shop.newstock").withStyle(ChatFormatting.YELLOW));
                }
            }
            lastRotation = now;
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> lastRotation = -1);
    }

    /** Чем дешевле товар, тем больше его завозят. Запас у каждого игрока свой. */
    private static int maxStock(Good g) {
        return g.price() <= 2 ? 8 : g.price() <= 5 ? 4 : g.price() <= 12 ? 2 : 1;
    }

    private static long restockTicks() {
        return Math.max(1, TacticalConfig.get().content.shopRestockMinutes) * 1200L;
    }

    private static long gameTime(ServerPlayer p) {
        return p.level().getGameTime();
    }

    private static String soldKey(ServerPlayer p, Good g) {
        return "sold." + p.getUUID() + "." + g.spec();
    }

    /** Куплено в текущем завозе: хранится как "номер завоза/штук". */
    private static int sold(ServerPlayer p, Good g) {
        String[] a = Store.get(soldKey(p, g), "").split("/");
        if (a.length != 2 || !a[0].equals(Long.toString(gameTime(p) / restockTicks()))) return 0;
        return Integer.parseInt(a[1]);
    }

    private static int stock(ServerPlayer p, Good g) {
        return Math.max(0, maxStock(g) - sold(p, g));
    }

    private static void buy(ServerPlayer p, Good g) {
        int cost = price(p, g);
        if (tokens(p) < cost || stock(p, g) == 0) return;
        // окно могли держать открытым, пока ассортимент сменился
        if (SHOP.stream().noneMatch(c -> c.goods().contains(g) && assortment(p, SHOP.indexOf(c)).contains(g))) return;
        boolean known = g.spec().equals("heart") ? Loot.item("minecraft:lodestone") != null : Loot.exists(g.spec());
        if (!known) {
            p.sendSystemMessage(Component.translatable("tacticalmobs.shop.unavailable").withStyle(ChatFormatting.RED));
            return;
        }
        Store.set(soldKey(p, g), gameTime(p) / restockTicks() + "/" + (sold(p, g) + 1));
        Store.set("tok." + p.getUUID(), tokens(p) - cost);
        if (!g.spec().equals("heart")) {
            Loot.giveAll(p, g.spec());
            return;
        }
        var item = Loot.item("minecraft:lodestone");
        ItemStack stack = new ItemStack(item);
        stack.set(DataComponents.CUSTOM_NAME, Component.translatable("tacticalmobs.good.heart"));
        if (!p.getInventory().add(stack)) p.drop(stack, false);
        p.sendSystemMessage(Component.translatable("tacticalmobs.shop.heart.hint").withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    static void hunter(ServerPlayer p) {
        Gui.open(p, Component.translatable("tacticalmobs.hunter.title"), gui -> {
            int level = level(p.getUUID());
            Component next = level < LEVELS.length
                    ? Gui.tr(ChatFormatting.GRAY, "tacticalmobs.hunter.next", LEVELS[level] - total(p.getUUID()))
                    : Gui.tr(ChatFormatting.GOLD, "tacticalmobs.hunter.max");
            gui.put(4, Gui.icon("experience_bottle", Gui.tr(ChatFormatting.GOLD, "tacticalmobs.hunter.level", level),
                    Gui.tr(ChatFormatting.GRAY, "tacticalmobs.hunter.total", total(p.getUUID())), next));
            for (int i = 0; i < PERKS.length; i++) {
                boolean open = level > i;
                gui.put(20 + i, Gui.icon(open ? "lime_dye" : "gray_dye", Gui.tr(open ? ChatFormatting.GREEN : ChatFormatting.GRAY, "tacticalmobs.hunter.level", i + 1),
                        Gui.tr(ChatFormatting.WHITE, PERKS[i]), Gui.tr(ChatFormatting.GRAY, "tacticalmobs.hunter.need", LEVELS[i])));
            }
        });
    }
}
