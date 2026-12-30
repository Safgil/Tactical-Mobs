package dev.tacticalmobs.net;

import dev.tacticalmobs.TacticalMobs;
import dev.tacticalmobs.util.Ids;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Сервер -> клиент: актуальное состояние ночного комбо для HUD. */
public record NightComboHudPayload(boolean active, int points, int remainingTicks, int timeoutTicks,
                                   int nightType) implements CustomPacketPayload {
    public static final Type<NightComboHudPayload> TYPE =
            new Type<>(Ids.of(TacticalMobs.MOD_ID, "night_combo_hud"));

    public static final StreamCodec<RegistryFriendlyByteBuf, NightComboHudPayload> CODEC =
            StreamCodec.of((buf, value) -> {
                buf.writeBoolean(value.active());
                buf.writeVarInt(value.points());
                buf.writeVarInt(value.remainingTicks());
                buf.writeVarInt(value.timeoutTicks());
                buf.writeVarInt(value.nightType());
            }, buf -> new NightComboHudPayload(
                    buf.readBoolean(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
