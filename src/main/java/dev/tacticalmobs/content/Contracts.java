package dev.tacticalmobs.content;

import dev.tacticalmobs.util.Lang;
import dev.tacticalmobs.util.Names;
import net.minecraft.ChatFormatting;
import dev.tacticalmobs.TacticalMobs;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.event.BloodMoon;
import dev.tacticalmobs.event.NightComboRewards;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/** 400 контрактов из resources/tacticalmobs/contracts.tsv и цепочки. Долгие контракты в LongContracts. */
public final class Contracts {
    static final int SLOTS = 2, OFFERS = 6;

    record Contract(String id, boolean night, int difficulty, String type, String target, int count,
                    String title, String reward, int points) {}

    private record Step(String type, String target, int count, String title) {}

    private record Chain(String title, String reward, List<Step> steps) {}

    private static final Map<String, Contract> ALL = new java.util.LinkedHashMap<>();
    private static final Map<String, Chain> CHAINS = new java.util.LinkedHashMap<>();
    private static final Map<String, ServerBossEvent> BARS = new HashMap<>();
    private static final Map<UUID, Vec3> LAST_POS = new HashMap<>();
    private static final Map<UUID, Double> WALKED = new HashMap<>();
    private static MinecraftServer server;
    private static long lastTime = Long.MIN_VALUE;

    static {
        CHAINS.put("hunter", new Chain("Охотник", "*diamond_sword:1,enchanted_book:2", List.of(
                new Step("KILL", "minecraft:zombie,minecraft:husk", 50, "Убить зомби"),
                new Step("KILL", "minecraft:skeleton,minecraft:stray,minecraft:bogged", 30, "Убить скелетов"),
                new Step("ROLE", "commander", 1, "Убить командира"))));
        CHAINS.put("survivor", new Chain("Выживший", "totem_of_undying:2,netherite_scrap:3", List.of(
                new Step("NIGHT", "any", 3, "Ночей подряд без смерти"),
                new Step("NIGHT", "any", 7, "Ночей подряд без смерти"),
                new Step("NIGHT", "any", 15, "Ночей подряд без смерти"))));
        CHAINS.put("moon", new Chain("Лунный страж", "elytra:1", List.of(
                new Step("NIGHT", "blood", 1, "Пережить кровавую ночь"),
                new Step("NIGHT", "fog", 1, "Пережить туманную ночь"),
                new Step("NIGHT", "siege", 1, "Пережить осаду"),
                new Step("NIGHT", "nightmare", 1, "Пережить кошмарную ночь"))));
        CHAINS.put("fortress", new Chain("Крепость", "beacon:1", List.of(
                new Step("NIGHT", "fortress", 3, "Отбить осаду и сохранить кровать"))));
    }

    private Contracts() {}

