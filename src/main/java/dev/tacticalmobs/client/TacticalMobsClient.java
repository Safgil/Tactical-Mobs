package dev.tacticalmobs.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.tacticalmobs.TacticalMobs;
import dev.tacticalmobs.net.NightmarePayload;
import dev.tacticalmobs.net.NetworkPayloads;
import dev.tacticalmobs.net.NightComboHudPayload;
import dev.tacticalmobs.net.NoisePayload;
import dev.tacticalmobs.net.ThreatPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

public class TacticalMobsClient implements ClientModInitializer {
    public static volatile boolean nightmare;

    @Override
    public void onInitializeClient() {
        NetworkPayloads.register();
        NightComboHudConfig.load();
        NightComboHud.register();
        NoiseHud.register();
        KeyMapping hudKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.tacticalmobs.hud_settings",
                InputConstants.Type.KEYSYM, InputConstants.KEY_H,
                KeyMapping.Category.register(Identifier.fromNamespaceAndPath(TacticalMobs.MOD_ID, "main"))));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (hudKey.consumeClick()) client.gui.setScreen(new HudEditScreen());
        });
        ClientPlayNetworking.registerGlobalReceiver(ThreatPayload.TYPE,
                (payload, context) -> NoiseHud.updateThreat(payload.points()));
        ClientTickEvents.END_CLIENT_TICK.register(client -> NoiseHud.tick());
        ClientPlayNetworking.registerGlobalReceiver(NoisePayload.TYPE,
                (payload, context) -> NoiseHud.update(payload.radius(), payload.listeners()));
        ClientTickEvents.END_CLIENT_TICK.register(client -> NightComboHud.tick());
        ClientPlayNetworking.registerGlobalReceiver(NightmarePayload.TYPE,
                (payload, context) -> nightmare = payload.active());
        ClientPlayNetworking.registerGlobalReceiver(NightComboHudPayload.TYPE, (payload, context) ->
                NightComboHud.update(payload.active(), payload.points(), payload.remainingTicks(),
                        payload.timeoutTicks(), payload.nightType()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            nightmare = false;
            NightComboHud.reset();
            NoiseHud.reset();
        });
    }
}
