package dev.tacticalmobs.content;

import dev.tacticalmobs.util.Lang;
import net.minecraft.ChatFormatting;
import dev.tacticalmobs.config.TacticalConfig;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Трёхдневные и семидневные контракты (в игровых днях). Идут параллельно обычным, по два каждого срока.
 * Состоят из нескольких целей; за период можно взять не больше SLOTS.
 */
final class LongContracts {
    private LongContracts() {}

    /** Типы целей: KILL, BOW, ROLE, DELIVER, WALK, NIGHT ("any" или "special"). */
    record Goal(String type, String target, int count, String title) {}

    record Deal(String id, int days, String title, List<Goal> goals) {}

    private static final int[] LENGTHS = {3, 7};

    private static final String ZOMBIES = "minecraft:zombie,minecraft:husk,minecraft:drowned,minecraft:zombie_villager";
    private static final String SKELETONS = "minecraft:skeleton,minecraft:stray,minecraft:bogged";
    private static final String SPIDERS = "minecraft:spider,minecraft:cave_spider";

    private static Goal kill(String target, int n, String title) { return new Goal("KILL", target, n, title); }
    private static Goal bow(String target, int n, String title) { return new Goal("BOW", target, n, title); }
    private static Goal role(String target, int n, String title) { return new Goal("ROLE", target, n, title); }
    private static Goal deliver(String item, int n, String title) { return new Goal("DELIVER", "minecraft:" + item, n, title); }
    private static Goal walk(int n) { return new Goal("WALK", "-", n, "Пройти пешком, блоков"); }
    private static Goal nights(int n) { return new Goal("NIGHT", "any", n, "Пережить ночей"); }
    private static Goal special(int n) { return new Goal("NIGHT", "special", n, "Пережить особых или кровавых ночей"); }

    private static Deal of(String id, int days, String title, Goal... goals) {
        return new Deal(id, days, title, List.of(goals));
    }

    private static final List<Deal> BASE = List.of(
            of("s_clean", 3, "Зачистка окрестностей", kill(ZOMBIES, 60, "Убить зомби"), kill(SKELETONS, 30, "Убить скелетов")),
            of("s_web", 3, "Паучьи тропы", kill(SPIDERS, 35, "Убить пауков"), deliver("string", 24, "Сдать нити")),
            of("s_arrow", 3, "Меткий глаз", bow("any", 45, "Убить из лука или арбалета"), deliver("bone", 24, "Сдать кости")),
            of("s_creeper", 3, "Сапёрный отряд", kill("minecraft:creeper", 20, "Убить криперов"), deliver("gunpowder", 16, "Сдать порох")),
            of("s_scout", 3, "Дальняя разведка", walk(3000), kill("any", 50, "Убить враждебных мобов")),
            of("s_watch", 3, "Ночной дозор", nights(2), kill("any", 80, "Убить враждебных мобов")),
            of("s_leader", 3, "Обезглавить отряд", role("commander", 1, "Убить командира"), kill("any", 60, "Убить враждебных мобов")),
            of("s_rot", 3, "Санитарные работы", kill(ZOMBIES, 50, "Убить зомби"), deliver("rotten_flesh", 40, "Сдать гнилую плоть")),
            of("w_war", 7, "Большая охота", kill(ZOMBIES, 180, "Убить зомби"), kill(SKELETONS, 100, "Убить скелетов"),
                    kill("minecraft:creeper", 40, "Убить криперов")),
            of("w_siege", 7, "Неделя в осаде", nights(4), special(2), kill("any", 250, "Убить враждебных мобов")),
            of("w_elite", 7, "Охота на элиту", role("commander", 3, "Убить командиров"), role("shaman", 2, "Убить шаманов"),
                    role("shield", 3, "Убить щитоносцев")),
            of("w_supply", 7, "Снабжение гарнизона", deliver("rotten_flesh", 96, "Сдать гнилую плоть"),
                    deliver("bone", 64, "Сдать кости"), deliver("gunpowder", 32, "Сдать порох"), deliver("spider_eye", 20, "Сдать паучьи глаза")),
            of("w_range", 7, "Мастер стрельбы", bow(SKELETONS, 60, "Убить скелетов из лука"), bow("any", 120, "Убить из лука или арбалета"),
                    nights(3)),
            of("w_march", 7, "Великий поход", walk(10000), nights(3), kill("any", 150, "Убить враждебных мобов")),
            of("w_hunt", 7, "Охотник за тенями", kill("minecraft:enderman", 20, "Убить эндерменов"),
                    kill("minecraft:witch", 6, "Убить ведьм"), special(2)));

