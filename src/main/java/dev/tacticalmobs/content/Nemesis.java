package dev.tacticalmobs.content;

import dev.tacticalmobs.config.TacticalConfig;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.util.List;
import java.util.UUID;

/** Заклятый враг: моб, убивший игрока, возвращается следующей ночью сильнее и с именем. */
public final class Nemesis {
    private static final List<String> TYPES = List.of("minecraft:zombie", "minecraft:husk", "minecraft:drowned",
            "minecraft:skeleton", "minecraft:stray", "minecraft:bogged", "minecraft:spider", "minecraft:cave_spider",
            "minecraft:witch", "minecraft:vindicator", "minecraft:pillager");
    private static final String[] NAMES = {"Грок", "Мортис", "Хват", "Шрам", "Костолом", "Тихоня", "Гниль",
            "Клык", "Ворон", "Палач", "Сыч", "Ржавый"};
    private static final int MAX_RANK = 3;
    /** Дней покоя после победы над врагом. */
    private static final int REST_DAYS = 3;

    private Nemesis() {}

    public static void register() {
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (!TacticalConfig.get().content.nemesis) return;
            if (entity instanceof ServerPlayer p && source.getEntity() instanceof Mob killer) {
                playerKilled(p, killer);
            } else if (entity instanceof Mob mob) {
                mobKilled(mob, source.getEntity() instanceof ServerPlayer p ? p : null);
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(Nemesis::tick);
    }

    private static String key(UUID player, String name) {
        return "nem." + player + "." + name;
    }

    /** Чей это заклятый враг сейчас в мире; null, если ничей. */
    private static UUID owner(Mob mob) {
        String id = mob.getUUID().toString();
        for (String k : Store.keys("nem.")) {
            if (k.endsWith(".active") && Store.get(k, "").equals(id)) {
                return UUID.fromString(k.substring(4, k.length() - ".active".length()));
            }
        }
        return null;
    }

    private static void playerKilled(ServerPlayer p, Mob killer) {
        if (!(killer.level() instanceof ServerLevel level) || level != level.getServer().overworld()) return;
        long time = level.getOverworldClockTime();
        long day = Math.floorDiv(time, 24000L);
        // умер ночью: враг вернётся уже на следующую ночь, а не в эту же
        long from = Math.floorMod(time, 24000L) >= 13000L ? day + 1 : day;
        UUID id = p.getUUID();
        UUID owner = owner(killer);
        if (owner != null) {
            if (!owner.equals(id)) return; // чужой враг
            int rank = Math.min(MAX_RANK, Store.getInt(key(id, "rank")) + 1);
            Store.set(key(id, "rank"), rank);
            Store.set(key(id, "from"), from);
            Store.remove(key(id, "active"));
            killer.discard(); // не караулит место возрождения
            msg(p, Component.translatable("§4%s стал сильнее (ранг %s).", Component.translatable(Store.get(key(id, "name"), "Враг")), rank));
            return;
        }
        String type = BuiltInRegistries.ENTITY_TYPE.getKey(killer.getType()).toString();
        // один враг на игрока; боссы и хозяева построек не в счёт
        if (!TYPES.contains(type) || !Store.get(key(id, "type"), "").isEmpty() || Foes.isBoss(killer)
                || killer.getMaxHealth() >= 50.0F || day < Store.getInt(key(id, "rest"))) return;
        String name = NAMES[level.getRandom().nextInt(NAMES.length)];
        Store.set(key(id, "type"), type);
        Store.set(key(id, "name"), name);
        Store.set(key(id, "rank"), 1);
        Store.set(key(id, "from"), from);
        msg(p, Component.translatable("§4У тебя появился заклятый враг: %s. Жди его ночью.", Component.translatable(name)));
    }

    private static void mobKilled(Mob mob, ServerPlayer killer) {
        UUID id = owner(mob);
        if (id == null || !(mob.level() instanceof ServerLevel level)) return;
        ServerPlayer p = killer != null ? killer : level.getServer().getPlayerList().getPlayer(id);
        if (p == null || killer == null) {
            Store.remove(key(id, "active")); // погиб сам: вернётся другой ночью
            return;
        }
        int rank = Math.max(1, Store.getInt(key(id, "rank")));
        msg(p, Component.translatable("§6Заклятый враг %s повержен!", Component.translatable(Store.get(key(id, "name"), "Враг"))));
        Progression.addTokens(p, 5 * rank);
        Progression.addPoints(p, 20 * rank);
        Loot.giveOneOf(p, "diamond:3,golden_apple:2", "emerald:16", "netherite_scrap:1", "*diamond_sword:1,emerald:8");
        for (String name : new String[]{"type", "name", "rank", "from", "active", "night"}) Store.remove(key(id, name));
        Store.set(key(id, "rest"), Math.floorDiv(level.getOverworldClockTime(), 24000L) + REST_DAYS);
    }

    private static void tick(MinecraftServer server) {
        if (server.getTickCount() % 100 != 0 || !TacticalConfig.get().content.nemesis) return;
        ServerLevel level = server.overworld();
        if (level == null) return;
        long time = level.getOverworldClockTime();
        long day = Math.floorDiv(time, 24000L), tod = Math.floorMod(time, 24000L);
        boolean night = tod >= 14000L && tod < 22000L;
        for (ServerPlayer p : level.players()) {
            UUID id = p.getUUID();
            String type = Store.get(key(id, "type"), "");
            if (type.isEmpty()) continue;
            String active = Store.get(key(id, "active"), "");
            if (tod < 13000L) { // на рассвете уходит до следующей ночи
                if (active.isEmpty()) continue;
                if (level.getEntity(UUID.fromString(active)) instanceof Mob old) old.discard();
                Store.remove(key(id, "active"));
                continue;
            }
            if (!night || !active.isEmpty() || p.isCreative() || p.isSpectator() || !p.isAlive()
                    || day < Store.getInt(key(id, "from"))
                    || Store.get(key(id, "night"), "").equals(Long.toString(day))) continue;
            spawn(level, p, type, day);
        }
    }

    private static void spawn(ServerLevel level, ServerPlayer p, String type, long day) {
        Mob mob = Nights.spawn(level, type, p.blockPosition(), 20, 30, p.blockPosition());
        if (mob == null) return; // не нашлось места, попробуем позже
        UUID id = p.getUUID();
        int rank = Math.max(1, Store.getInt(key(id, "rank")));
        AttributeInstance health = mob.getAttribute(Attributes.MAX_HEALTH);
        if (health != null) {
            health.setBaseValue(health.getBaseValue() * (1.0 + 0.6 * rank));
            mob.setHealth(mob.getMaxHealth());
        }
        AttributeInstance damage = mob.getAttribute(Attributes.ATTACK_DAMAGE);
        if (damage != null) damage.setBaseValue(damage.getBaseValue() * (1.0 + 0.15 * rank));
        String name = Store.get(key(id, "name"), "Враг");
        mob.setCustomName(Component.translatable(name).append(" " + "★".repeat(rank)).withStyle(net.minecraft.ChatFormatting.DARK_RED));
        mob.setCustomNameVisible(true);
        mob.setTarget(p);
        Store.set(key(id, "active"), mob.getUUID());
        Store.set(key(id, "night"), day);
        msg(p, Component.translatable("§4%s вышел на охоту за тобой.", Component.translatable(name)));
    }

    private static void msg(ServerPlayer p, Component text) {
        p.sendSystemMessage(text);
    }
}
