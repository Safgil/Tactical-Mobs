package dev.tacticalmobs.content;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Учёт присутствия на ночи: награду получает тот, кто провёл в Верхнем мире не меньше половины
 * события. Хранится в данных мира, поэтому переживает перезапуск сервера и перезаход.
 */
public final class NightPresence {
    private NightPresence() {}

    private static String startKey(String id) {
        return "presence." + id + ".start";
    }

    /** Вызывать раз в секунду, пока идёт событие. */
    public static void tick(String id, ServerLevel level, long day, long tod) {
        String[] start = Store.get(startKey(id), "").split("/");
        if (start.length != 2 || !start[0].equals(Long.toString(day))) Store.set(startKey(id), day + "/" + tod);
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator()) continue;
            String key = "presence." + id + "." + p.getUUID();
            Store.set(key, day + "/" + (seconds(key, Long.toString(day)) + 1));
        }
    }

    public static boolean enough(String id, ServerPlayer p) {
        String[] start = Store.get(startKey(id), "").split("/");
        if (start.length != 2) return false;
        long duration = (23000L - Long.parseLong(start[1])) / 20L;
        return seconds("presence." + id + "." + p.getUUID(), start[0]) >= Math.max(1L, duration / 2L);
    }

    public static void clear(String id) {
        for (String key : Store.keys("presence." + id + ".")) Store.remove(key);
    }

    private static int seconds(String key, String day) {
        String[] a = Store.get(key, "").split("/");
        return a.length == 2 && a[0].equals(day) ? Integer.parseInt(a[1]) : 0;
    }
}