    static final int SLOTS = 2, OFFERS = 6;

    /** Основные 16 плюс по 100 каждого срока из long_contracts.tsv (делает tools/gen_quests.py). */
    private static final List<Deal> ALL = loadAll();

    private static List<Deal> loadAll() {
        List<Deal> out = new ArrayList<>(BASE);
        try (var in = LongContracts.class.getResourceAsStream("/tacticalmobs/long_contracts.tsv")) {
            if (in != null) {
                for (String line : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\n")) {
                    String[] a = line.strip().split("\t");
                    if (a.length != 4) continue;
                    List<Goal> goals = new ArrayList<>();
                    for (String part : a[3].split(";")) {
                        String[] g = part.split("\\|");
                        goals.add(new Goal(g[0], g[1], Integer.parseInt(g[2]), g[3]));
                    }
                    out.add(new Deal(a[0], Integer.parseInt(a[1]), a[2], List.copyOf(goals)));
                }
            }
        } catch (java.io.IOException | NumberFormatException e) {
            dev.tacticalmobs.TacticalMobs.LOGGER.error(Lang.t("Не удалось прочитать долгие контракты"), e);
        }
        return List.copyOf(out);
    }

    private static String key(ServerPlayer p, int days, int slot, String name) {
        return "lc." + p.getUUID() + "." + days + "." + (slot == 0 ? "" : "b.") + name;
    }

    private static Component title(int days) {
        return Component.translatable(days == 3 ? "tacticalmobs.l.three" : "tacticalmobs.l.seven");
    }

    private static void msg(ServerPlayer p, Component text) {
        p.sendSystemMessage(text);
    }

    static Deal current(ServerPlayer p, int days, int slot) {
        String id = Store.get(key(p, days, slot, "id"), "");
        for (Deal c : ALL) if (c.id().equals(id) && c.days() == days) return c;
        return null;
    }

    static int progress(ServerPlayer p, int days, int slot, int goal) {
        return Store.getInt(key(p, days, slot, "p" + goal));
    }

    private static boolean possible(Deal c) {
        var cfg = TacticalConfig.get().content;
        for (Goal g : c.goals()) {
            if (g.type().equals("ROLE") && !cfg.specialMobs) return false;
            if (g.target().equals("special") && !cfg.specialNights) return false;
        }
        return true;
    }

    static List<Deal> offers(ServerPlayer p, int days) {
        long cycle = Math.floorDiv(Contracts.day(), days);
        Random r = new Random((p.getUUID() + "|" + days + "|" + cycle + "|" + Contracts.worldSalt()).hashCode());
        List<Deal> pool = new ArrayList<>(ALL.stream().filter(c -> c.days() == days && possible(c)).toList());
        List<Deal> out = new ArrayList<>();
        while (out.size() < OFFERS && !pool.isEmpty()) out.add(pool.remove(r.nextInt(pool.size())));
        return out;
    }

    /** Взятые за этот период, включая выполненные и отменённые. */
    static List<String> taken(ServerPlayer p, int days) {
        String cycle = Long.toString(Math.floorDiv(Contracts.day(), days));
        List<String> out = new ArrayList<>();
        String[] a = Store.get(key(p, days, 0, "taken"), "").split("\\|");
        if (a.length == 2 && a[0].equals(cycle)) {
            out.addAll(List.of(a[1].split(",")));
            return out;
        }
        if (Store.get(key(p, days, 0, "last"), "").equals(cycle)) out.add("?"); // данные прошлой версии
        return out;
    }

