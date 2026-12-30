package dev.tacticalmobs.net;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;

/** Регистрирует все сервер->клиент payload-типы до запуска клиентских receiver-ов. */
public final class NetworkPayloads {
    private static boolean registered;

    private NetworkPayloads() {}

    public static synchronized void register() {
        if (registered) return;
        PayloadTypeRegistry.clientboundPlay().register(NightmarePayload.TYPE, NightmarePayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(NightComboHudPayload.TYPE, NightComboHudPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(NoisePayload.TYPE, NoisePayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(ThreatPayload.TYPE, ThreatPayload.CODEC);
        registered = true;
    }
}
