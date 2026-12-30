package dev.tacticalmobs.net;

import dev.tacticalmobs.TacticalMobs;
import dev.tacticalmobs.util.Ids;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Сервер -> клиент: очки угрозы от 0 до 15; -1 — шкалу не показывать. */
public record ThreatPayload(int points) implements CustomPacketPayload {
    public static final Type<ThreatPayload> TYPE = new Type<>(Ids.of(TacticalMobs.MOD_ID, "threat"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ThreatPayload> CODEC =
            StreamCodec.of((buf, value) -> buf.writeVarInt(value.points() + 1),
                    buf -> new ThreatPayload(buf.readVarInt() - 1));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
