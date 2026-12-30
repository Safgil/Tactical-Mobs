package dev.tacticalmobs.content;

import dev.tacticalmobs.util.Lang;
import net.minecraft.ChatFormatting;
import dev.tacticalmobs.TacticalMobs;
import dev.tacticalmobs.config.TacticalConfig;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Квесты жителей: присесть и нажать по жителю. Главная история общая, у каждого жителя ещё своя ветка
 * (роль жителя определяется его UUID и не меняется).
 */
public final class Quests {
    private record Quest(String type, String target, int count, int difficulty, String title, String words, String prize) {}

    private record Branch(String id, String name, String icon) {}

    private static final Branch MAIN = new Branch("main", "История деревни", "bell");
    private static final List<Branch> ROLES = List.of(
            new Branch("elder", "Староста", "emerald"), new Branch("smith", "Кузнец", "anvil"),
            new Branch("healer", "Знахарка", "brewing_stand"), new Branch("hunter", "Следопыт", "bow"),
            new Branch("chronicler", "Летописец", "writable_book"));
    private static final Map<String, List<Quest>> ALL = load();

    private Quests() {}

    private static Map<String, List<Quest>> load() {
        Map<String, List<Quest>> out = new LinkedHashMap<>();
        try (var in = Quests.class.getResourceAsStream("/tacticalmobs/quests.tsv")) {
            if (in != null) {
                for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
                    String[] a = line.strip().split("\t");
                    if (a.length != 8) continue;
                    out.computeIfAbsent(a[0], k -> new ArrayList<>()).add(
                            new Quest(a[1], a[2], Integer.parseInt(a[3]), Integer.parseInt(a[4]), a[5], a[6], a[7]));
                }
            }
        } catch (java.io.IOException | NumberFormatException e) {
            TacticalMobs.LOGGER.error(Lang.t("Не удалось прочитать квесты жителей"), e);
        }
        return out;
    }

    public static void register() {
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (hand != InteractionHand.MAIN_HAND || !player.isCrouching() || !(player instanceof ServerPlayer p)
                    || p.isSpectator() || !TacticalConfig.get().content.contracts || !isVillager(entity)) {
                return InteractionResult.PASS;
            }
            open(p, roleOf(entity.getUUID()), entity);
            return InteractionResult.SUCCESS;
        });
    }

    private static boolean isVillager(Entity e) {
        return e.isAlive() && BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString().equals("minecraft:villager");
    }

    private static Branch roleOf(UUID id) {
        return ROLES.get(Math.floorMod(id.hashCode(), ROLES.size()));
    }

    private static String key(ServerPlayer p, String branch, String name) {
        return "q." + p.getUUID() + "." + branch + "." + name;
    }

    private static int step(ServerPlayer p, String branch) {
        return Store.getInt(key(p, branch, "step"));
    }

    /** Взятое и ещё не сданное задание ветки. */
    private static Quest active(ServerPlayer p, String branch) {
        List<Quest> list = ALL.getOrDefault(branch, List.of());
        int step = step(p, branch);
        return step < list.size() && Store.getInt(key(p, branch, "on")) == 1 ? list.get(step) : null;
    }

    private static int progress(ServerPlayer p, String branch) {
        return Store.getInt(key(p, branch, "n"));
    }

    private static List<Branch> branches() {
        List<Branch> out = new ArrayList<>(ROLES);
        out.add(0, MAIN);
        return out;
    }

    // ------------------------------------------------------------------ окно жителя

    private static void open(ServerPlayer p, Branch role, Entity villager) {
        Gui.open(p, Component.translatable("tacticalmobs.q.tasks", Component.translatable(role.name())), gui -> {
            gui.put(4, Gui.icon("villager_spawn_egg", Gui.tr(ChatFormatting.YELLOW, "tacticalmobs.q.facing", Component.translatable(role.name())),
                    Component.translatable("tacticalmobs.q.others").withStyle(ChatFormatting.GRAY), Component.translatable("tacticalmobs.q.where").withStyle(ChatFormatting.GRAY)));
            card(gui, p, MAIN, 20, villager);
            card(gui, p, role, 24, villager);
        });
    }

    private static void card(Gui gui, ServerPlayer p, Branch b, int slot, Entity villager) {
        List<Quest> list = ALL.getOrDefault(b.id(), List.of());
        int step = step(p, b.id());
        if (step >= list.size()) {
            gui.put(slot, Gui.icon(b.icon(), Gui.tr(ChatFormatting.GREEN, "tacticalmobs.q.branchdone", Component.translatable(b.name())), Gui.tr(ChatFormatting.GRAY, "tacticalmobs.q.of", list.size(), list.size())));
            return;
        }
        Quest q = list.get(step);
        boolean on = active(p, b.id()) != null;
        int have = progress(p, b.id());
        var objective = Component.empty().append(goal(q));
        if (on && !q.type().equals("DELIVER")) objective.append(" " + have + "/" + q.count());
        List<Object> lore = new ArrayList<>(List.of(
                Gui.tr(ChatFormatting.GRAY, "tacticalmobs.q.number", step + 1, list.size()),
                Gui.tr(ChatFormatting.WHITE, "tacticalmobs.q.quote", Component.translatable(q.words())),
                objective.withStyle(ChatFormatting.GOLD)));
        if (q.type().equals("DELIVER") && on) lore.add(Gui.tr(ChatFormatting.GRAY, "tacticalmobs.q.turned", have, q.count()));
        if (!q.prize().equals("-")) lore.add(Gui.tr(ChatFormatting.LIGHT_PURPLE, "tacticalmobs.q.prize"));
        lore.add(!on ? Gui.tr(ChatFormatting.YELLOW, "tacticalmobs.take")
                : q.type().equals("DELIVER") ? Gui.tr(ChatFormatting.YELLOW, "tacticalmobs.q.deliver")
                : have >= q.count() ? Gui.tr(ChatFormatting.GREEN, "tacticalmobs.q.claim") : Gui.tr(ChatFormatting.GRAY, "tacticalmobs.q.notyet"));
        gui.button(slot, Gui.icon(b.icon(), Component.translatable(b.name()).append(": ")
                        .append(Component.translatable(q.title())).withStyle(ChatFormatting.LIGHT_PURPLE), lore.toArray()),
                () -> click(p, b, villager));
    }

    private static Component goal(Quest q) {
        return switch (q.type()) {
            case "KILL", "BOW" -> Component.translatable(q.type().equals("BOW") ? "tacticalmobs.q.shoot" : "tacticalmobs.q.kill",
                    mobs(q.target()), q.count());
            case "ROLE" -> Component.translatable("tacticalmobs.q.role", role(q.target()), q.count());
            case "DELIVER" -> {
                var item = Loot.item(q.target());
                Component name = item == null ? Component.literal(q.target()) : new ItemStack(item).getItemName();
                yield Component.translatable("tacticalmobs.q.bring", name, q.count());
            }
            case "WALK" -> Component.translatable("tacticalmobs.q.walk", q.count());
            default -> Component.translatable(q.target().equals("special") ? "tacticalmobs.q.special" : "tacticalmobs.q.nights", q.count());
        };
    }

    private static Component mobs(String target) {
        String key = "witch";
        for (String mob : new String[] {"zombie", "skeleton", "spider", "creeper", "enderman"}) {
            if (target.contains(mob)) key = mob;
        }
        if (target.equals("any")) key = "any";
        return Component.translatable("tacticalmobs.q.mobs." + key);
    }

    private static Component role(String target) {
        String key = switch (target) {
            case "lord", "overlord", "commander", "shaman" -> target;
            default -> "shield";
        };
        return Component.translatable("tacticalmobs.q.role." + key);
    }

    private static void click(ServerPlayer p, Branch b, Entity villager) {
        // окно могли держать открытым, уйдя далеко
        if (!villager.isAlive() || villager.level() != p.level() || villager.distanceToSqr(p) > 64.0) return;
        List<Quest> list = ALL.getOrDefault(b.id(), List.of());
        int step = step(p, b.id());
        if (step >= list.size()) return;
        Quest q = list.get(step);
        if (active(p, b.id()) == null) {
            Store.set(key(p, b.id(), "on"), 1);
            Store.set(key(p, b.id(), "n"), 0);
            p.sendSystemMessage(Component.translatable("tacticalmobs.q.new", Component.translatable(q.title())).withStyle(ChatFormatting.GREEN));
            return;
        }
        if (q.type().equals("DELIVER")) deliver(p, b.id(), q);
        if (progress(p, b.id()) < q.count()) return;
        Store.set(key(p, b.id(), "step"), step + 1);
        Store.remove(key(p, b.id(), "on"));
        Store.remove(key(p, b.id(), "n"));
        p.sendSystemMessage(Component.translatable("tacticalmobs.q.done", Component.translatable(q.title())).withStyle(ChatFormatting.GOLD));
        ContractRewards.give(p, q.difficulty(), q.type().equals("DELIVER") ? q.target() : "-");
        Progression.addTokens(p, q.difficulty() * 2);
        Progression.addPoints(p, q.difficulty() * 10);
        if (!q.prize().equals("-")) Crafts.reward(p, q.prize());
    }

    private static void deliver(ServerPlayer p, String branch, Quest q) {
        var item = Loot.item(q.target());
        if (item == null) return;
        int need = q.count() - progress(p, branch), taken = 0;
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize() && taken < need; i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.getItem() != item || stack.isEnchanted() || stack.isDamaged() || !Artifacts.id(stack).isEmpty()) continue;
            int n = Math.min(need - taken, stack.getCount());
            stack.shrink(n);
            taken += n;
        }
        if (taken > 0) {
            Store.set(key(p, branch, "n"), progress(p, branch) + taken);
            // пустая тара остаётся у игрока
            if (q.target().equals("minecraft:lava_bucket")) Loot.give(p, "minecraft:bucket", taken);
            if (q.target().equals("minecraft:honey_bottle")) Loot.give(p, "minecraft:glass_bottle", taken);
        }
        else p.sendSystemMessage(Component.translatable("tacticalmobs.noitems").withStyle(ChatFormatting.GRAY));
    }

    // ------------------------------------------------------------------ прогресс

    private interface Match {
        int amount(Quest q);
    }

    private static void each(ServerPlayer p, Match match) {
        for (Branch b : branches()) {
            Quest q = active(p, b.id());
            if (q == null || q.type().equals("DELIVER")) continue;
            int have = progress(p, b.id()), n = match.amount(q);
            if (n <= 0 || have >= q.count()) continue;
            int value = Math.min(q.count(), have + n);
            Store.set(key(p, b.id(), "n"), value);
            if (value >= q.count()) {
                p.sendSystemMessage(Component.translatable("tacticalmobs.q.ready", Component.translatable(q.title()), Component.translatable(b == MAIN ? "tacticalmobs.q.any" : b.name())).withStyle(ChatFormatting.GREEN));
            }
        }
    }

    static void killed(ServerPlayer p, Mob mob, boolean projectile) {
        each(p, q -> switch (q.type()) {
            case "KILL" -> Contracts.matches(q.target(), mob) ? 1 : 0;
            case "BOW" -> projectile && Contracts.matches(q.target(), mob) ? 1 : 0;
            case "ROLE" -> Contracts.isRole(mob, q.target()) ? 1 : 0;
            default -> 0;
        });
    }

    static void walked(ServerPlayer p, int blocks) {
        each(p, q -> q.type().equals("WALK") ? blocks : 0);
    }

    static void night(ServerPlayer p, String kind) {
        each(p, q -> q.type().equals("NIGHT") && q.target().equals(kind) ? 1 : 0);
    }

    /** Значки прогресса по веткам для меню /contract. */
    static void overview(Gui gui, ServerPlayer p, int firstSlot) {
        int slot = firstSlot;
        for (Branch b : branches()) {
            List<Quest> list = ALL.getOrDefault(b.id(), List.of());
            int step = step(p, b.id());
            Quest q = active(p, b.id());
            List<Object> lore = new ArrayList<>(List.of(Gui.tr(ChatFormatting.GRAY, "tacticalmobs.quest.done", step, list.size())));
            if (q != null) {
                lore.add(Gui.tr(ChatFormatting.WHITE, q.title()));
                lore.add(Component.empty().append(goal(q)).withStyle(ChatFormatting.GOLD));
                lore.add(Gui.tr(ChatFormatting.GRAY, "tacticalmobs.quest.progress", progress(p, b.id()), q.count()));
            } else if (step < list.size()) {
                lore.add(Gui.tr(ChatFormatting.GRAY, "tacticalmobs.quest.none"));
            }
            gui.put(slot++, Gui.icon(b.icon(), Gui.tr(ChatFormatting.LIGHT_PURPLE, b.name()), lore.toArray()));
        }
    }
}