    static void take(ServerPlayer p, int days, String id) {
        if (!TacticalConfig.get().content.contracts) return;
        Deal c = offers(p, days).stream().filter(o -> o.id().equals(id)).findFirst().orElse(null);
        List<String> taken = taken(p, days);
        if (c == null || taken.contains(id)) return;
        int free = -1;
        for (int slot = SLOTS - 1; slot >= 0; slot--) {
            Deal active = current(p, days, slot);
            if (active == null) free = slot;
            else if (active.id().equals(id)) return;
        }
        if (free < 0 || taken.size() >= SLOTS) {
            msg(p, Component.translatable("tacticalmobs.l.limit", SLOTS).withStyle(ChatFormatting.WHITE));
            return;
        }
        clear(p, days, free);
        taken.add(id);
        Store.set(key(p, days, 0, "taken"), Math.floorDiv(Contracts.day(), days) + "|" + String.join(",", taken));
        Store.set(key(p, days, free, "id"), c.id());
        Store.set(key(p, days, free, "start"), Contracts.day());
        msg(p, Component.translatable("tacticalmobs.l.taken", Component.translatable(c.title()), days).withStyle(ChatFormatting.GREEN));
    }

    static long daysLeft(ServerPlayer p, int days, int slot) {
        long start = Long.parseLong(Store.get(key(p, days, slot, "start"), "0"));
        return Math.max(0, start + days - Contracts.day());
    }

    static void abandon(ServerPlayer p, int days, int slot) {
        Deal c = current(p, days, slot);
        if (c == null) return;
        msg(p, Component.translatable("tacticalmobs.l.cancelled", Component.translatable(c.title())).withStyle(ChatFormatting.WHITE));
        refund(p, days, slot, c);
        clear(p, days, slot);
    }

    /** Вызывается из тика после зачёта ночей, чтобы последняя ночь срока успела засчитаться. */
    static void expire(ServerPlayer p) {
        if (!p.isAlive()) return;
        for (int days : LENGTHS) {
            for (int slot = 0; slot < SLOTS; slot++) {
                Deal c = current(p, days, slot);
                if (c == null || daysLeft(p, days, slot) > 0) continue;
                msg(p, Component.translatable("tacticalmobs.l.expired", Component.translatable(c.title())).withStyle(ChatFormatting.RED));
                refund(p, days, slot, c);
                clear(p, days, slot);
            }
        }
    }

    /** Половина сданного возвращается, как в обычных контрактах. */
    private static void refund(ServerPlayer p, int days, int slot, Deal c) {
        for (int i = 0; i < c.goals().size(); i++) {
            Goal g = c.goals().get(i);
            int half = progress(p, days, slot, i) / 2;
            if (g.type().equals("DELIVER") && half > 0) Loot.give(p, g.target(), half);
        }
    }

    private static void clear(ServerPlayer p, int days, int slot) {
        Store.remove(key(p, days, slot, "id"));
        Store.remove(key(p, days, slot, "start"));
        for (int i = 0; i < 8; i++) Store.remove(key(p, days, slot, "p" + i));
    }

    private static void add(ServerPlayer p, int slot, Deal c, int i, int n) {
        Goal g = c.goals().get(i);
        int before = progress(p, c.days(), slot, i);
        if (before >= g.count()) return;
        int value = Math.min(g.count(), before + n);
        Store.set(key(p, c.days(), slot, "p" + i), value);
        if (value < g.count()) return;
        msg(p, Component.translatable("tacticalmobs.l.goal", Component.translatable(c.title()), Component.translatable(g.title())).withStyle(ChatFormatting.GREEN));
        for (int j = 0; j < c.goals().size(); j++) {
            if (progress(p, c.days(), slot, j) < c.goals().get(j).count()) return;
        }
        complete(p, slot, c);
    }

