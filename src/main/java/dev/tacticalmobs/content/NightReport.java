package dev.tacticalmobs.content;

import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.event.BloodMoon;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.Enemy;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Итоги особой или кровавой ночи: убийства, смерти, нокауты и сломанные мобами блоки. */
public final class NightReport {
    private static final Map<UUID, Integer> KILLS = new HashMap<>();
    private static final Map<UUID, Integer> DEATHS = new HashMap<>();
    private static boolean night;
    private static int blocks;
    static int downs;
    static int revives;

    private NightReport() {}

    static boolean specialNight() {
        return BloodMoon.active() || Nights.active() != Nights.Kind.NONE;
    }

    /** Из BlockRestore: мобы ломают блок. */
    public static void blockBroken() {
        if (night) blocks++;
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 20 != 0) return;
            boolean now = specialNight();
            if (now && !night) reset();
            if (!now && night) send(server);
            night = now;
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (!night) return;
            if (entity instanceof ServerPlayer p) DEATHS.merge(p.getUUID(), 1, Integer::sum);
            else if (entity instanceof Enemy && source.getEntity() instanceof ServerPlayer p) {
                KILLS.merge(p.getUUID(), 1, Integer::sum);
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            night = false;
            reset();
        });
    }

    private static void reset() {
        KILLS.clear();
        DEATHS.clear();
        blocks = 0;
        downs = 0;
        revives = 0;
    }

    private static void send(MinecraftServer server) {
        if (!TacticalConfig.get().content.dawnReport) return;
        say(server, Component.translatable("§6=== Итоги ночи ==="));
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            say(server, Component.translatable("§f%s§7: убито мобов %s, смертей %s", p.getName().getString(), KILLS.getOrDefault(p.getUUID(), 0), DEATHS.getOrDefault(p.getUUID(), 0)));
        }
        say(server, Component.translatable("§7Сломано мобами блоков: %s", blocks));
        if (downs > 0) say(server, Component.translatable("§7Нокаутов: %s, поднято напарниками: %s", downs, revives));
        if (DEATHS.isEmpty()) say(server, Component.translatable("§aНикто не погиб!"));
    }

    private static void say(MinecraftServer server, Component text) {
        server.getPlayerList().broadcastSystemMessage(text, false);
    }
}