    public static void register() {
        loadList();
        ServerLifecycleEvents.SERVER_STARTED.register(s -> server = s);
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            server = null;
            lastTime = Long.MIN_VALUE;
            BARS.clear();
            LAST_POS.clear();
            WALKED.clear();
        });
        ServerTickEvents.END_SERVER_TICK.register(Contracts::tick);
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayer p) {
                died(p);
                return;
            }
            if (entity instanceof Mob mob && source.getEntity() instanceof ServerPlayer p) {
                killed(p, mob, source.getDirectEntity() instanceof Projectile, source.getDirectEntity() == p);
            }
        });
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
            if (blocked || taken <= 0 || !(entity instanceof ServerPlayer p)) return;
            for (int slot = 0; slot < SLOTS; slot++) {
                Contract c = current(p, slot);
                if (c != null && c.type().equals("NOHIT")) Store.set(key(p, slot, "progress"), 0);
            }
        });
    }

    private static void loadList() {
        var stream = Contracts.class.getResourceAsStream("/tacticalmobs/contracts.tsv");
        if (stream == null) {
            TacticalMobs.LOGGER.error(Lang.t("Не найден список контрактов"));
            return;
        }
        try (var in = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            for (String line; (line = in.readLine()) != null; ) {
                String[] a = line.split("\t");
                if (a.length != 9 || line.startsWith("#")) continue;
                ALL.put(a[0], new Contract(a[0], a[1].equals("night"), Integer.parseInt(a[2]), a[3], a[4],
                        Integer.parseInt(a[5]), a[6], a[7], Integer.parseInt(a[8])));
            }
        } catch (Exception e) {
            TacticalMobs.LOGGER.error(Lang.t("Не удалось прочитать список контрактов"), e);
        }
        TacticalMobs.LOGGER.info(Lang.t("Загружено контрактов: %s", ALL.size()));
    }

    // ------------------------------------------------------------------ время

    private static long time() {
        return server.overworld().getOverworldClockTime();
    }

    private static long tod() {
        return Math.floorMod(time(), 24000L);
    }

    /** Новые сутки контрактов начинаются на рассвете (23000). */
    static long day() {
        return Math.floorDiv(time() + 1000L, 24000L);
    }

    private static boolean isNight() {
        return Math.floorMod(time() + 1000L, 24000L) >= 14000L;
    }

    private static String period() {
        return day() + (isNight() ? "n" : "d");
    }

    private static String key(ServerPlayer p, String name) {
        return "c." + p.getUUID() + "." + name;
    }

    /** Ячейка 0 хранится под старыми ключами, чтобы взятый раньше контракт не пропал. */
    private static String key(ServerPlayer p, int slot, String name) {
        return key(p, (slot == 0 ? "" : "b.") + name);
    }

    static Contract current(ServerPlayer p, int slot) {
        if (server == null) return null;
        Contract c = ALL.get(Store.get(key(p, slot, "id"), ""));
        return c != null && period().equals(Store.get(key(p, slot, "period"), "")) ? c : null;
    }

    private static boolean anyActive(ServerPlayer p) {
        for (int slot = 0; slot < SLOTS; slot++) if (current(p, slot) != null) return true;
        return false;
    }

    static int progress(ServerPlayer p, int slot) {
        return Store.getInt(key(p, slot, "progress"));
    }

    /** Взятые за эту смену (включая выполненные и отменённые): не больше SLOTS. */
    static List<String> taken(ServerPlayer p) {
        List<String> out = new ArrayList<>();
        String[] a = Store.get(key(p, "taken"), "").split("\\|");
        if (a.length == 2 && a[0].equals(period())) {
            out.addAll(List.of(a[1].split(",")));
            return out;
        }
        // данные прошлой версии мода
        if (Store.get(key(p, "done"), "").equals(period())) out.add("?");
        for (int slot = 0; slot < SLOTS; slot++) {
            Contract c = current(p, slot);
            if (c != null) out.add(c.id());
        }
        return out;
    }

    private static boolean eligible(ServerPlayer p) {
        return !p.isSpectator() && !p.isCreative();
    }

    // ------------------------------------------------------------------ предложения и команды

    /** Список фиксируется на смену: начавшаяся особая ночь не меняет номера уже показанных заданий. */
    static List<Contract> offers(ServerPlayer p) {
        int reroll = Store.get(key(p, "rerollDay"), "").equals(period()) ? Math.max(1, Store.getInt(key(p, "rerollN"))) : 0;
        Random r = new Random((p.getUUID() + "|" + period() + "|" + reroll + "|" + worldSalt()).hashCode());
        String stamp = period() + "|" + reroll;
        String[] saved = Store.get(key(p, "offers"), "").split("\\|");
        if (saved.length == 3 && (saved[0] + "|" + saved[1]).equals(stamp)) {
            List<Contract> kept = java.util.Arrays.stream(saved[2].split(",")).map(ALL::get).toList();
            if (!kept.contains(null) && kept.size() == OFFERS) return kept;
        }
        List<Contract> out = new ArrayList<>();
        for (int d = 1; d <= 3; d++) {
            int diff = d;
            List<Contract> pool = ALL.values().stream()
                    .filter(c -> c.night() == isNight() && c.difficulty() == diff && possible(c)).toList();
            List<Contract> left = new ArrayList<>(pool);
            for (int i = 0; i < OFFERS / 3 && !left.isEmpty(); i++) out.add(left.remove(r.nextInt(left.size())));
        }
        Store.set(key(p, "offers"), stamp + "|" + String.join(",", out.stream().map(Contract::id).toList()));
        return out;
    }

    /** Случайное число этого мира: без него в каждом новом мире выпадали бы одни и те же контракты. */
    static String worldSalt() {
        String salt = Store.get("contracts.salt", "");
        if (salt.isEmpty()) {
            salt = Long.toString(new Random().nextLong());
            Store.set("contracts.salt", salt);
        }
        return salt;
    }

    /** Незаконченные контракты прошлой смены: закрываем и возвращаем половину сданного. */
    static void expire(ServerPlayer p) {
        if (server == null || !p.isAlive()) return;
        for (int slot = 0; slot < SLOTS; slot++) {
            String id = Store.get(key(p, slot, "id"), "");
            if (id.isEmpty() || period().equals(Store.get(key(p, slot, "period"), ""))) continue;
            Contract c = ALL.get(id);
            int progress = progress(p, slot);
            close(p, slot);
            if (c == null) continue;
            msg(p, Component.translatable("tacticalmobs.c.expired", Component.translatable(c.title())).withStyle(ChatFormatting.RED));
            refundHalf(p, c, progress);
        }
    }

    /** Незавершённый DELIVER: возвращаем половину сданного с округлением вниз. */
    private static void refundHalf(ServerPlayer p, Contract c, int progress) {
        if (c.type().equals("DELIVER") && progress / 2 > 0) {
            msg(p, Component.translatable("tacticalmobs.c.refund").withStyle(ChatFormatting.GRAY));
            Loot.give(p, c.target(), progress / 2);
        }
    }

    /** Курьеры бывают только золотой ночью, воры берутся в ночь воров, босс только в кровавую. */
    private static boolean possible(Contract c) {
        if (!c.type().equals("ROLE")) return true;
        if (c.target().equals("thief")) return Nights.active() == Nights.Kind.THIEVES;
        if (c.target().equals("courier")) return Nights.active() == Nights.Kind.GOLD;
        if (c.target().equals("boss")) return BloodMoon.active();
        return true;
    }

    private static void msg(ServerPlayer p, String text) {
        p.sendSystemMessage(Component.literal(text));
    }

    private static void msg(ServerPlayer p, Component text) {
        p.sendSystemMessage(text);
    }

    static void take(ServerPlayer p, String id) {
        expire(p);
        if (!TacticalConfig.get().content.contracts) return;
        List<String> taken = taken(p);
        Contract c = offers(p).stream().filter(o -> o.id().equals(id)).findFirst().orElse(null);
        if (c == null || taken.contains(id)) return;
        int free = -1;
        for (int slot = SLOTS - 1; slot >= 0; slot--) if (Store.get(key(p, slot, "id"), "").isEmpty()) free = slot;
        if (taken.size() >= SLOTS || free < 0) {
            msg(p, Component.translatable("tacticalmobs.c.limit", SLOTS).withStyle(ChatFormatting.WHITE));
            return;
        }
        if (c.type().equals("SURVIVE") && (tod() < 12000 || tod() > 15000)) {
            msg(p, Component.translatable("tacticalmobs.c.nightonly").withStyle(ChatFormatting.WHITE));
            return;
        }
        taken.add(id);
        Store.set(key(p, "taken"), period() + "|" + String.join(",", taken));
        Store.set(key(p, free, "id"), c.id());
        Store.set(key(p, free, "period"), period());
        Store.set(key(p, free, "progress"), 0);
        msg(p, Component.translatable("tacticalmobs.c.taken", Component.translatable(c.title())).withStyle(ChatFormatting.GREEN));
    }

    static int rerollsLeft(ServerPlayer p) {
        String day = Long.toString(day());
        int used = Store.get(key(p, "rerollUsed"), "").equals(day) ? Math.max(1, Store.getInt(key(p, "rerollN"))) : 0;
        return Math.max(0, Progression.rerollLimit(p) - used);
    }

    static void reroll(ServerPlayer p) {
        expire(p);
        if (anyActive(p) || rerollsLeft(p) <= 0) {
            msg(p, Component.translatable("tacticalmobs.c.norerolls").withStyle(ChatFormatting.WHITE));
            return;
        }
        String day = Long.toString(day());
        int used = Store.get(key(p, "rerollUsed"), "").equals(day) ? Math.max(1, Store.getInt(key(p, "rerollN"))) : 0;
        Store.set(key(p, "rerollUsed"), day);
        Store.set(key(p, "rerollN"), used + 1);
        Store.set(key(p, "rerollDay"), period());
    }

    static void abandon(ServerPlayer p, int slot) {
        expire(p);
        Contract c = current(p, slot);
        if (c == null) return;
        int progress = progress(p, slot);
        close(p, slot);
        msg(p, Component.translatable("tacticalmobs.c.cancelled").withStyle(ChatFormatting.WHITE));
        refundHalf(p, c, progress);
    }

    static void chain(ServerPlayer p, String id) {
        if (CHAINS.containsKey(id)) Store.set("ch." + p.getUUID() + ".sel", id);
    }

    static boolean chainSelected(ServerPlayer p, String id) {
        return Store.get("ch." + p.getUUID() + ".sel", "").equals(id);
    }

    static String chainTitle(String id) {
        return CHAINS.get(id).title();
    }

    /** Текущий этап цепочки для меню. */
    static Object chainStep(ServerPlayer p, String id) {
        Chain ch = CHAINS.get(id);
        int step = Store.getInt(chainKey(p, id, "step"));
        if (step >= ch.steps().size()) return Gui.tr(ChatFormatting.GREEN, "tacticalmobs.chain.done");
        Step s = ch.steps().get(step);
        return Component.translatable(s.title()).append(" " + Store.getInt(chainKey(p, id, "n")) + "/" + s.count()).withStyle(ChatFormatting.WHITE);
    }

    static List<String> chainIds() {
        return List.copyOf(CHAINS.keySet());
    }

    /** Сдача предметов для контрактов DELIVER. */
    static void turnIn(ServerPlayer p) {
        expire(p);
        if (!eligible(p)) return;
        boolean wanted = LongContracts.turnIn(p); // сначала долгие, остаток идёт в обычные
        for (int slot = 0; slot < SLOTS; slot++) {
            Contract c = current(p, slot);
            if (c == null || !c.type().equals("DELIVER")) continue;
            wanted = true;
            var item = Loot.item(c.target());
            if (item == null) continue;
            int need = c.count() - progress(p, slot);
            int taken = 0;
            var inv = p.getInventory();
            for (int i = 0; i < inv.getContainerSize() && taken < need; i++) {
                ItemStack stack = inv.getItem(i);
                if (stack.getItem() != item || stack.isEnchanted() || stack.isDamaged() || !Artifacts.id(stack).isEmpty()) continue;
                int n = Math.min(need - taken, stack.getCount());
                stack.shrink(n);
                taken += n;
            }
            if (taken == 0) msg(p, Component.translatable("tacticalmobs.noitems").withStyle(ChatFormatting.WHITE));
            else add(p, slot, c, taken);
        }
        if (!wanted) msg(p, Component.translatable("tacticalmobs.c.nodeliver").withStyle(ChatFormatting.WHITE));
    }

    // ------------------------------------------------------------------ прогресс

    private static void add(ServerPlayer p, int slot, Contract c, int n) {
        int value = Math.min(c.count(), progress(p, slot) + n);
        Store.set(key(p, slot, "progress"), value);
        if (value >= c.count() && !c.type().equals("SURVIVE")) complete(p, slot, c);
    }

    private static void complete(ServerPlayer p, int slot, Contract c) {
        close(p, slot);
        msg(p, Component.translatable("tacticalmobs.c.done", Component.translatable(c.title())).withStyle(ChatFormatting.GOLD));
        ContractRewards.give(p, c.difficulty(), c.type().equals("DELIVER") ? c.target() : "-");
        Progression.addTokens(p, Progression.contractTokens(p, c.difficulty(),
                c.type().equals("DELIVER") ? c.target() : "-"));
        if (c.points() > 0) NightComboRewards.addBonus(p, c.points());
        String rec = "rec." + p.getUUID();
        Store.set(rec + ".name", p.getName().getString());
        Store.set(rec + ".done", Store.getInt(rec + ".done") + 1);
    }

    private static void close(ServerPlayer p, int slot) {
        Store.remove(key(p, slot, "id"));
        Store.remove(key(p, slot, "progress"));
    }

    static boolean matches(String target, Mob mob) {
        if (target.equals("any")) return mob.getType().getCategory() == MobCategory.MONSTER;
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString();
        for (String t : target.split(",")) if (t.equals(id)) return true;
        return false;
    }

    static boolean isRole(Mob mob, String role) {
        // хозяева построек: "lord" - страж или владыка, "overlord" - только владыка легендарной
        if (role.equals("lord") || role.equals("overlord")) {
            var custom = mob.getCustomName();
            if (custom == null || mob.getMaxHealth() < 50.0F) return false;
            String name = Names.id(custom);
            return name.startsWith("Владыка: ") || role.equals("lord") && name.startsWith("Страж: ");
        }
        Roles.Role r = Roles.of(mob);
        return r != null && r.key().equals(role);
    }

    private static void killed(ServerPlayer p, Mob mob, boolean projectile, boolean melee) {
        if (server == null || !eligible(p)) return;
        chainEvent(p, "KILL", mob);
        chainEvent(p, "ROLE", mob);
        LongContracts.killed(p, mob, projectile);
        Quests.killed(p, mob, projectile);
        String weapon = BuiltInRegistries.ITEM.getKey(p.getMainHandItem().getItem()).getPath();
        for (int slot = 0; slot < SLOTS; slot++) {
            Contract c = current(p, slot);
            if (c == null) continue;
            boolean ok = switch (c.type()) {
                case "KILL", "NOHIT", "SURVIVE" -> matches(c.target(), mob);
                case "BOW" -> projectile && matches(c.target(), mob);
                case "AXE" -> melee && weapon.endsWith("_axe") && matches(c.target(), mob);
                case "SWORD" -> melee && weapon.endsWith("_sword") && matches(c.target(), mob);
                case "SNEAK" -> p.isCrouching() && matches(c.target(), mob);
                case "ROLE" -> isRole(mob, c.target());
                default -> false;
            };
            if (ok) add(p, slot, c, 1);
        }
    }

    static void trapHit(ServerPlayer p) {
        event(p, "TRAP", 1);
    }

    static void lured(ServerPlayer p, int count) {
        event(p, "DECOY", count);
    }

    private static void event(ServerPlayer p, String type, int n) {
        if (!eligible(p)) return;
        for (int slot = 0; slot < SLOTS; slot++) {
            Contract c = current(p, slot);
            if (c != null && c.type().equals(type)) add(p, slot, c, n);
        }
    }

    private static void died(ServerPlayer p) {
        if (server == null) return;
        if (isNight()) Store.set("died." + p.getUUID(), day());
        Store.set(chainKey(p, "survivor", "n"), 0);
        for (int slot = 0; slot < SLOTS; slot++) {
            Contract c = current(p, slot);
            if (c == null) continue;
            if (c.type().equals("SURVIVE")) {
                close(p, slot);
                msg(p, Component.translatable("tacticalmobs.c.failed").withStyle(ChatFormatting.RED));
            } else if (c.type().equals("NOHIT")) {
                Store.set(key(p, slot, "progress"), 0);
            }
        }
    }

    // ------------------------------------------------------------------ цепочки

    private static String chainKey(ServerPlayer p, String chain, String name) {
        return "ch." + p.getUUID() + "." + chain + "." + name;
    }

    private static void chainEvent(ServerPlayer p, String type, Object what) {
        String id = Store.get("ch." + p.getUUID() + ".sel", "");
        Chain ch = CHAINS.get(id);
        if (ch == null) return;
        int step = Store.getInt(chainKey(p, id, "step"));
        if (step >= ch.steps().size()) return;
        Step s = ch.steps().get(step);
        if (!s.type().equals(type)) return;
        boolean ok = switch (type) {
            case "KILL" -> matches(s.target(), (Mob) what);
            case "ROLE" -> isRole((Mob) what, s.target());
            default -> s.target().equals(what);
        };
        if (!ok) return;
        int n = Store.getInt(chainKey(p, id, "n")) + 1;
        Store.set(chainKey(p, id, "n"), n);
        if (n < s.count()) return;
        step++;
        // серия «Выжившего» не сбрасывается между этапами, остальные считаются с нуля
        Store.set(chainKey(p, id, "step"), step);
        if (!id.equals("survivor")) Store.set(chainKey(p, id, "n"), 0);
        if (step >= ch.steps().size()) {
            msg(p, Component.translatable("tacticalmobs.chain.complete", Component.translatable(ch.title())).withStyle(ChatFormatting.LIGHT_PURPLE));
            Loot.giveAll(p, ch.reward());
        } else {
            msg(p, Component.translatable("tacticalmobs.chain.next", Component.translatable(ch.title()), Component.translatable(ch.steps().get(step).title())).withStyle(ChatFormatting.LIGHT_PURPLE));
        }
    }

    public static void nightSurvived(ServerPlayer p, String kind, boolean bedSafe) {
        if (server == null) return;
        chainEvent(p, "NIGHT", kind);
        if (!kind.equals("fortress")) {
            LongContracts.night(p, "special");
            Quests.night(p, "special");
        }
        if (bedSafe) chainEvent(p, "NIGHT", "fortress");
    }

    // ------------------------------------------------------------------ тик

    private static void tick(MinecraftServer s) {
        if (server == null || s.getTickCount() % 20 != 0 || s.overworld() == null) return;
        long now = time();
        long tod = tod();
        long day = day();
        // перемотка (сон, /time): такая ночь не считается пережитой
        boolean skipped = lastTime != Long.MIN_VALUE && (now < lastTime || now - lastTime > 200);
        long endedDay = lastTime == Long.MIN_VALUE ? day : Math.floorDiv(lastTime + 1000L, 24000L);
        boolean dawn = !skipped && day == endedDay + 1;
        lastTime = now;
        for (ServerPlayer p : s.getPlayerList().getPlayers()) {
            UUID id = p.getUUID();
            if (eligible(p) && tod >= 13000 && tod < 14000) Store.set("seen." + id, day);
            if (dawn) survivedNight(p, endedDay);
            expire(p);
            LongContracts.expire(p);
            walk(p);
            for (int slot = 0; slot < SLOTS; slot++) bar(p, slot, current(p, slot));
        }
    }

    /** Рассвет: игрок был с начала ночи, жив и не умирал в ней. */
    private static void survivedNight(ServerPlayer p, long night) {
        UUID id = p.getUUID();
        String d = Long.toString(night);
        if (!eligible(p) || !p.isAlive() || !d.equals(Store.get("seen." + id, ""))
                || d.equals(Store.get("died." + id, "")) || d.equals(Store.get("counted." + id, ""))) return;
        // пропущенная ночь (сон, не в сети, смерть) обрывает серию «ночей подряд»
        if (!Long.toString(night - 1).equals(Store.get("counted." + id, ""))) {
            Store.set(chainKey(p, "survivor", "n"), 0);
        }
        Store.set("counted." + id, d);
        chainEvent(p, "NIGHT", "any");
        LongContracts.night(p, "any");
        Quests.night(p, "any");

        for (int slot = 0; slot < SLOTS; slot++) {
            Contract c = ALL.get(Store.get(key(p, slot, "id"), ""));
            if (c != null && c.type().equals("SURVIVE") && (d + "n").equals(Store.get(key(p, slot, "period"), ""))
                    && progress(p, slot) >= c.count()) {
                complete(p, slot, c);
            }
        }
    }

    private static void walk(ServerPlayer p) {
        Vec3 now = p.position();
        Vec3 last = LAST_POS.put(p.getUUID(), now);
        if (last == null || !eligible(p) || p.isPassenger()) return;
        double dist = Math.hypot(now.x - last.x, now.z - last.z);
        if (dist > 15.0) return; // телепорт, элитры и т.п.
        double total = WALKED.getOrDefault(p.getUUID(), 0.0) + dist;
        int whole = (int) total;
        WALKED.put(p.getUUID(), total - whole);
        if (whole <= 0) return;
        LongContracts.walked(p, whole);
        Quests.walked(p, whole);
        event(p, "WALK", whole);
    }

    private static void bar(ServerPlayer p, int slot, Contract c) {
        String barKey = p.getUUID() + "/" + slot;
        ServerBossEvent bar = BARS.get(barKey);
        if (c == null) {
            if (bar != null) {
                bar.removeAllPlayers();
                BARS.remove(barKey);
            }
            return;
        }
        int progress = progress(p, slot);
        if (bar == null) {
            bar = new ServerBossEvent(UUID.randomUUID(), Component.literal(""),
                    BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.PROGRESS);
            BARS.put(barKey, bar);
        }
        bar.setName(Component.translatable(c.title()).append(" " + progress + "/" + c.count()));
        bar.setProgress(Math.min(1.0F, progress / (float) c.count()));
        if (!bar.getPlayers().contains(p)) {
            bar.removeAllPlayers();
            bar.addPlayer(p);
        }
    }
}