    private static void complete(ServerPlayer p, int slot, Deal c) {
        clear(p, c.days(), slot);
        boolean week = c.days() == 7;
        msg(p, Component.translatable("tacticalmobs.l.done", title(c.days()), Component.translatable(c.title())).withStyle(ChatFormatting.GOLD));
        ContractRewards.give(p, 3, "-");
        if (week) {
            ContractRewards.give(p, 3, "-");
            Loot.giveOneOf(p, "netherite_scrap:3", "totem_of_undying:1,diamond:6", "enchanted_golden_apple:1",
                    "netherite_upgrade_smithing_template:1", "*diamond_chestplate:1,diamond:4");
        }
        Progression.addTokens(p, week ? 25 : 10);
        Progression.addPoints(p, week ? 120 : 40);
        String rec = "rec." + p.getUUID();
        Store.set(rec + ".name", p.getName().getString());
        Store.set(rec + ".done", Store.getInt(rec + ".done") + 1);
    }

    /** Прибавляет прогресс всем подходящим целям активных контрактов. */
    private interface Match {
        int amount(Goal goal);
    }

    private static void each(ServerPlayer p, Match match) {
        if (!TacticalConfig.get().content.contracts) return;
        for (int days : LENGTHS) {
            for (int slot = 0; slot < SLOTS; slot++) {
                Deal c = current(p, days, slot);
                if (c == null) continue;
                for (int i = 0; i < c.goals().size() && current(p, days, slot) != null; i++) {
                    int n = match.amount(c.goals().get(i));
                    if (n > 0) add(p, slot, c, i, n);
                }
            }
        }
    }

    static void killed(ServerPlayer p, Mob mob, boolean projectile) {
        each(p, g -> switch (g.type()) {
            case "KILL" -> Contracts.matches(g.target(), mob) ? 1 : 0;
            case "BOW" -> projectile && Contracts.matches(g.target(), mob) ? 1 : 0;
            case "ROLE" -> Contracts.isRole(mob, g.target()) ? 1 : 0;
            default -> 0;
        });
    }

    static void walked(ServerPlayer p, int blocks) {
        each(p, g -> g.type().equals("WALK") ? blocks : 0);
    }

    /** kind: "any" раз за каждую пережитую ночь, "special" за особую или кровавую. */
    static void night(ServerPlayer p, String kind) {
        each(p, g -> g.type().equals("NIGHT") && g.target().equals(kind) ? 1 : 0);
    }

    /** true, если у игрока есть незаконченная цель сдачи (сообщения о результате уже отправлены). */
    static boolean turnIn(ServerPlayer p) {
        if (!TacticalConfig.get().content.contracts) return false;
        boolean wanted = false;
        int total = 0;
        for (int days : LENGTHS) {
            for (int slot = 0; slot < SLOTS; slot++) {
                Deal c = current(p, days, slot);
                if (c == null) continue;
                for (int i = 0; i < c.goals().size() && current(p, days, slot) != null; i++) {
                    Goal g = c.goals().get(i);
                    int need = g.count() - progress(p, days, slot, i);
                    if (!g.type().equals("DELIVER") || need <= 0) continue;
                    wanted = true;
                    var item = Loot.item(g.target());
                    if (item == null) continue;
                    int taken = 0;
                    var inv = p.getInventory();
                    for (int n = 0; n < inv.getContainerSize() && taken < need; n++) {
                        ItemStack stack = inv.getItem(n);
                        if (stack.getItem() != item || stack.isEnchanted() || stack.isDamaged() || !Artifacts.id(stack).isEmpty()) continue;
                        int part = Math.min(need - taken, stack.getCount());
                        stack.shrink(part);
                        taken += part;
                    }
                    if (taken == 0) continue;
                    total += taken;
                    msg(p, Component.translatable("tacticalmobs.l.turned", Component.translatable(c.title()), taken).withStyle(ChatFormatting.GREEN));
                    add(p, slot, c, i, taken);
                }
            }
        }
        if (wanted && total == 0) msg(p, Component.translatable("tacticalmobs.l.noitems").withStyle(ChatFormatting.WHITE));
        return wanted;
    }
}
