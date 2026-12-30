package dev.tacticalmobs.content;

import dev.tacticalmobs.ai.MobBrain;
import dev.tacticalmobs.config.TacticalConfig;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Приманка (снежок), ловушки на нажимных плитах, сигнальные колокола и учёт кроватей. */
public final class Gadgets {
    private static final Map<String, Long> ALARM_COOLDOWN = new HashMap<>();

    private Gadgets() {}

    public static void register() {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (hand != InteractionHand.MAIN_HAND || !(level instanceof ServerLevel sl)
                    || !(player instanceof ServerPlayer sp) || sl != sl.getServer().overworld()) return InteractionResult.PASS;
            BlockPos pos = hit.getBlockPos();
            var block = sl.getBlockState(pos).getBlock();
            if (block instanceof BedBlock) {
                Store.set("bed." + sp.getUUID(), Store.pos(pos));
                return InteractionResult.PASS;
            }
            var c = TacticalConfig.get().content;
            if (!c.traps || !sp.isCrouching() || !sp.getMainHandItem().isEmpty()) return InteractionResult.PASS;
            String id = BuiltInRegistries.BLOCK.getKey(block).getPath();
            String kind = id.equals("bell") ? "alarm" : id.endsWith("_pressure_plate") ? "trap" : null;
            if (kind == null) return InteractionResult.PASS;
            String key = kind + "." + Store.pos(pos);
            if (Store.get(key, null) == null) {
                String own = sp.getUUID().toString();
                long count = Store.keys(kind + ".").stream().filter(k -> own.equals(Store.get(k, ""))).count();
                if (count >= c.maxTrapsPerPlayer) {
                    sp.sendSystemMessage(Component.translatable("Достигнут предел: %s", c.maxTrapsPerPlayer));
                    return InteractionResult.SUCCESS;
                }
                Store.set(key, own);
            }
            sp.sendSystemMessage(kind.equals("alarm") ? Component.translatable("§aСигнализация взведена.") : Component.translatable("§aЛовушка взведена."));
            return InteractionResult.SUCCESS;
        });
        ServerTickEvents.END_SERVER_TICK.register(Gadgets::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> ALARM_COOLDOWN.clear());
    }

    private static void tick(MinecraftServer server) {
        if (server.getTickCount() % 10 != 0 || !TacticalConfig.get().content.traps) return;
        ServerLevel level = server.overworld();
        if (level == null) return;
        for (String key : Store.keys("trap.")) {
            BlockPos pos = Store.parsePos(key.substring(5));
            if (pos == null || !level.hasChunkAt(pos)) continue;
            if (!BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).getPath().endsWith("_pressure_plate")) {
                Store.remove(key);
                continue;
            }
            List<Mob> mobs = level.getEntitiesOfClass(Mob.class, new AABB(pos), m -> m instanceof Enemy && m.isAlive());
            if (mobs.isEmpty()) continue;
            UUID owner = UUID.fromString(Store.get(key, ""));
            ServerPlayer p = server.getPlayerList().getPlayer(owner);
            for (Mob m : mobs) {
                m.hurtServer(level, level.damageSources().magic(), 12.0F);
                m.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 160, 2));
                if (p != null) Contracts.trapHit(p);
            }
            level.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.8F, 1.4F);
            level.destroyBlock(pos, false);
            Store.remove(key);
        }
        for (String key : Store.keys("alarm.")) {
            BlockPos pos = Store.parsePos(key.substring(6));
            if (pos == null || !level.hasChunkAt(pos)) continue;
            if (!BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).getPath().equals("bell")) {
                Store.remove(key);
                continue;
            }
            if (level.getGameTime() < ALARM_COOLDOWN.getOrDefault(key, 0L)) continue;
            List<Mob> mobs = level.getEntitiesOfClass(Mob.class, new AABB(pos).inflate(12.0), m -> m instanceof Enemy && m.isAlive());
            if (mobs.isEmpty()) continue;
            ALARM_COOLDOWN.put(key, level.getGameTime() + 300);
            level.playSound(null, pos, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 3.0F, 1.0F);
            for (Mob m : mobs) m.addEffect(new MobEffectInstance(MobEffects.GLOWING, 200, 0));
            ServerPlayer p = server.getPlayerList().getPlayer(UUID.fromString(Store.get(key, "")));
            if (p != null) p.sendSystemMessage(Component.translatable("§cТревога! Мобы у колокола: %s", mobs.size()));
        }
    }

    /** Из ProjectileMixin: снежок игрока отвлекает мобов на место падения. */
    public static void decoy(ServerLevel level, ServerPlayer owner, Vec3 at) {
        if (!TacticalConfig.get().content.decoy) return;
        int lured = 0;
        for (Mob m : level.getEntitiesOfClass(Mob.class, new AABB(at, at).inflate(20.0), m -> m instanceof Enemy && m.isAlive())) {
            if (Roles.is(m, Roles.Role.BOSS) || Foes.isBoss(m)) continue;
            MobBrain.State st = MobBrain.of(m);
            if (level.getGameTime() >= st.forcedUntil) lured++;
            m.setTarget(null);
            st.forcedPos = at;
            st.forcedAway = false;
            st.forcedUntil = level.getGameTime() + 120;
        }
        level.playSound(null, BlockPos.containing(at), SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 1.0F, 1.6F);
        if (lured > 0) Contracts.lured(owner, lured);
    }
}
