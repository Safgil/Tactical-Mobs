package dev.tacticalmobs.content;

import net.minecraft.ChatFormatting;
import dev.tacticalmobs.config.TacticalConfig;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;

/** Общая цель сервера на три игровых дня: убийства всех игроков складываются, награда каждому участнику. */
public final class Community {
    private record Goal(String title, String target, int count) {}

    private static final Goal[] GOALS = {
            new Goal("Очистить округу", "any", 300),
            new Goal("Упокоить мертвецов", "minecraft:zombie,minecraft:husk,minecraft:drowned,minecraft:zombie_villager", 150),
            new Goal("Сломить лучников", "minecraft:skeleton,minecraft:stray,minecraft:bogged", 100)};
    private static final int DAYS = 3;
    /** Минимальный вклад для награды. */
    private static final int MIN_SHARE = 10;

    private Community() {}

    public static void register() {
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof Mob mob && source.getEntity() instanceof ServerPlayer p) killed(p, mob);
        });
        ServerTickEvents.END_SERVER_TICK.register(Community::tick);
    }

    /** Номер текущего периода; при смене периода счёт обнуляется. */
    private static long period() {
        long now = Math.floorDiv(Contracts.day(), DAYS);
        if (!Store.get("com.period", "").equals(Long.toString(now))) {
            Store.set("com.period", now);
            Store.remove("com.total");
            Store.remove("com.done");
            for (String k : Store.keys("com.part.")) Store.remove(k);
        }
        return now;
    }

    private static Goal goal() {
        return GOALS[(int) Math.floorMod(period(), (long) GOALS.length)];
    }

    static Object[] info(ServerPlayer p) {
        Goal g = goal();
        return new Object[]{Component.translatable(g.title()).withStyle(ChatFormatting.WHITE),
                Component.translatable("tacticalmobs.com.total", Store.getInt("com.total"), g.count()).withStyle(ChatFormatting.GOLD),
                Component.translatable("tacticalmobs.com.share", Store.getInt("com.part." + p.getUUID()), MIN_SHARE).withStyle(ChatFormatting.GRAY),
                Store.get("com.done", "").isEmpty()
                        ? Component.translatable("tacticalmobs.com.every", DAYS).withStyle(ChatFormatting.GRAY)
                        : Component.translatable("tacticalmobs.com.done").withStyle(ChatFormatting.GREEN)};
    }

    private static void killed(ServerPlayer p, Mob mob) {
        if (!TacticalConfig.get().content.contracts || p.isCreative() || p.isSpectator()) return;
        Goal g = goal();
        if (!Store.get("com.done", "").isEmpty() || !Contracts.matches(g.target(), mob)) return;
        String mine = "com.part." + p.getUUID();
        Store.set(mine, Store.getInt(mine) + 1);
        int total = Store.getInt("com.total") + 1;
        Store.set("com.total", total);
        if (total < g.count()) return;
        Store.set("com.done", 1);
        for (String k : Store.keys("com.part.")) {
            if (Store.getInt(k) < MIN_SHARE) continue;
            String pay = "com.pay." + k.substring("com.part.".length());
            Store.set(pay, Store.getInt(pay) + 1); // не в сети: получит при входе
        }
    }

    private static void tick(MinecraftServer server) {
        if (server.getTickCount() % 40 != 0) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            String pay = "com.pay." + p.getUUID();
            int times = Store.getInt(pay);
            if (times <= 0 || !p.isAlive()) continue;
            Store.remove(pay);
            for (int i = 0; i < times; i++) {
                p.sendSystemMessage(Component.translatable("tacticalmobs.com.complete").withStyle(ChatFormatting.GOLD));
                Progression.addTokens(p, 15);
                Progression.addPoints(p, 40);
                Loot.giveOneOf(p, "diamond:4", "golden_apple:3", "emerald:20", "netherite_scrap:1");
            }
        }
    }
}
