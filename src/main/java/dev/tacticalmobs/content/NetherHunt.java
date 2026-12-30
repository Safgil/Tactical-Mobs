package dev.tacticalmobs.content;

import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.util.Ids;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Нижний мир: время от времени за игроком приходит отряд визер-скелетов с вожаком. */
public final class NetherHunt {
    private static final String LEADER = "tacticalmobs_nether_leader";
    private static final int SQUAD = 4;
    private static final Map<UUID, Long> NEXT = new HashMap<>();

    private NetherHunt() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 200 != 0 || !TacticalConfig.get().content.netherHunt) return;
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (p.isSpectator() || p.isCreative() || !(p.level() instanceof ServerLevel level)
                        || level.dimension() != Level.NETHER) continue;
                long now = level.getGameTime();
                Long next = NEXT.get(p.getUUID());
                if (next == null) {
                    NEXT.put(p.getUUID(), now + 2400); // две минуты на то, чтобы осмотреться
                } else if (now >= next && level.getRandom().nextDouble() < 0.05 * Presets.mobs() && spawn(level, p)) {
                    NEXT.put(p.getUUID(), now + 12000);
                }
            }
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (!(entity instanceof Mob m) || !NightExtras.hasTag(m, LEADER)) return;
            if (!(source.getEntity() instanceof ServerPlayer p) || p.isCreative()) return;
            p.sendSystemMessage(Component.translatable("§6Вожак охотников повержен!"));
            Progression.addTokens(p, 3);
            Loot.giveOneOf(p, "blaze_rod:4", "gold_ingot:12", "netherite_scrap:1");
            Achievements.grant(p, "nether_hunt");
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> NEXT.clear());
    }

    private static boolean spawn(ServerLevel level, ServerPlayer p) {
        if (level.getDifficulty() == Difficulty.PEACEFUL) return false;
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getOptional(Ids.parse("minecraft:wither_skeleton")).orElse(null);
        if (type == null) return false;
        boolean leader = false;
        for (int i = 0; i < SQUAD; i++) {
            BlockPos pos = spot(level, type, p.blockPosition());
            if (pos == null) continue;
            Entity e = type.spawn(level, pos, EntitySpawnReason.EVENT);
            if (!(e instanceof Mob m)) continue;
            m.setTarget(p);
            if (!leader) {
                leader = true;
                Roles.apply(m, Roles.Role.COMMANDER);
                m.addTag(LEADER);
                m.setCustomName(Component.translatable("Вожак охотников"));
            }
        }
        if (leader) p.sendSystemMessage(Component.translatable("§4За вами идёт охота..."));
        return leader;
    }

    /** В Незере карта высот указывает на потолок, поэтому ищем пол рядом с высотой игрока. */
    private static BlockPos spot(ServerLevel level, EntityType<?> type, BlockPos center) {
        RandomSource rnd = level.getRandom();
        for (int i = 0; i < 24; i++) {
            double a = rnd.nextDouble() * Math.PI * 2.0;
            double d = 14.0 + rnd.nextDouble() * 12.0;
            int x = Mth.floor(center.getX() + Math.cos(a) * d);
            int z = Mth.floor(center.getZ() + Math.sin(a) * d);
            if (!level.hasChunkAt(new BlockPos(x, center.getY(), z))) continue;
            for (int dy = 0; dy <= 16; dy++) {
                BlockPos pos = new BlockPos(x, center.getY() + (dy % 2 == 0 ? dy / 2 : -(dy + 1) / 2), z);
                if (SpawnPlacements.isSpawnPositionOk(type, level, pos) && level.getBlockState(pos.above(2)).isAir()) {
                    return pos;
                }
            }
        }
        return null;
    }
}
