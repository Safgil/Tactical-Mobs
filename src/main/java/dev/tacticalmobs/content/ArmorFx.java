package dev.tacticalmobs.content;

import dev.tacticalmobs.config.TacticalConfig;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;

/** Частицы вокруг брони №31–40. Нагрудник даёт эффект, полный комплект делает его гуще. */
public final class ArmorFx {
    private static final String[] SLOTS = {"_helmet", "_chestplate", "_leggings", "_boots"};

    private ArmorFx() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            int t = server.getTickCount();
            if (t % 4 != 0 || !TacticalConfig.get().content.artifacts) return;
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                // невидимого частицы выдавали бы
                if (p.isSpectator() || p.isInvisible() || !(p.level() instanceof ServerLevel level)) continue;
                String chest = Artifacts.id(p.getItemBySlot(EquipmentSlot.CHEST));
                if (!chest.endsWith("_armor_chestplate")) continue;
                String set = chest.substring(0, chest.length() - "_chestplate".length());
                draw(p, level, set, full(p, set), t);
            }
        });
    }

    private static boolean full(ServerPlayer p, String set) {
        EquipmentSlot[] worn = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (int i = 0; i < worn.length; i++) {
            if (!Artifacts.id(p.getItemBySlot(worn[i])).equals(set + SLOTS[i])) return false;
        }
        return true;
    }

    private static void draw(ServerPlayer p, ServerLevel level, String set, boolean full, int t) {
        int n = full ? 3 : 1;
        switch (set) {
            case "dragon_armor" -> {
                back(p, level, ParticleTypes.SMALL_FLAME, n);
                if (full) back(p, level, ParticleTypes.SMOKE, 1);
            }
            case "ice_armor" -> around(p, level, ParticleTypes.SNOWFLAKE, n, 0.6, 1.2);
            case "berserker_armor" -> {
                if (p.getHealth() < p.getMaxHealth() * 0.5F) around(p, level, ParticleTypes.CRIMSON_SPORE, n * 4, 0.4, 1.4);
            }
            case "shadow_armor" -> around(p, level, ParticleTypes.SMOKE, n * 2, 0.35, 0.15);
            case "guardian_armor" -> orbit(p, level, ParticleTypes.ELECTRIC_SPARK, full ? 3 : 1, t, 1.0);
            case "hunter_armor" -> {
                if (t % 12 == 0) around(p, level, ParticleTypes.HAPPY_VILLAGER, n, 0.45, 0.3);
            }
            case "mage_armor" -> orbit(p, level, ParticleTypes.ENCHANT, full ? 4 : 2, t, 1.5);
            case "void_armor" -> around(p, level, ParticleTypes.REVERSE_PORTAL, n * 2, 0.4, 1.0);
            case "explorer_armor" -> {
                if (t % 8 == 0) around(p, level, ParticleTypes.END_ROD, full ? 2 : 1, 0.6, 1.6);
            }
            case "phoenix_armor" -> {
                back(p, level, ParticleTypes.FLAME, n);
                if (full) around(p, level, ParticleTypes.SMALL_FLAME, 2, 0.4, 0.1);
            }
            default -> { }
        }
    }

    /** Облачко вокруг тела на заданной высоте от ног. */
    private static void around(ServerPlayer p, ServerLevel level, SimpleParticleType type, int n, double spread, double y) {
        level.sendParticles(type, p.getX(), p.getY() + y, p.getZ(), n, spread, 0.25, spread, 0.01);
    }

    /** За спиной, слева и справа у лопаток: из первого лица не мешают. */
    private static void back(ServerPlayer p, ServerLevel level, SimpleParticleType type, int n) {
        double yaw = Math.toRadians(p.getYRot());
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);
        for (int side = -1; side <= 1; side += 2) {
            level.sendParticles(type, p.getX() - fx * 0.45 + fz * 0.55 * side, p.getY() + 1.25,
                    p.getZ() - fz * 0.45 - fx * 0.55 * side, n, 0.12, 0.2, 0.12, 0.005);
        }
    }

    /** Точки, кружащие вокруг игрока. */
    private static void orbit(ServerPlayer p, ServerLevel level, SimpleParticleType type, int points, int t, double y) {
        for (int i = 0; i < points; i++) {
            double a = t * 0.12 + i * Math.PI * 2 / points;
            level.sendParticles(type, p.getX() + Math.cos(a) * 0.85, p.getY() + y, p.getZ() + Math.sin(a) * 0.85,
                    1, 0.0, 0.0, 0.0, 0.0);
        }
    }
}
