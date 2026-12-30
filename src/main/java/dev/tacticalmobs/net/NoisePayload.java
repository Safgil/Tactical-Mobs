package dev.tacticalmobs.net;

import dev.tacticalmobs.TacticalMobs;
import dev.tacticalmobs.util.Ids;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Сервер -> клиент: на сколько блоков сейчас слышно игрока и сколько врагов в этой зоне. */
public record NoisePayload(int radius, int listeners) implements CustomPacketPayload {
    public static final Type<NoisePayload> TYPE = new Type<>(Ids.of(TacticalMobs.MOD_ID, "noise"));

    public static final StreamCodec<RegistryFriendlyByteBuf, NoisePayload> CODEC =
            StreamCodec.of((buf, value) -> {
                buf.writeVarInt(value.radius());
                buf.writeVarInt(value.listeners());
            }, buf -> new NoisePayload(buf.readVarInt(), buf.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
