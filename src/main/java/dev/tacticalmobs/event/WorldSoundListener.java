package dev.tacticalmobs.event;

import dev.tacticalmobs.TacticalMobs;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.noise.NoiseManager;
import dev.tacticalmobs.util.MobUtil;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.WeakHashMap;

/** Превращает действия игрока (блоки, двери, сундуки, шаги, падение, выстрелы) в источники шума. */
public final class WorldSoundListener {
    private static final Map<ServerPlayer, Vec3> LAST_POS = new WeakHashMap<>();
    private static final Map<ServerPlayer, Double> LAST_FALL = new WeakHashMap<>();

    private WorldSoundListener() {}

    /** Приседание уменьшает радиус слышимости. */
    private static double scale(Player p, double radius) {
        return p.isCrouching() ? radius * TacticalConfig.get().sound.sneakMultiplier : radius;
    }

    public static void register() {
        // Разрушение блока
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, be) -> {
            if (level instanceof ServerLevel sl) {
                NoiseManager.emit(sl, Vec3.atCenterOf(pos), scale(player, TacticalConfig.get().sound.blockBreakRadius), player.getUUID());
            }
        });

        // Установка блоков, двери, сундуки
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (!(level instanceof ServerLevel sl)) return InteractionResult.PASS;
            var s = TacticalConfig.get().sound;
            BlockPos pos = hit.getBlockPos();
            BlockState st = level.getBlockState(pos);
            Block b = st.getBlock();

            if (b instanceof DoorBlock || b instanceof TrapDoorBlock || b instanceof FenceGateBlock) {
                NoiseManager.emit(sl, Vec3.atCenterOf(pos), scale(player, s.doorUseRadius), player.getUUID());
            } else if (b instanceof ChestBlock || b instanceof BarrelBlock
                    || b instanceof EnderChestBlock || b instanceof ShulkerBoxBlock) {
                NoiseManager.emit(sl, Vec3.atCenterOf(pos), scale(player, s.containerOpenRadius), player.getUUID());
            } else if (player.getItemInHand(hand).getItem() instanceof BlockItem) {
                NoiseManager.emit(sl, Vec3.atCenterOf(pos.relative(hit.getDirection())),
                        scale(player, s.blockPlaceRadius), player.getUUID());
            }
            return InteractionResult.PASS;
        });

        // Выстрелы игрока: стрела или трезубец
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (!(entity instanceof Projectile proj) || !(proj.getOwner() instanceof ServerPlayer sp)) return;
            if (MobUtil.isType(proj, "minecraft:arrow", "minecraft:spectral_arrow", "minecraft:trident")) {
                NoiseManager.emit(level, sp.position(), scale(sp, TacticalConfig.get().sound.shotRadius), sp.getUUID());
            }
        });

        // Шаги, бег и падение
        ServerTickEvents.END_SERVER_TICK.register(WorldSoundListener::tickPlayers);
    }

    private static void tickPlayers(MinecraftServer server) {
        var s = TacticalConfig.get().sound;
        boolean sample = server.getTickCount() % 10 == 0;

        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (!(p.level() instanceof ServerLevel level)) continue;

            // Падение: на тике приземления смотрим, какой была дистанция падения в прошлый тик
            double prevFall = LAST_FALL.getOrDefault(p, 0.0);
            if (prevFall > 3.0 && p.onGround()) {
                NoiseManager.emit(level, p.position(), scale(p, s.fallBaseRadius + prevFall * s.fallRadiusPerBlock)
                        * dev.tacticalmobs.content.GearPerks.noiseFactor(p), p.getUUID());
            }
            LAST_FALL.put(p, (double) p.fallDistance);

            if (!sample) continue;
            Vec3 prev = LAST_POS.put(p, p.position());
            if (prev == null) continue;
            double speedPerTick = Math.sqrt(p.distanceToSqr(prev)) / 10.0;
            if (speedPerTick < 0.04) continue; // стоит на месте

            // наблюдателя слышно не громче идущего пешком
            double radius = p.isSprinting() && !p.isSpectator() ? s.sprintRadius : s.walkRadius;
            NoiseManager.emit(level, p.position(), scale(p, radius) * dev.tacticalmobs.content.GearPerks.noiseFactor(p), p.getUUID());
        }
    }
}
