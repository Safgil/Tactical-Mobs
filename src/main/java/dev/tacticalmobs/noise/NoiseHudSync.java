package dev.tacticalmobs.noise;

import dev.tacticalmobs.net.NoisePayload;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Отправляет игрокам данные для шкалы шума. */
public final class NoiseHudSync {
    /** Кому в прошлый раз отправили ненулевой шум: им нужно один раз прислать ноль. */
    private static final Set<UUID> LOUD = new HashSet<>();

    private NoiseHudSync() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 5 != 0) return;
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (!(p.level() instanceof ServerLevel level)) continue;
                if (!ServerPlayNetworking.canSend(p, NoisePayload.TYPE)) continue;
                double r = p.isCreative() || p.isSpectator() ? 0 : NoiseManager.heardRadius(level, p.getUUID());
                if (r <= 0 && !LOUD.remove(p.getUUID())) continue;
                int listeners = 0;
                if (r > 0) {
                    LOUD.add(p.getUUID());
                    listeners = level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(r),
                            m -> m instanceof Enemy && m.isAlive() && m.distanceToSqr(p) <= r * r).size();
                }
                ServerPlayNetworking.send(p, new NoisePayload((int) Math.round(r), listeners));
            }
        });
    }
}
