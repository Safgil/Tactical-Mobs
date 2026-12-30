package dev.tacticalmobs.content;

import dev.tacticalmobs.util.Names;
import net.minecraft.ChatFormatting;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.event.BloodMoon;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;

import java.util.List;
import java.util.UUID;

/**
 * Кампания кошмара: раз в несколько дней большая осада с полководцем. Подготовка ослабляет его,
 * поражение усиливает мобов. Четыре победы дают четыре печати и открывают финал у Трона кошмара.
 * Всё состояние хранится в данных мира (ключи campaign.*).
 */
public final class Campaign {
    private static final int SEALS = 4;
    private static final int MAX_CURSE = 3;
    private static final long[] WAVES = {14000, 16500, 19000};
    private static final int FIGHT = 0, THRONE = 1, BOSS = 2, DONE = 3;
    private static final String THRONE_LORD = "Владыка: Трон кошмара";

    private static ServerBossEvent bar;

    private Campaign() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(Campaign::tick);
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof Mob m && m instanceof Enemy && m.level() instanceof ServerLevel level) {
                died(level, m);
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> hideBar());
    }

    // ------------------------------------------------------------------ то, что нужно другим частям мода

    /** День (или ночь) большой осады: особые ночи в этот день не начинаются. */
    static boolean siegeDay(long day) {
        if (!TacticalConfig.get().content.campaign) return false;
        return number("campaign.night", -1) == day || stage() == FIGHT && number("campaign.next", -1) == day;
    }

    /** В эту ночь шла большая осада: сердце базы под ударом до рассвета. */
    static boolean siegeNight(long day) {
        return TacticalConfig.get().content.campaign && number("campaign.night", -1) == day;
    }

    /** Сколько раз мобы усилены после поражений. */
    static int curse() {
        return TacticalConfig.get().content.campaign ? Store.getInt("campaign.curse") : 0;
    }

    static void heartLost() {
        if (running()) Store.set("campaign.lost", 1);
    }

    static void campDestroyed() {
        if (!TacticalConfig.get().content.campaign || running() || stage() != FIGHT) return;
        Store.set("campaign.task.camp", 1);
    }

    // ------------------------------------------------------------------ состояние

    private static long number(String key, long def) {
        try {
            return Long.parseLong(Store.get(key, ""));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static int stage() {
        return Store.getInt("campaign.stage");
    }

    private static boolean running() {
        return !Store.get("campaign.siege", "").isEmpty();
    }

    private static boolean has(String key) {
        return !Store.get(key, "").isEmpty();
    }

    private static int days() {
        return Math.max(2, TacticalConfig.get().content.campaignDays);
    }

    private static Mob mob(ServerLevel level, String key) {
        String id = Store.get(key, "");
        if (id.isEmpty()) return null;
        return level.getEntity(UUID.fromString(id)) instanceof Mob m && m.isAlive() ? m : null;
    }

    private static List<ServerPlayer> players(ServerLevel level) {
        return level.players().stream().filter(p -> !p.isSpectator() && !p.isCreative() && p.isAlive()).toList();
    }

    private static void say(MinecraftServer server, Component text) {
        server.getPlayerList().broadcastSystemMessage(text, false);
    }

    // ------------------------------------------------------------------ ход кампании

    private static void tick(MinecraftServer server) {
        if (server.getTickCount() % 20 != 0) return;
        if (!TacticalConfig.get().content.campaign) {
            hideBar();
            return;
        }
        ServerLevel level = server.overworld();
        if (level == null) return;
        long time = level.getOverworldClockTime();
        long day = Math.floorDiv(time, 24000L), tod = Math.floorMod(time, 24000L);
        if (number("campaign.next", -1) < 0) {
            Store.set("campaign.next", Math.max(day, TacticalConfig.get().content.graceDays) + days());
        }
        List<ServerPlayer> players = players(level);
        if (tod >= 13000 && tod < 23000) strengthen(server, level, players);
        switch (stage()) {
            case FIGHT -> {
                if (running()) siege(server, level, day, tod, players);
                else prepare(server, level, day, tod, players);
            }
            case BOSS -> finale(level, players);
            default -> { }
        }
    }

    /** Дни между осадами: напоминания, лагерь и лазутчик. */
    private static void prepare(MinecraftServer server, ServerLevel level, long day, long tod, List<ServerPlayer> players) {
        long next = number("campaign.next", day + days());
        if (day > next) { // день пропустили командой времени
            next = tod < 12000 ? day : day + 1;
            Store.set("campaign.next", next);
        }
        if (day == next && BloodMoon.isBloodDay(level, day)) {
            Store.set("campaign.next", day + 1);
            say(server, Component.translatable("Кровавая луна: большая осада откладывается на день.").withStyle(ChatFormatting.RED));
            return;
        }
        if (players.isEmpty()) return;

        if (tod < 12000 && day >= TacticalConfig.get().content.graceDays && number("campaign.told", -1) != day) {
            Store.set("campaign.told", day);
            say(server, day == next ? Component.translatable("Сегодня ночью большая осада!").withStyle(ChatFormatting.DARK_RED).append(Component.literal(" §7/campaign"))
                    : Component.translatable("До большой осады дней: %s.", next - day).withStyle(ChatFormatting.GOLD).append(Component.literal(" §7/campaign")));
        }

        // разведке нужна цель: если лагерей нет, мобы ставят новый
        if (tod < 12000 && day < next && server.getTickCount() % 600 == 0 && !has("campaign.task.camp")
                && TacticalConfig.get().content.camps && Store.keys("camp.").isEmpty()
                && day >= TacticalConfig.get().content.graceDays) {
            Camps.spawn(level, players.get(level.getRandom().nextInt(players.size())));
        }

        scout(level, day, tod, next, players);

        if (day != next) return;
        if (tod >= 18000) {
            Store.set("campaign.next", day + 1);
        } else if (tod >= 13000) {
            start(server, level, day, players);
        } else if (tod >= 12000) {
            for (ServerPlayer p : players) Nights.markRaided(p, day); // другие отряды сегодня не приходят
            if (number("campaign.warn", -1) != day) {
                Store.set("campaign.warn", day);
                say(server, Component.translatable("Армия кошмара строится. Большая осада вот-вот начнётся!").withStyle(ChatFormatting.DARK_RED));
            }
            keepAwake(players);
        }
    }

    private static void scout(ServerLevel level, long day, long tod, long next, List<ServerPlayer> players) {
        Mob alive = mob(level, "campaign.scout");
        if (tod < 13000 || tod >= 23000) {
            if (alive != null) alive.discard(); // ушёл до следующей ночи
            return;
        }
        if (has("campaign.task.scout") || alive != null || day >= next || next - day >= days()
                || day < TacticalConfig.get().content.graceDays || tod < 14000 || tod > 20000
                || number("campaign.scoutDay", -1) == day || BloodMoon.isBloodDay(level, day)
                || level.getRandom().nextInt(30) != 0) return;
        ServerPlayer p = players.get(level.getRandom().nextInt(players.size()));
        Mob m = Nights.spawn(level, "minecraft:husk", p.blockPosition(), 20, 32, p.blockPosition());
        if (m == null) return;
        m.setCustomName(Component.translatable("Лазутчик кошмара").withStyle(ChatFormatting.RED));
        m.setCustomNameVisible(true);
        m.setPersistenceRequired();
        m.addEffect(new MobEffectInstance(MobEffects.SPEED, 12000, 0));
        m.setTarget(p);
        Store.set("campaign.scout", m.getUUID());
        Store.set("campaign.scoutDay", day);
        p.sendSystemMessage(Component.translatable("Рядом бродит лазутчик. Убей его, пока он не ушёл.").withStyle(ChatFormatting.GOLD));
    }

    private static void start(MinecraftServer server, ServerLevel level, long day, List<ServerPlayer> players) {
        if (level.getDifficulty() == Difficulty.PEACEFUL) {
            Store.set("campaign.next", day + 1);
            return;
        }
        Store.set("campaign.siege", day);
        Store.set("campaign.night", day);
        Store.set("campaign.waves", has("campaign.task.camp") ? 1 : 0); // без лагеря на волну меньше
        Store.remove("campaign.lord");
        Store.remove("campaign.lost");
        for (ServerPlayer p : players) Nights.markRaided(p, day);
        say(server, Component.translatable("Большая осада началась! Убей полководца до рассвета.").withStyle(ChatFormatting.DARK_RED));
    }

    private static void siege(MinecraftServer server, ServerLevel level, long day, long tod, List<ServerPlayer> players) {
        long siege = number("campaign.siege", day);
        if (has("campaign.lost")) {
            defeat(server, siege, Component.translatable("Сердце базы разрушено. Осада проиграна.").withStyle(ChatFormatting.RED));
            return;
        }
        if (day != siege || tod < 13000 || tod >= 23000) {
            // поражение только при настоящем рассвете, когда полководец был и игроки на месте
            if (day == siege && tod >= 23000 && has("campaign.lord") && !players.isEmpty()) {
                Mob lord = mob(level, "campaign.lord");
                if (lord != null) lord.discard();
                defeat(server, siege, Component.translatable("Полководец ушёл непобеждённым. Осада проиграна.").withStyle(ChatFormatting.RED));
            } else {
                postpone(server, level, day, tod);
            }
            return;
        }
        for (ServerPlayer p : players) Nights.markRaided(p, day);
        keepAwake(players);
        if (players.isEmpty()) return;

        int waves = Store.getInt("campaign.waves");
        if (waves < WAVES.length && tod >= WAVES[waves]) {
            Store.set("campaign.waves", ++waves);
            wave(level, players, waves);
        }
        if (waves >= WAVES.length && !has("campaign.lord") && tod < 22000) lord(server, level, players);

        Mob lord = mob(level, "campaign.lord");
        if (lord == null) {
            hideBar();
            return;
        }
        if (bar == null) {
            bar = new ServerBossEvent(UUID.randomUUID(), Component.translatable("Полководец кошмара"),
                    BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);
        }
        bar.setProgress(Mth.clamp(lord.getHealth() / lord.getMaxHealth(), 0.0F, 1.0F));
        for (ServerPlayer p : level.players()) if (!bar.getPlayers().contains(p)) bar.addPlayer(p);
    }

    /** Куда идёт армия: сердце базы, иначе кровать, иначе сам игрок. Далёкие точки не берём. */
    private static BlockPos target(ServerLevel level, ServerPlayer p) {
        for (String prefix : new String[]{"heart.", "bed."}) {
            BlockPos at = Store.parsePos(Store.get(prefix + p.getUUID(), ""));
            if (at != null && level.hasChunkAt(at) && p.blockPosition().distSqr(at) < 96 * 96) return at;
        }
        return p.blockPosition();
    }

    private static void wave(ServerLevel level, List<ServerPlayer> players, int number) {
        int seals = Store.getInt("campaign.seals");
        String[] ids = switch (seals) {
            case 0 -> new String[]{"minecraft:zombie", "minecraft:skeleton", "minecraft:spider"};
            case 1 -> new String[]{"minecraft:zombie", "minecraft:skeleton", "minecraft:spider", "minecraft:husk"};
            case 2 -> new String[]{"minecraft:husk", "minecraft:skeleton", "minecraft:spider", "minecraft:creeper"};
            default -> new String[]{"minecraft:husk", "minecraft:skeleton", "minecraft:creeper", "minecraft:witch"};
        };
        for (ServerPlayer p : players) {
            BlockPos target = target(level, p);
            p.sendSystemMessage(Component.translatable("Большая осада: волна %s из %s!", number, WAVES.length).withStyle(ChatFormatting.RED));
            List<Mob> mobs = Nights.wave(level, p, target, 3 + number + seals * 2, ids);
            if (target.equals(p.blockPosition())) for (Mob m : mobs) m.setTarget(p);
        }
    }

    private static void lord(MinecraftServer server, ServerLevel level, List<ServerPlayer> players) {
        ServerPlayer p = players.get(level.getRandom().nextInt(players.size()));
        BlockPos target = target(level, p);
        Mob m = Nights.spawn(level, "minecraft:husk", target, 24, 32, target);
        if (m == null) return; // не нашлось места: попробуем через секунду
        int seals = Store.getInt("campaign.seals");
        Roles.apply(m, Roles.Role.COMMANDER);
        double health = 100 + seals * 50;
        if (has("campaign.task.scout")) health *= 0.7;
        if (has("campaign.task.host")) health *= 0.75;
        AttributeInstance max = m.getAttribute(Attributes.MAX_HEALTH);
        if (max != null) {
            max.setBaseValue(max.getBaseValue() * health / m.getMaxHealth());
            m.setHealth(m.getMaxHealth());
        }
        m.setCustomName(Component.translatable("Полководец кошмара").withStyle(ChatFormatting.DARK_RED));
        m.setCustomNameVisible(true);
        m.setPersistenceRequired();
        Foes.wear(m, EquipmentSlot.MAINHAND, seals >= 2 ? "diamond_axe" : "iron_axe");
        Store.set("campaign.lord", m.getUUID());
        say(server, Component.translatable("Полководец кошмара вышел на поле боя!").withStyle(ChatFormatting.DARK_RED));
        if (has("campaign.task.scout")) return; // лазутчик убит: свита не подошла
        for (Roles.Role role : new Roles.Role[]{Roles.Role.SHIELD, Roles.Role.SHAMAN}) {
            Mob guard = Nights.spawn(level, "minecraft:zombie", m.blockPosition(), 2, 6, target);
            if (guard != null) Roles.apply(guard, role);
        }
    }

    private static void keepAwake(List<ServerPlayer> players) {
        for (ServerPlayer p : players) {
            if (!p.isSleeping()) continue;
            p.stopSleepInBed(true, true);
            p.sendSystemMessage(Component.translatable("Во время большой осады не уснуть."));
        }
    }

    // ------------------------------------------------------------------ итоги

    private static void clearSiege() {
        for (String key : new String[]{"campaign.siege", "campaign.waves", "campaign.lord", "campaign.lost",
                "campaign.warn", "campaign.task.camp", "campaign.task.scout", "campaign.task.host",
                "campaign.scout", "campaign.scoutDay"}) {
            Store.remove(key);
        }
        hideBar();
    }

    /** Осаду прервали (пропуск времени, никого нет): задания сохраняются. */
    private static void postpone(MinecraftServer server, ServerLevel level, long day, long tod) {
        Mob lord = mob(level, "campaign.lord");
        if (lord != null) lord.discard();
        for (String key : new String[]{"campaign.siege", "campaign.waves", "campaign.lord", "campaign.night",
                "campaign.warn"}) {
            Store.remove(key);
        }
        hideBar();
        Store.set("campaign.next", tod < 12000 ? day : day + 1);
        say(server, Component.translatable("Большая осада прервана и перенесена.").withStyle(ChatFormatting.GRAY));
    }

    private static void defeat(MinecraftServer server, long siege, Component text) {
        int curse = Math.min(MAX_CURSE, Store.getInt("campaign.curse") + 1);
        Store.set("campaign.curse", curse);
        clearSiege();
        Store.set("campaign.next", siege + days());
        say(server, text);
        say(server, Component.translatable("Мобы стали сильнее (ступень %s из %s), сердце базы слабее. Победа в следующей осаде снимет это.", curse, MAX_CURSE).withStyle(ChatFormatting.RED));
    }

    private static void victory(ServerLevel level) {
        int seals = Store.getInt("campaign.seals") + 1;
        long siege = number("campaign.siege", 0);
        Store.set("campaign.seals", seals);
        Store.remove("campaign.curse");
        clearSiege();
        Store.set("campaign.next", siege + days());
        say(level.getServer(), Component.translatable("Осада отбита! Печать %s из %s.", seals, SEALS).withStyle(ChatFormatting.GOLD));
        for (ServerPlayer p : players(level)) {
            Progression.addTokens(p, 5 + 2 * seals);
            Loot.giveOneOf(p, "diamond:3,golden_apple:2", "emerald:16,experience_bottle:16", "*diamond_sword:1",
                    "*diamond_chestplate:1");
        }
        if (seals >= SEALS) {
            Store.set("campaign.stage", THRONE);
            say(level.getServer(), Component.translatable("Все печати собраны. Найди Трон кошмара и убей его владыку.").withStyle(ChatFormatting.DARK_PURPLE).append(Component.literal(" §7/campaign")));
        }
    }

    private static void died(ServerLevel level, Mob m) {
        if (!TacticalConfig.get().content.campaign) return;
        String id = m.getUUID().toString();
        Component custom = m.getCustomName();
        String name = Names.id(custom);
        if (running() && id.equals(Store.get("campaign.lord", ""))) {
            victory(level);
            return;
        }
        if (id.equals(Store.get("campaign.scout", ""))) {
            Store.remove("campaign.scout");
            if (stage() == FIGHT && !running()) {
                Store.set("campaign.task.scout", 1);
                say(level.getServer(), Component.translatable("Лазутчик убит: полководец придёт без свиты и слабее.").withStyle(ChatFormatting.GREEN));
            }
            return;
        }
        if (stage() == BOSS && id.equals(Store.get("campaign.boss", ""))) {
            complete(level);
            return;
        }
        if (stage() == THRONE && name.equals(THRONE_LORD)) {
            Store.set("campaign.stage", BOSS);
            Store.set("campaign.throne", Store.pos(m.blockPosition()));
            say(level.getServer(), Component.translatable("Трон опустел... и Повелитель кошмара идёт за тем, кто это сделал.").withStyle(ChatFormatting.DARK_PURPLE));
            return;
        }
        if (stage() == FIGHT && (name.startsWith("Страж: ") || name.startsWith("Владыка: "))) {
            if (name.equals(THRONE_LORD)) {
                say(level.getServer(), Component.translatable("Без четырёх печатей эта победа Повелителя не выманит. Понадобится другой Трон.").withStyle(ChatFormatting.GRAY));
            }
            if (!running() && !has("campaign.task.host")) {
                Store.set("campaign.task.host", 1);
                say(level.getServer(), Component.translatable("Хозяин постройки пал: полководец придёт ослабленным.").withStyle(ChatFormatting.GREEN));
            }
        }
    }

    /** Повелитель приходит к тому, кто стоит у Трона; если его выгрузило или не нашлось места, ждём. */
    private static void finale(ServerLevel level, List<ServerPlayer> players) {
        if (level.getDifficulty() == Difficulty.PEACEFUL) {
            Store.remove("campaign.boss");
            return;
        }
        if (has("campaign.boss")) return;
        BlockPos throne = Store.parsePos(Store.get("campaign.throne", ""));
        for (ServerPlayer p : players) {
            if (throne != null && p.blockPosition().distSqr(throne) > 64 * 64) continue;
            Mob boss = Foes.summonBoss(level, p, Roles.Role.NIGHTMARE);
            if (boss != null) {
                Store.set("campaign.boss", boss.getUUID());
                return;
            }
        }
    }

    private static void complete(ServerLevel level) {
        Store.set("campaign.stage", DONE);
        Store.remove("campaign.boss");
        say(level.getServer(), Component.translatable("Кошмар повержен. Кампания пройдена!").withStyle(ChatFormatting.GOLD).withStyle(ChatFormatting.BOLD));
        for (ServerPlayer p : players(level)) {
            Progression.addTokens(p, 30);
            Loot.giveAll(p, "totem_of_undying:1,diamond:8,enchanted_golden_apple:1");
        }
    }

    /** После поражений ночные мобы рядом с игроками получают эффекты. */
    private static void strengthen(MinecraftServer server, ServerLevel level, List<ServerPlayer> players) {
        int curse = curse();
        if (curse <= 0 || server.getTickCount() % 100 != 0) return;
        for (ServerPlayer p : players) {
            for (Mob m : level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(48.0),
                    m -> m instanceof Enemy && m.isAlive())) {
                m.addEffect(new MobEffectInstance(MobEffects.SPEED, 200, 0));
                if (curse >= 2) m.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 200, 0));
                if (curse >= 3) m.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 200, 0));
            }
        }
    }

    private static void hideBar() {
        if (bar != null) bar.removeAllPlayers();
        bar = null;
    }

    // ------------------------------------------------------------------ команды

    private static String mark(String key) {
        return has(key) ? "§a✔ " : "§7○ ";
    }

    /** Команда /campaign. */
    static void show(ServerPlayer p) {
        if (!TacticalConfig.get().content.campaign) {
            p.sendSystemMessage(Component.translatable("Кампания выключена в конфиге."));
            return;
        }
        ServerLevel level = p.level().getServer().overworld();
        long day = Math.floorDiv(level.getOverworldClockTime(), 24000L);
        int seals = Store.getInt("campaign.seals");
        p.sendSystemMessage(Component.translatable("Кампания кошмара").withStyle(ChatFormatting.DARK_PURPLE).append(Component.literal(" §7| ")).append(Component.translatable("печати:").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(" §6" + "◆".repeat(Math.min(seals, SEALS))
                + "§8" + "◇".repeat(Math.max(0, SEALS - seals)))));
        if (stage() == THRONE) {
            p.sendSystemMessage(Component.translatable("Найди Трон кошмара и убей его владыку. Поиск (нужны права оператора): ").withStyle(ChatFormatting.GRAY).append(Component.literal("/locate structure tacticalmobs:nightmare_throne")));
            return;
        }
        if (stage() == BOSS) {
            p.sendSystemMessage(Component.translatable("Убей Повелителя кошмара. Если его нет, вернись к Трону: ").withStyle(ChatFormatting.RED).append(Component.literal(Store.get("campaign.throne", "?"))));
            return;
        }
        if (stage() == DONE) {
            p.sendSystemMessage(Component.translatable("Кампания пройдена.").withStyle(ChatFormatting.GREEN));
            return;
        }
        long next = number("campaign.next", -1);
        p.sendSystemMessage(running() ? Component.translatable("Большая осада идёт. Убей полководца до рассвета.").withStyle(ChatFormatting.DARK_RED)
                : next < 0 ? Component.translatable("Дата осады ещё не назначена.").withStyle(ChatFormatting.GRAY)
                : next <= day ? Component.translatable("Большая осада сегодня ночью.").withStyle(ChatFormatting.DARK_RED)
                : Component.translatable("Большая осада через дней: %s", next - day).withStyle(ChatFormatting.GOLD));
        p.sendSystemMessage(Component.translatable("Подготовка:").withStyle(ChatFormatting.GRAY));
        p.sendSystemMessage(Component.literal(mark("campaign.task.camp")).append(Component.translatable("Разорить лагерь мобов: на волну меньше")).withStyle(has("campaign.task.camp") ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        p.sendSystemMessage(Component.literal(mark("campaign.task.scout")).append(Component.translatable("Убить лазутчика ночью: без свиты, -30%% здоровья")).withStyle(has("campaign.task.scout") ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        p.sendSystemMessage(Component.literal(mark("campaign.task.host")).append(Component.translatable("Победить хозяина постройки: -25%% здоровья")).withStyle(has("campaign.task.host") ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        int curse = curse();
        if (curse > 0) p.sendSystemMessage(Component.translatable("Мобы усилены после поражений: %s из %s", curse, MAX_CURSE).withStyle(ChatFormatting.RED));
    }

    /** /campaign siege (оператор): осада этой ночью, для проверки. */
    static void force(ServerPlayer p) {
        ServerLevel level = p.level().getServer().overworld();
        if (!TacticalConfig.get().content.campaign || stage() != FIGHT || running()) {
            p.sendSystemMessage(Component.translatable("Сейчас осаду назначить нельзя."));
            return;
        }
        long time = level.getOverworldClockTime();
        long day = Math.floorDiv(time, 24000L), tod = Math.floorMod(time, 24000L);
        Store.set("campaign.next", tod < 18000 ? day : day + 1);
        p.sendSystemMessage(tod < 18000 ? Component.translatable("Большая осада назначена на эту ночь.")
                : Component.translatable("Уже поздно: осада будет следующей ночью."));
    }

    /** /campaign restart (оператор): всё сначала. */
    static void restart(ServerPlayer p) {
        ServerLevel level = p.level().getServer().overworld();
        for (String key : new String[]{"campaign.lord", "campaign.scout", "campaign.boss"}) {
            Mob m = mob(level, key);
            if (m != null) m.discard();
        }
        for (String key : Store.keys("campaign.")) Store.remove(key);
        hideBar();
        p.sendSystemMessage(Component.translatable("Кампания начата заново."));
    }
}
