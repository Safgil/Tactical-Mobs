package dev.tacticalmobs.content;

import dev.tacticalmobs.config.TacticalConfig;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;

/** Бонусы за несколько уникальных вещей из одного комплекта. */
public final class ItemSets {
    private ItemSets() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 20 != 0 || !TacticalConfig.get().content.artifacts) return;
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                // Страж: шлем и кираса
                if (wears(p, EquipmentSlot.HEAD, "guard_helm") && wears(p, EquipmentSlot.CHEST, "guard_cuirass")) {
                    p.addEffect(new MobEffectInstance(MobEffects.HEALTH_BOOST, 300, 1, true, false));
                }
                // Ночной охотник: шлем, поножи и сапоги
                if (wears(p, EquipmentSlot.HEAD, "night_helmet") && wears(p, EquipmentSlot.LEGS, "runner_leggings")
                        && wears(p, EquipmentSlot.FEET, "wind_boots")) {
                    p.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 300, 0, true, false));
                }
            }
        });
    }

    private static boolean wears(ServerPlayer p, EquipmentSlot slot, String id) {
        return Artifacts.id(p.getItemBySlot(slot)).equals(id);
    }
}
