package dev.tacticalmobs.content;

import net.minecraft.server.level.ServerPlayer;

/** Общая пауза для спасений от смерти (тотем стража, броня феникса, абсолютный тотем). Переживает перезапуск. */
final class DeathSaves {
    private static final long PAUSE = 6000L; // 5 минут

    private DeathSaves() {}

    static boolean available(ServerPlayer p) {
        String last = Store.get("save." + p.getUUID(), "");
        return last.isEmpty() || p.level().getGameTime() - Long.parseLong(last) >= PAUSE;
    }

    static void used(ServerPlayer p) {
        Store.set("save." + p.getUUID(), p.level().getGameTime());
    }
}
