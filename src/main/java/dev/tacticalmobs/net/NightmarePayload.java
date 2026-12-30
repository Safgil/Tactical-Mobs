package dev.tacticalmobs.net;

import dev.tacticalmobs.TacticalMobs;
import dev.tacticalmobs.util.Ids;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Сервер -> клиент: идёт ли кошмарная луна (нужно для цвета неба). */
public record NightmarePayload(boolean active) implements CustomPacketPayload {
    public static final Type<NightmarePayload> TYPE = new Type<>(Ids.of(TacticalMobs.MOD_ID, "nightmare"));
    public static final StreamCodec<RegistryFriendlyByteBuf, NightmarePayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.BOOL, NightmarePayload::active, NightmarePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
