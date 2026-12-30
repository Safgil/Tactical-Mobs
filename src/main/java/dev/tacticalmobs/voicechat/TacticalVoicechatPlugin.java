package dev.tacticalmobs.voicechat;

import dev.tacticalmobs.util.Lang;
import de.maxhenkel.voicechat.api.VoicechatApi;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.PlayerDisconnectedEvent;
import de.maxhenkel.voicechat.api.opus.OpusDecoder;
import dev.tacticalmobs.TacticalMobs;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.noise.NoiseManager;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Плагин Simple Voice Chat (опциональная зависимость).
 * Этот класс загружает только сам Simple Voice Chat через entrypoint "voicechat",
 * поэтому без него мод работает нормально.
 *
 * ВАЖНО: события микрофона приходят из потока голосового сервера, а не из главного
 * потока игры, поэтому всё взаимодействие с миром отправляется через server.execute().
 */
public class TacticalVoicechatPlugin implements VoicechatPlugin {
    private final Map<UUID, OpusDecoder> decoders = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastEmitMs = new ConcurrentHashMap<>();

    @Override
    public String getPluginId() {
        return TacticalMobs.MOD_ID;
    }

    @Override
    public void initialize(VoicechatApi api) {
        TacticalMobs.LOGGER.info(Lang.t("Simple Voice Chat найден: голос игроков будет создавать шум для мобов."));
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(MicrophonePacketEvent.class, this::onMicrophone);
        registration.registerEvent(PlayerDisconnectedEvent.class, e -> {
            OpusDecoder d = decoders.remove(e.getPlayerUuid());
            if (d != null) d.close();
            lastEmitMs.remove(e.getPlayerUuid());
        });
    }

    private void onMicrophone(MicrophonePacketEvent event) {
        var cfg = TacticalConfig.get();
        if (!cfg.features.voiceChat || !cfg.features.soundTracking) return;

        VoicechatConnection connection = event.getSenderConnection();
        if (connection == null || !(connection.getPlayer().getPlayer() instanceof ServerPlayer sp)) return;

        UUID id = sp.getUUID();
        long now = System.currentTimeMillis();
        long minGap = cfg.voice.emitIntervalTicks * 50L;
        Long last = lastEmitMs.get(id);

        byte[] data = event.getPacket().getOpusEncodedData();
        OpusDecoder decoder = decoders.computeIfAbsent(id, k -> event.getVoicechat().createDecoder());
        if (data == null || data.length == 0) {
            synchronized (decoder) { decoder.resetState(); }
            return;
        }

        short[] pcm;
        synchronized (decoder) { pcm = decoder.decode(data); }
        if (last != null && now - last < minGap) return; // декодер вели каждый пакет, но шум создаём не чаще интервала

        double db = loudnessDb(pcm);
        if (db < cfg.voice.thresholdDb) return;

        // радиус растёт линейно между порогом и «максимальной громкостью»
        double t = Math.min(1.0, Math.max(0.0, (db - cfg.voice.thresholdDb) / (cfg.voice.maxDb - cfg.voice.thresholdDb)));
        double radius = cfg.voice.minRadius + t * (cfg.voice.maxRadius - cfg.voice.minRadius);
        if (event.getPacket().isWhispering()) radius *= cfg.voice.whisperMultiplier;

        lastEmitMs.put(id, now);
        final double r = radius;
        MinecraftServer server = TacticalMobs.server();
        if (server == null) return;
        server.execute(() -> {
            if (sp.level() instanceof ServerLevel level) {
                NoiseManager.emit(level, sp.position(), r, sp.getUUID());
            }
        });
    }

    /** Громкость кадра в dBFS (0 = максимум, около -30 = обычная речь). */
    private static double loudnessDb(short[] pcm) {
        if (pcm.length == 0) return -100;
        double sum = 0;
        for (short s : pcm) sum += (double) s * s;
        double rms = Math.sqrt(sum / pcm.length) / 32768.0;
        return 20.0 * Math.log10(Math.max(rms, 1.0E-9));
    }
}
