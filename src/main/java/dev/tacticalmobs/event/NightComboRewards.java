package dev.tacticalmobs.event;

import dev.tacticalmobs.util.Lang;
import dev.tacticalmobs.TacticalMobs;
import dev.tacticalmobs.net.NightComboHudPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Персональная серия убийств за ночь. Работает только в Верхнем мире и сохраняет
 * прогресс в папке мира, чтобы выход игрока не сбрасывал серию.
 */
public final class NightComboRewards {
    private NightComboRewards() {}

    private static final long DAY = 24000L, NIGHT_START = 13000L, NIGHT_END = 23000L;
    private static final int[] NORMAL = {5,10,15,25,35,50,70,100,150};
    private static final int[] BLOOD  = {8,15,25,40,55,75,100,150,225};
    private static final int[] NIGHTMARE = {10,20,35,55,80,110,150,200,300};
    private static final String[] RANKS = {"Начало охоты","Охотник","Убийца","Каратель","Жнец",
            "Машина смерти","Легенда","Легенда ночи","Абсолютный охотник"};

    private static final class Progress {
        long night = Long.MIN_VALUE;
        int points;
        long lastKill;
        final Set<Integer> claimed = new HashSet<>();
        final Set<String> given = new HashSet<>(); // выданное за эту ночь, не сохраняется
    }
    private static final Map<UUID, Progress> PLAYERS = new HashMap<>();
    private static final Set<UUID> COUNTED_MOBS = new HashSet<>();
    private static MinecraftServer server;
    private static long activeNight = Long.MIN_VALUE;
    private static Path saveFile;
    private static boolean dirty; // есть несохранённые изменения

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(s -> {
            server = s;
            load(s);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> save());
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            PLAYERS.clear(); COUNTED_MOBS.clear(); activeNight = Long.MIN_VALUE;
            saveFile = null; server = null;
        });
        ServerLivingEntityEvents.AFTER_DEATH.register(NightComboRewards::onDeath);
        ServerTickEvents.END_SERVER_TICK.register(NightComboRewards::tick);
    }

    private static boolean isNight(ServerLevel level) {
        long tod = Math.floorMod(level.getOverworldClockTime(), DAY);
        return level == level.getServer().overworld() && tod >= NIGHT_START && tod < NIGHT_END;
    }

    private static int nightType() {
        if (BloodMoon.nightmare()) return 2;
        if (BloodMoon.active()) return 1;
        return 0;
    }

    private static void tick(MinecraftServer s) {
        if (s.overworld() == null) return;
        ServerLevel world = s.overworld();
        long time = world.getOverworldClockTime();
        long tod = Math.floorMod(time, DAY);
        long day = Math.floorDiv(time, DAY);
        if (tod >= NIGHT_START && tod < NIGHT_END) {
            if (activeNight != day) {
                activeNight = day;
                COUNTED_MOBS.clear();
                for (Progress p : PLAYERS.values()) {
                    if (p.night != day) {
                        p.night = day; p.points = 0; p.lastKill = 0; p.claimed.clear(); p.given.clear();
                    }
                }
                save();
            }
            long now = world.getGameTime();
            int base = nightType() == 2 ? 60 * 20 : nightType() == 1 ? 45 * 20 : 30 * 20;
            for (ServerPlayer player : world.players()) {
                Progress p = get(player);
                int timeout = base + dev.tacticalmobs.content.Progression.timeoutBonusTicks(player.getUUID());
                if (p.lastKill > 0 && now - p.lastKill >= timeout) {
                    p.points = 0;
                    p.lastKill = 0;
                    player.sendSystemMessage(Component.translatable("§7Серия убийств прервана."));
                    dirty = true;
                }
            }
        } else if (activeNight != Long.MIN_VALUE) {
            // Рассвет или пропуск ночи: ночной прогресс больше не переносится.
            PLAYERS.clear();
            COUNTED_MOBS.clear();
            activeNight = Long.MIN_VALUE;
            save();
        }

        // На диск пишем не чаще раза в 5 секунд.
        if (dirty && s.getTickCount() % 100 == 0) save();

        // Пакет раз в 5 тиков: HUD получает точный остаток времени от сервера.
        if (s.getTickCount() % 5 == 0) {
            boolean night = isNight(world);
            int type = night ? nightType() : 0;
            int base = type == 2 ? 60 * 20 : type == 1 ? 45 * 20 : 30 * 20;
            long now = world.getGameTime();
            for (ServerPlayer player : s.getPlayerList().getPlayers()) {
                boolean inOverworld = player.level() == world;
                Progress p = inOverworld && night ? get(player) : null;
                int timeout = base + dev.tacticalmobs.content.Progression.timeoutBonusTicks(player.getUUID());
                int remaining = p == null ? 0 : (p.lastKill > 0
                        ? (int) Math.max(0L, timeout - (now - p.lastKill)) : timeout);
                // Показываем HUD всю ночь, даже до первого убийства и после сброса серии.
                boolean active = p != null;
                if (ServerPlayNetworking.canSend(player, NightComboHudPayload.TYPE)) {
                    ServerPlayNetworking.send(player, new NightComboHudPayload(
                            active, active ? p.points : 0, remaining, timeout, type));
                }
            }
        }
    }

    private static Progress get(ServerPlayer player) {
        Progress p = PLAYERS.computeIfAbsent(player.getUUID(), k -> new Progress());
        long day = Math.floorDiv(server.overworld().getOverworldClockTime(), DAY);
        if (p.night != day) {
            p.night = day; p.points = 0; p.lastKill = 0; p.claimed.clear(); p.given.clear();
        }
        return p;
    }

    private static void onDeath(LivingEntity victim, DamageSource source) {
        if (server == null || victim.level().isClientSide()) return;
        if (victim instanceof ServerPlayer dead) {
            Progress p = PLAYERS.get(dead.getUUID());
            if (p != null) { p.points = 0; p.lastKill = 0; dirty = true; }
            return;
        }

        // Только враждебные мобы (включая модовые): животные, жители и питомцы не считаются.
        if (!(victim instanceof Mob) || victim.getType().getCategory() != MobCategory.MONSTER) return;
        if (!(victim.level() instanceof ServerLevel level)) return;

        ServerPlayer killer = resolveKiller(victim, source);
        if (killer == null || killer.isSpectator() || killer.isCreative() || killer.level() != level) return;
        if (!isNight(level)) return; // не Верхний мир или не ночь

        String id = BuiltInRegistries.ENTITY_TYPE.getKey(victim.getType()).toString();
        if (isNetherMob(id)) return;
        if (!COUNTED_MOBS.add(victim.getUUID())) return;

        Progress p = get(killer);
        int points = pointsFor(id);
        p.points += points;
        dev.tacticalmobs.content.Progression.addPoints(killer, points);
        p.lastKill = level.getGameTime();
        killer.sendSystemMessage(Component.translatable("§a[Комбо] Засчитано: §c+%s §f| §e%s очков", points, p.points));

        awardRanks(killer, p);
        if (id.equals("minecraft:wither")) giveBossReward(killer, nightType());
        dirty = true;
    }

    private static void awardRanks(ServerPlayer player, Progress p) {
        String rec = "rec." + player.getUUID();
        if (p.points > dev.tacticalmobs.content.Store.getInt(rec + ".combo")) {
            dev.tacticalmobs.content.Store.set(rec + ".name", player.getName().getString());
            dev.tacticalmobs.content.Store.set(rec + ".combo", p.points);
        }
        int[] thresholds = thresholds(nightType());
        for (int i = 0; i < thresholds.length; i++) {
            if (p.points >= thresholds[i] && p.claimed.add(i)) {
                player.sendSystemMessage(Component.translatable("§6Ранг: §e%s §7(%s)", Component.translatable(RANKS[i]), p.points));
                giveThresholdReward(player, nightType(), i);
            }
        }
    }

    /** Бонусные очки за контракты и боссов; действуют только ночью. */
    public static void addBonus(ServerPlayer player, int points) {
        if (server == null || !(player.level() instanceof ServerLevel level) || !isNight(level)) return;
        Progress p = get(player);
        p.points += points;
        dev.tacticalmobs.content.Progression.addPoints(player, points);
        p.lastKill = level.getGameTime();
        player.sendSystemMessage(Component.translatable("§a[Комбо] Бонус: +%s | %s очков", points, p.points));
        awardRanks(player, p);
        dirty = true;
    }

    private static ServerPlayer resolveKiller(LivingEntity victim, DamageSource source) {
        Entity attacker = source.getEntity();
        ServerPlayer killer = attacker instanceof ServerPlayer player ? player : null;

        if (killer == null && attacker instanceof TamableAnimal tame
                && tame.getOwner() instanceof ServerPlayer owner) {
            killer = owner;
        }

        // Для стрел, трезубцев и других снарядов берём владельца самого снаряда.
        if (killer == null && source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.Projectile projectile
                && projectile.getOwner() instanceof ServerPlayer owner) {
            killer = owner;
        }

        if (killer == null && source.getDirectEntity() instanceof ServerPlayer direct) {
            killer = direct;
        }

        // Резерв для эффектов/отложенного урона, где DamageSource уже не хранит игрока.
        if (killer == null && victim.getLastHurtByMob() instanceof ServerPlayer lastPlayer) {
            killer = lastPlayer;
        }
        return killer;
    }

    private static boolean isNetherMob(String id) {
        return id.equals("minecraft:blaze") || id.equals("minecraft:ghast") ||
                id.equals("minecraft:magma_cube") || id.equals("minecraft:piglin") ||
                id.equals("minecraft:piglin_brute") || id.equals("minecraft:hoglin") ||
                id.equals("minecraft:zoglin") || id.equals("minecraft:strider") ||
                id.equals("minecraft:wither_skeleton");
    }

    private static int pointsFor(String id) {
        if (id.equals("minecraft:wither")) return 20;
        if (Set.of("minecraft:warden","minecraft:elder_guardian","minecraft:ravager",
                "minecraft:evoker","minecraft:vindicator","minecraft:illusioner").contains(id)) return 5;
        if (Set.of("minecraft:enderman","minecraft:witch","minecraft:phantom","minecraft:guardian",
                "minecraft:shulker").contains(id)) return 3;
        if (Set.of("minecraft:pillager","minecraft:bogged","minecraft:stray",
                "minecraft:cave_spider","minecraft:drowned").contains(id)) return 2;
        return 1; // обычные и модовые враждебные существа Верхнего мира
    }

    private static int[] thresholds(int type) { return type == 2 ? NIGHTMARE : type == 1 ? BLOOD : NORMAL; }

    private static void giveThresholdReward(ServerPlayer p, int night, int rank) {
        RandomSource r = p.getRandom();
        // Наборы и способности — дополнительные независимые броски; базовая награда всегда одна.
        giveItemReward(p, night, rank);
        double kitChance = night == 0 ? 0.20 : night == 1 ? 0.30 : 0.40;
        if (r.nextDouble() < kitChance) giveKit(p, night);
        double abilityChance = night == 0 ? 0.10 : night == 1 ? 0.20 : 0.30;
        if (r.nextDouble() < abilityChance) giveAbility(p, night);
        if (r.nextDouble() < 0.25) {
            int xp = (10 + r.nextInt(21)) * (1 + night) + rank * 5;
            p.giveExperiencePoints(xp);
            p.sendSystemMessage(Component.translatable("§aНаграда: §fопыт x%s", xp));
        }
    }

    private record Drop(String item, int min, int max, double weight) {}

    private static Drop d(String item, int min, int max, double weight) {
        return new Drop(item, min, max, weight);
    }
    private static final List<Drop> COMMON = List.of(
            d("cooked_beef",8,16,12), d("golden_carrot",4,12,10), d("arrow",16,32,12), d("iron_ingot",8,16,12),
            d("gold_ingot",4,12,8), d("torch",16,32,8), d("bone",8,16,4), d("string",8,16,4), d("gunpowder",4,12,5),
            d("bread",4,8,6), d("leather",2,5,5), d("feather",4,8,3), d("snowball",4,8,5), d("ladder",4,12,3),
            d("coal",12,24,6), d("copper_ingot",8,20,5), d("redstone",8,16,5), d("lapis_lazuli",6,12,5),
            d("cooked_porkchop",6,12,6), d("cooked_chicken",6,12,6), d("pumpkin_pie",4,8,4), d("honey_bottle",2,5,3),
            d("cobweb",2,5,3), d("glass",12,24,2), d("oak_log",16,32,4), d("bucket",1,2,3), d("campfire",1,2,3),
            d("flint",6,12,2));
    private static final List<Drop> UNCOMMON = List.of(
            d("emerald",4,12,14), d("golden_apple",1,3,12), d("ender_pearl",4,8,9), d("diamond",1,4,9),
            d("blaze_powder",2,6,6), d("spectral_arrow",8,16,8), d("shield",1,1,5), d("crossbow",1,1,5), d("bow",1,1,5),
            d("experience_bottle",4,10,10), d("name_tag",1,1,3), d("saddle",1,1,3), d("spyglass",1,1,3), d("tnt",1,3,5),
            d("obsidian",2,4,5), d("slime_ball",2,5,4), d("iron_sword",1,1,5), d("iron_pickaxe",1,1,5),
            d("iron_chestplate",1,1,4), d("iron_boots",1,1,4), d("amethyst_shard",6,12,4), d("quartz",8,16,4),
            d("glowstone_dust",6,14,4), d("phantom_membrane",1,3,4), d("bell",1,1,2), d("anvil",1,1,2),
            d("firework_rocket",8,16,3), d("lantern",4,8,3), d("turtle_helmet",1,1,2));
    private static final List<Drop> RARE = List.of(
            d("diamond_sword",1,1,8), d("diamond_pickaxe",1,1,7), d("diamond_axe",1,1,6), d("diamond_shovel",1,1,3),
            d("diamond_helmet",1,1,6), d("diamond_chestplate",1,1,6), d("diamond_leggings",1,1,6),
            d("diamond_boots",1,1,6), d("enchanted_book",1,1,12), d("golden_apple",2,4,9), d("diamond",4,8,10),
            d("emerald",8,16,8), d("bow",1,1,4), d("crossbow",1,1,4), d("totem_of_undying",1,1,5), d("ender_chest",1,1,4),
            d("gold_block",1,3,5), d("iron_block",2,5,5), d("experience_bottle",16,28,6), d("shulker_shell",1,2,3),
            d("nautilus_shell",1,3,3), d("diamond_horse_armor",1,1,2), d("end_crystal",1,2,3), d("blaze_rod",3,6,4));
    private static final List<Drop> EPIC = List.of(
            d("netherite_scrap",1,3,18), d("totem_of_undying",1,1,13), d("netherite_ingot",1,1,9),
            d("diamond_chestplate",1,1,8), d("netherite_sword",1,1,8), d("netherite_pickaxe",1,1,7),
            d("netherite_axe",1,1,6), d("netherite_helmet",1,1,6), d("netherite_boots",1,1,6), d("enchanted_book",2,3,10),
            d("golden_apple",3,5,8), d("diamond_block",1,2,9), d("emerald_block",2,4,6), d("trident",1,1,6),
            d("ancient_debris",1,2,5), d("heart_of_the_sea",1,1,3), d("enchanted_golden_apple",1,1,3),
            d("wither_skeleton_skull",1,1,3));
    private static final List<Drop> LEGENDARY = List.of(
            d("netherite_chestplate",1,1,12), d("netherite_leggings",1,1,8), d("totem_of_undying",1,2,15),
            d("enchanted_golden_apple",1,4,15), d("netherite_ingot",1,3,13), d("netherite_block",1,1,8),
            d("netherite_upgrade_smithing_template",1,1,9), d("beacon",1,1,9), d("elytra",1,1,8), d("nether_star",1,1,4),
            d("trident",1,1,6), d("shulker_box",1,2,6));

    private static void giveItemReward(ServerPlayer p, int night, int rank) {
        RandomSource r = p.getRandom();
        double[] base = night == 0 ? new double[]{65,25,8,1.8,0.2}
                : night == 1 ? new double[]{35,35,22,7,1}
                : new double[]{15,25,35,20,5};
        double bonus = new double[]{0,2,4,6,8,10,12,15,20}[rank];
        double shift = Math.min(base[0], bonus);
        base[0] -= shift;
        double higher = base[2] + base[3] + base[4];
        if (higher > 0) {
            base[2] += shift * (base[2] / higher);
            base[3] += shift * (base[3] / higher);
            base[4] += shift * (base[4] / higher);
        } else base[1] += shift;
        double roll = r.nextDouble() * 100, sum = 0;
        List<Drop> pool;
        if ((sum += base[0]) > roll) pool = COMMON;
        else if ((sum += base[1]) > roll) pool = UNCOMMON;
        else if ((sum += base[2]) > roll) pool = RARE;
        else if ((sum += base[3]) > roll) pool = EPIC;
        else pool = LEGENDARY;
        // за одну ночь один и тот же предмет по возможности не повторяется
        Set<String> given = PLAYERS.containsKey(p.getUUID()) ? PLAYERS.get(p.getUUID()).given : new HashSet<>();
        Drop drop = weighted(pool, r);
        for (int i = 0; i < 6 && given.contains(drop.item); i++) drop = weighted(pool, r);
        given.add(drop.item);
        give(p, drop.item, drop.min + r.nextInt(drop.max - drop.min + 1), night);
    }

    private static Drop weighted(List<Drop> pool, RandomSource r) {
        double total = pool.stream().mapToDouble(Drop::weight).sum(), roll = r.nextDouble() * total;
        for (Drop drop : pool) { roll -= drop.weight; if (roll <= 0) return drop; }
        return pool.get(pool.size()-1);
    }

    /** Выдаёт предмет по id, разбивая по стопкам; снаряжение часто приходит с чарами. */
    private static void give(ServerPlayer p, String id, int count, int night) {
        Item item = dev.tacticalmobs.content.Loot.item("minecraft:" + id);
        if (item == null) {
            TacticalMobs.LOGGER.warn(Lang.t("Награда комбо: неизвестный предмет %s", id));
            return;
        }
        while (count > 0) {
            ItemStack stack = new ItemStack(item, Math.min(count, new ItemStack(item).getMaxStackSize()));
            count -= stack.getCount();
            double chance = night == 0 ? 0.35 : night == 1 ? 0.60 : 0.85;
            if (isGear(id) && p.getRandom().nextDouble() < chance) stack = enchant(p, stack, night == 0 ? 15 : night == 1 ? 22 : 30);
            give(p, stack);
        }
    }

    private static boolean isGear(String id) {
        return id.endsWith("_sword") || id.endsWith("_pickaxe") || id.endsWith("_axe") || id.endsWith("_shovel")
                || id.endsWith("_helmet") || id.endsWith("_chestplate") || id.endsWith("_leggings") || id.endsWith("_boots")
                || id.equals("bow") || id.equals("crossbow") || id.equals("trident");
    }

    private record Kit(String name, String... items) {}

    private static final List<Kit> KITS = List.of(
            new Kit("Паёк", "golden_apple:3", "cooked_beef:12"),
            new Kit("Лучник", "bow:1", "arrow:40", "spectral_arrow:8"),
            new Kit("Оборона", "shield:1", "cobbled_deepslate:24"),
            new Kit("tacticalmobs.kit.demolition", "tnt:3", "fire_charge:3"),
            new Kit("Строитель", "cobblestone:48", "torch:24", "iron_pickaxe:1"),
            new Kit("Боец", "golden_apple:1", "shield:1", "cooked_beef:16"),
            new Kit("Стрелок", "crossbow:1", "arrow:48", "firework_rocket:8"),
            new Kit("Спасение", "totem_of_undying:1", "golden_apple:1"),
            new Kit("Фонарщик", "lantern:8", "torch:32", "glowstone:6"),
            new Kit("Разведчик", "spyglass:1", "ender_pearl:3", "bread:10"),
            new Kit("Ловчий", "oak_pressure_plate:4", "cobweb:4", "bell:1"),
            new Kit("Сапёр", "iron_pickaxe:1", "obsidian:6", "water_bucket:1"),
            new Kit("Зимовка", "campfire:2", "leather_boots:1", "pumpkin_pie:8"),
            new Kit("Рыцарь", "iron_sword:1", "iron_helmet:1", "iron_chestplate:1"));

    private static void giveKit(ServerPlayer p, int night) {
        // веса по порядку KITS
        int index = weightedIndex(night == 0 ? new int[]{14,12,12,6,10,8,2,0,10,9,7,5,5,2}
                : night == 1 ? new int[]{9,9,9,8,7,8,6,2,8,7,7,8,5,7}
                : new int[]{6,8,8,9,5,8,9,8,6,7,6,8,3,9}, p.getRandom());
        Kit kit = KITS.get(index);
        p.sendSystemMessage(Component.translatable("§bТактический набор «%s»:", Component.translatable(kit.name())));
        for (String part : kit.items()) {
            String[] a = part.split(":");
            give(p, a[0], Integer.parseInt(a[1]), night);
        }
    }


    private static int weightedIndex(int[] weights, RandomSource r) {
        int total = Arrays.stream(weights).sum();
        int roll = r.nextInt(total);
        for (int i = 0; i < weights.length; i++) {
            roll -= weights[i];
            if (roll < 0) return i;
        }
        return weights.length - 1;
    }

    private static void giveAbility(ServerPlayer p, int night) {
        RandomSource r = p.getRandom();
        int id = weightedIndex(night == 0 ? new int[]{15,15,15,15,2,15,10,8,3,2,8,6,3,3}
                : night == 1 ? new int[]{15,15,12,12,8,12,8,8,7,3,7,5,6,4}
                : new int[]{12,12,12,10,12,10,8,10,9,5,6,4,9,6}, r);
        int duration = (night == 2 ? 180 : night == 1 ? 120 : 90) * 20;
        String name;
        switch (id) {
            case 0 -> { name = "регенерация"; p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, duration, 0)); }
            case 1 -> { name = "сила"; p.addEffect(new MobEffectInstance(MobEffects.STRENGTH, duration, 0)); }
            case 2 -> { name = "сопротивление"; p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, duration, 0)); }
            case 3 -> { name = "скорость II"; p.addEffect(new MobEffectInstance(MobEffects.SPEED, duration, 1)); }
            case 4 -> { name = "поглощение II"; p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, duration, 1)); }
            case 5 -> { name = "ночное зрение"; p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, duration, 0)); }
            case 6 -> { name = "огнестойкость"; p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, duration, 0)); }
            case 7 -> { name = "спешка"; p.addEffect(new MobEffectInstance(MobEffects.HASTE, duration, 0)); }
            case 8 -> { name = "прыгучесть II"; p.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, duration, 1)); }
            case 9 -> { name = "сопротивление II"; p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, duration / 2, 1)); }
            case 10 -> { name = "плавное падение"; p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, duration, 0)); }
            case 11 -> { name = "подводное дыхание"; p.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, duration, 0)); }
            case 12 -> { name = "прилив здоровья"; p.addEffect(new MobEffectInstance(MobEffects.HEALTH_BOOST, duration, 1)); }
            default -> { name = "невидимость"; p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 30 * 20, 0)); }
        }
        p.sendSystemMessage(Component.translatable("§dВременная способность: %s.", Component.translatable(name)));
    }

    private static void giveBossReward(ServerPlayer p, int night) {
        RandomSource r = p.getRandom();
        int roll = r.nextInt(100);
        ItemStack reward = ItemStack.EMPTY;
        int abilityFrom = 100;
        if (night == 0) {
            if (roll < 40) reward = new ItemStack(Items.ENCHANTED_BOOK);
            else if (roll < 75) reward = new ItemStack(Items.DIAMOND,4+r.nextInt(9));
            else if (roll < 90) reward = new ItemStack(Items.NETHERITE_SCRAP,1+r.nextInt(3));
            else if (roll < 98) reward = new ItemStack(Items.TOTEM_OF_UNDYING);
            else reward = new ItemStack(Items.NETHERITE_INGOT);
        } else if (night == 1) {
            if (roll < 20) reward = new ItemStack(Items.ENCHANTED_BOOK);
            else if (roll < 40) reward = new ItemStack(Items.DIAMOND,4+r.nextInt(9));
            else if (roll < 70) reward = new ItemStack(Items.NETHERITE_SCRAP,1+r.nextInt(3));
            else if (roll < 90) reward = new ItemStack(Items.TOTEM_OF_UNDYING);
            else if (roll < 98) reward = new ItemStack(Items.NETHERITE_INGOT);
            else abilityFrom = 98;
        } else {
            if (roll < 10) reward = new ItemStack(Items.ENCHANTED_BOOK);
            else if (roll < 20) reward = new ItemStack(Items.DIAMOND,4+r.nextInt(9));
            else if (roll < 40) reward = new ItemStack(Items.NETHERITE_SCRAP,1+r.nextInt(3));
            else if (roll < 60) reward = new ItemStack(Items.TOTEM_OF_UNDYING);
            else if (roll < 80) reward = new ItemStack(Items.NETHERITE_INGOT);
            else abilityFrom = 80;
        }
        if (roll >= abilityFrom) giveAbility(p, night);
        else give(p, reward);
        p.sendSystemMessage(Component.translatable("§6Награда за босса!"));
    }

    private static void give(ServerPlayer p, ItemStack stack) {
        if (stack.isEmpty()) return;
        if (stack.getItem() == Items.ENCHANTED_BOOK) stack = enchantedBook(p);
        p.sendSystemMessage(Component.translatable("§aНаграда: §f%s x%s", stack.getHoverName(), stack.getCount()));
        if (!p.getInventory().add(stack)) p.drop(stack, false);
    }

    /** Книга с чарами, как из случайного лута (уровень 30). */
    private static ItemStack enchantedBook(ServerPlayer p) {
        var access = p.level().registryAccess();
        var pool = access.lookupOrThrow(Registries.ENCHANTMENT).get(EnchantmentTags.ON_RANDOM_LOOT);
        return EnchantmentHelper.enchantItem(p.getRandom(), new ItemStack(Items.BOOK), 30, access, pool);
    }

    private static ItemStack enchant(ServerPlayer p, ItemStack stack, int level) {
        var access = p.level().registryAccess();
        var pool = access.lookupOrThrow(Registries.ENCHANTMENT).get(EnchantmentTags.ON_RANDOM_LOOT);
        return EnchantmentHelper.enchantItem(p.getRandom(), stack, level, access, pool);
    }

    private static void load(MinecraftServer s) {
        PLAYERS.clear();
        saveFile = s.getWorldPath(LevelResource.ROOT).resolve("tacticalmobs-night-combos.properties");
        if (!Files.exists(saveFile)) return;
        Properties props = new Properties();
        try (var in = Files.newInputStream(saveFile)) {
            props.load(in);
            for (String key : props.stringPropertyNames()) {
                if (!key.endsWith(".points")) continue;
                UUID id = UUID.fromString(key.substring(0, key.length()-7));
                Progress p = new Progress();
                p.points = Integer.parseInt(props.getProperty(key, "0"));
                p.night = Long.parseLong(props.getProperty(id + ".night", "-1"));
                p.lastKill = Long.parseLong(props.getProperty(id + ".lastKill", "0"));
                String claimed = props.getProperty(id + ".claimed", "");
                for (String part : claimed.split(",")) if (!part.isBlank()) p.claimed.add(Integer.parseInt(part));
                PLAYERS.put(id,p);
            }
        } catch (Exception e) {
            TacticalMobs.LOGGER.warn(Lang.t("Не удалось загрузить ночные комбо: %s", e.toString()));
            if (!dev.tacticalmobs.util.Backup.copy(saveFile)) saveFile = null;
        }
    }

    private static void save() {
        if (saveFile == null) return;
        dirty = false;
        Properties props = new Properties();
        for (var entry : PLAYERS.entrySet()) {
            String id = entry.getKey().toString(); Progress p = entry.getValue();
            props.setProperty(id+".points", Integer.toString(p.points));
            props.setProperty(id+".night", Long.toString(p.night));
            props.setProperty(id+".lastKill", Long.toString(p.lastKill));
            props.setProperty(id+".claimed", String.join(",", p.claimed.stream().sorted().map(String::valueOf).toList()));
        }
        try {
            Files.createDirectories(saveFile.getParent());
            try (var out = Files.newOutputStream(saveFile)) { props.store(out, "Tactical Mobs night kill combos"); }
        } catch (IOException e) {
            dirty = true; // повторим позже
            TacticalMobs.LOGGER.warn(Lang.t("Не удалось сохранить ночные комбо: %s", e.toString()));
        }
    }
}
