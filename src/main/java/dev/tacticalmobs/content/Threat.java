package dev.tacticalmobs.content;

import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.event.BloodMoon;
import dev.tacticalmobs.net.ThreatPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Шкала угрозы: чем лучше броня, богаче запасы и старше мир, тем сильнее охотничий отряд ночью.
 * Разрушенные лагеря мобов временно снижают угрозу.
 */
final class Threat {
    private static final int MAX_LEVEL = 5;
    private static final int RELIEF_DAYS = 5;
    /** Живые отряды этой ночи; после перезапуска сервера награды за них нет. */
    private static final Map<UUID, Squad> SQUADS = new HashMap<>();

    private record Squad(List<Mob> mobs, int level, int[] kills) {}

    private record Score(int armor, int wealth, int days, int relief) {
        int level() {
            return Math.max(0, Math.min(MAX_LEVEL, (armor + wealth + days - relief) / 3));
        }
    }

    private Threat() {}

    static void register() {
        ServerTickEvents.END_SERVER_TICK.register(Threat::tick);
        // в зачёт идут только мобы, убитые самим игроком, а не турелями и стражами
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof Mob mob && source.getEntity() instanceof ServerPlayer p) {
                Squad squad = SQUADS.get(p.getUUID());
                if (squad != null && squad.mobs().contains(mob)) squad.kills()[0]++;
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> SQUADS.clear());
    }

    private static long day(ServerLevel level) {
        return Math.floorDiv(level.getOverworldClockTime(), 24000L);
    }

    private static Score score(ServerPlayer p, ServerLevel level) {
        int armor = Math.min(5, p.getArmorValue() / 4);
        double value = value(p.getInventory()) + value(p.getEnderChestInventory()) + BaseStorage.chestValue(p);
        int wealth = (int) Math.min(6, value / 12);
        int days = (int) Math.min(4, day(level) / 8);
        return new Score(armor, wealth, days, relief(p, level));
    }

    private static double value(Container inv) {
        double sum = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.isEmpty()) continue;
            if (!Artifacts.id(stack).isEmpty()) sum += 2;
            sum += stack.getCount() * price(stack);
        }
        return sum;
    }

    private static double price(ItemStack s) {
        if (s.getItem() == Loot.item("minecraft:diamond")) return 1;
        if (s.getItem() == Loot.item("minecraft:diamond_block")) return 9;
        if (s.getItem() == Loot.item("minecraft:netherite_scrap")) return 1;
        if (s.getItem() == Loot.item("minecraft:netherite_ingot")) return 4;
        if (s.getItem() == Loot.item("minecraft:netherite_block")) return 36;
        if (s.getItem() == Loot.item("minecraft:emerald")) return 0.25;
        if (s.getItem() == Loot.item("minecraft:emerald_block")) return 2;
        if (s.getItem() == Loot.item("minecraft:gold_block")) return 1;
        return 0;
    }

    /** Хранится как "очки,последний день действия". */
    private static int relief(ServerPlayer p, ServerLevel level) {
        String[] parts = Store.get("relief." + p.getUUID(), "").split(",");
        if (parts.length != 2) return 0;
        try {
            return day(level) <= Long.parseLong(parts[1]) ? Integer.parseInt(parts[0]) : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Лагерь разрушен: всем, кто был рядом, угроза снижается на несколько дней. */
    static void campDestroyed(ServerLevel level, BlockPos at, int size) {
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || p.blockPosition().distSqr(at) > 96 * 96) continue;
            int points = Math.min(9, relief(p, level) + 1 + size);
            Store.set("relief." + p.getUUID(), points + "," + (day(level) + RELIEF_DAYS));
            p.sendSystemMessage(Component.translatable("§aУгроза снижена на %s дней. §7/threat", RELIEF_DAYS));
        }
    }

    /** Команда /threat. */
    static void show(ServerPlayer p) {
        ServerLevel level = p.level().getServer().overworld();
        Score s = score(p, level);
        int lvl = s.level();
        p.sendSystemMessage(Component.translatable("§6Угроза: %s из %s §c%s§8%s", lvl, MAX_LEVEL, "■".repeat(lvl), "■".repeat(MAX_LEVEL - lvl)));
        p.sendSystemMessage(Component.translatable("§7Броня +%s, богатство +%s, прожитые дни +%s, разорённые лагеря -%s", s.armor(), s.wealth(), s.days(), s.relief()));
        BlockPos base = BaseStorage.center(p, level);
        p.sendSystemMessage(base == null ? Component.translatable("§7База пока не определена.") : Component.translatable("§7База: %s %s %s (сундуки и бочки в 25 блоках входят в богатство)", base.getX(), base.getY(), base.getZ()));
        p.sendSystemMessage(lvl < 2 ? Component.translatable("§7Охотничьи отряды пока не приходят (нужна угроза 2).") : Component.translatable("§7Ночью может прийти отряд из %s мобов. Сам перебей половину и получи награду.", (lvl + 1)));
    }

    private static void tick(MinecraftServer server) {
        if (server.getTickCount() % 20 != 0) return;
        var c = TacticalConfig.get().content;
        ServerLevel level = server.overworld();
        if (server.getTickCount() % 40 == 0) sync(level, c.threat);
        if (!c.threat) return;
        long day = day(level), tod = Math.floorMod(level.getOverworldClockTime(), 24000L);
        if (tod < 13000 || tod >= 23000) {
            SQUADS.clear(); // на рассвете мобы горят, это не победа
            return;
        }
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || p.isCreative() || !p.isAlive()) continue;
            Squad squad = SQUADS.get(p.getUUID());
            if (squad != null) {
                reward(p, squad);
                continue;
            }
            if (tod < 15000 || tod > 19000 || day < c.graceDays || BloodMoon.isBloodDay(level, day)) continue;
            if (Nights.raided(p, day)) continue;
            if (Store.get("threat.day." + p.getUUID(), "").equals(Long.toString(day))) continue;
            if (level.getRandom().nextInt(60) != 0) continue; // приходит не по расписанию
            hunt(level, p, day);
        }
    }

    /** Обновляет базы игроков и шкалу на экране. */
    private static void sync(ServerLevel level, boolean enabled) {
        boolean slow = level.getServer().getTickCount() % 200 == 0;
        for (ServerPlayer p : level.getServer().getPlayerList().getPlayers()) {
            boolean playing = !p.isSpectator() && !p.isCreative();
            if (enabled && slow && playing && p.level() == level) {
                BaseStorage.visit(p);
                BaseStorage.scan(p, level, Threat::value);
            }
            if (!ServerPlayNetworking.canSend(p, ThreatPayload.TYPE)) continue;
            int points = -1;
            if (enabled && playing) {
                Score s = score(p, level);
                points = Math.max(0, Math.min(MAX_LEVEL * 3, s.armor() + s.wealth() + s.days() - s.relief()));
            }
            ServerPlayNetworking.send(p, new ThreatPayload(points));
        }
    }

    private static void hunt(ServerLevel level, ServerPlayer p, long day) {
        int lvl = score(p, level).level();
        if (lvl < 2) return;
        String[] ids = lvl == 2 ? new String[]{"minecraft:zombie", "minecraft:skeleton"}
                : lvl == 3 ? new String[]{"minecraft:zombie", "minecraft:skeleton", "minecraft:spider"}
                : lvl == 4 ? new String[]{"minecraft:zombie", "minecraft:skeleton", "minecraft:spider", "minecraft:creeper"}
                : new String[]{"minecraft:zombie", "minecraft:skeleton", "minecraft:creeper", "minecraft:witch"};
        List<Mob> mobs = Nights.wave(level, p, p.blockPosition(), lvl + 1, ids);
        if (mobs.isEmpty()) return; // не нашлось места: попробуем позже
        Store.set("threat.day." + p.getUUID(), day);
        Nights.markRaided(p, day);
        for (Mob m : mobs) {
            if (lvl >= 4) m.addEffect(new MobEffectInstance(MobEffects.SPEED, 20 * 60 * 8, 0));
            if (lvl >= 5) m.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 20 * 60 * 8, 0));
            m.setTarget(p);
        }
        SQUADS.put(p.getUUID(), new Squad(mobs, lvl, new int[1]));
        p.sendSystemMessage(Component.translatable("§cЗа тобой пришёл охотничий отряд (угроза %s).", lvl));
    }

    /** Награда один раз: когда перебита хотя бы половина отряда. */
    private static void reward(ServerPlayer p, Squad squad) {
        if (squad.mobs().isEmpty()) return;
        if (squad.kills()[0] * 2 < squad.mobs().size()) return;
        SQUADS.put(p.getUUID(), new Squad(List.of(), squad.level(), new int[1]));
        p.sendSystemMessage(Component.translatable("§aОхотничий отряд разбит!"));
        Progression.addTokens(p, squad.level() - 1);
        if (squad.level() >= 4) Loot.give(p, "minecraft:diamond", squad.level() - 3);
    }
}
