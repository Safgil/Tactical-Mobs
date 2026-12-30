package dev.tacticalmobs.content;

import dev.tacticalmobs.ai.MobBrain;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.event.BloodMoon;
import dev.tacticalmobs.util.Griefing;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Сердце базы: отмеченный магнетит, который мобы атакуют в особые и кровавые ночи. */
public final class Heart {
    private static final int MAX_HP = 200;
    private static final int NEED_ATTACKERS = 8;

    private static final class Siege {
        final Set<UUID> attackers = new HashSet<>();
        ServerBossEvent bar;
        int hp = MAX_HP;
    }

    private static final Map<String, Siege> SIEGES = new HashMap<>();

    private Heart() {}

    public static void register() {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (hand != InteractionHand.MAIN_HAND || !(level instanceof ServerLevel sl) || !(player instanceof ServerPlayer sp)
                    || sl != sl.getServer().overworld() || !TacticalConfig.get().content.heart
                    || !sp.isCrouching() || !sp.getMainHandItem().isEmpty()) return InteractionResult.PASS;
            BlockPos pos = hit.getBlockPos();
            if (!isLodestone(sl, pos)) return InteractionResult.PASS;
            String own = "heart." + sp.getUUID();
            String at = Store.pos(pos);
            for (String key : Store.keys("heart.")) {
                if (!key.equals(own) && Store.get(key, "").equals(at)) {
                    sp.sendSystemMessage(Component.translatable("Это сердце другого игрока."));
                    return InteractionResult.SUCCESS;
                }
            }
            if (SIEGES.containsKey(own.substring(6))) {
                sp.sendSystemMessage(Component.translatable("Во время осады сердце не переносят."));
                return InteractionResult.SUCCESS;
            }
            Store.set(own, at);
            sp.sendSystemMessage(Component.translatable("§dСердце базы заложено. Выдержи осаду в особую ночь и получи награду."));
            return InteractionResult.SUCCESS;
        });
        ServerTickEvents.END_SERVER_TICK.register(Heart::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            SIEGES.values().forEach(Heart::hide);
            SIEGES.clear();
        });
    }

    /** Ремонтный набор: только во время осады и только если сердце повреждено. */
    static boolean repair(ServerPlayer p, int amount) {
        Siege s = SIEGES.get(p.getUUID().toString());
        if (s == null || s.hp >= maxHp()) return false;
        s.hp = Math.min(maxHp(), s.hp + amount);
        Store.set("hearthp." + p.getUUID(), s.hp);
        s.bar.setProgress((float) s.hp / maxHp());
        return true;
    }

    /** После проигранных осад сердце слабее. */
    private static int maxHp() {
        return MAX_HP - 40 * Campaign.curse();
    }

    /** Заложенное сердце: мобы и взрывы его не трогают, урон идёт только через полоску здоровья. */
    public static boolean isHeart(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel sl) || sl != sl.getServer().overworld()
                || !TacticalConfig.get().content.heart || !isLodestone(sl, pos)) return false;
        String at = Store.pos(pos);
        for (String key : Store.keys("heart.")) if (Store.get(key, "").equals(at)) return true;
        return false;
    }

    private static boolean isLodestone(ServerLevel level, BlockPos pos) {
        return BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).getPath().equals("lodestone");
    }

    private static void hide(Siege s) {
        if (s.bar != null) s.bar.removeAllPlayers();
    }

    private static void tick(MinecraftServer server) {
        if (server.getTickCount() % 20 != 0 || !TacticalConfig.get().content.heart) return;
        ServerLevel level = server.overworld();
        if (level == null) return;
        long tod = Math.floorMod(level.getOverworldClockTime(), 24000L);
        Nights.Kind kind = Nights.active();
        long day = Math.floorDiv(level.getOverworldClockTime(), 24000L);
        boolean night = tod >= 13000 && tod < 23000 && (BloodMoon.active() || Campaign.siegeNight(day)
                || kind != Nights.Kind.NONE && kind != Nights.Kind.GOLD && kind != Nights.Kind.METEORS);
        for (String key : Store.keys("heart.")) {
            String owner = key.substring(6);
            BlockPos pos = Store.parsePos(Store.get(key, ""));
            if (pos == null || !level.hasChunkAt(pos)) continue;
            ServerPlayer p = server.getPlayerList().getPlayer(UUID.fromString(owner));
            if (!isLodestone(level, pos)) {
                lost(owner, p);
            } else if (night) {
                siege(level, owner, pos, p);
            } else {
                finish(owner, p, tod >= 23000 || tod < 1000);
            }
        }
    }

    private static void siege(ServerLevel level, String owner, BlockPos pos, ServerPlayer p) {
        Siege s = SIEGES.computeIfAbsent(owner, k -> {
            Siege fresh = new Siege();
            int saved = Store.getInt("hearthp." + k); // после перезапуска здоровье не восстанавливается
            fresh.hp = saved > 0 ? Math.min(saved, maxHp()) : maxHp();
            fresh.bar = new ServerBossEvent(UUID.randomUUID(), Component.translatable("Сердце базы"),
                    BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
            return fresh;
        });
        Vec3 center = Vec3.atCenterOf(pos);
        long now = level.getGameTime();
        int damage = 0;
        for (Mob m : level.getEntitiesOfClass(Mob.class, new AABB(pos).inflate(40.0),
                m -> m instanceof Enemy && m.isAlive())) {
            double d = m.distanceToSqr(center);
            if (d <= 64.0) s.attackers.add(m.getUUID());
            if (d <= 6.25) {
                damage++;
                continue;
            }
            // половина мобов идёт на сердце, остальные охотятся на игрока
            if ((m.getUUID().getLeastSignificantBits() & 1L) != 0L || Roles.is(m, Roles.Role.BOSS) || Foes.isBoss(m)) continue;
            if (m.getTarget() != null && m.distanceToSqr(m.getTarget()) < 144.0) continue;
            MobBrain.State st = MobBrain.of(m);
            if (now < st.forcedUntil && !center.equals(st.forcedPos)) continue; // приманка и паника важнее
            st.forcedPos = center;
            st.forcedAway = false;
            st.forcedUntil = now + 30;
        }
        s.hp -= Math.min(damage, 8);
        Store.set("hearthp." + owner, Math.max(s.hp, 0));
        s.bar.setProgress(Mth.clamp((float) s.hp / maxHp(), 0.0F, 1.0F));
        if (p != null && !s.bar.getPlayers().contains(p)) s.bar.addPlayer(p);
        if (s.hp <= 0) {
            if (Griefing.allowed(level)) level.destroyBlock(pos, false);
            lost(owner, p);
        }
    }

    private static void lost(String owner, ServerPlayer p) {
        if (p != null) p.sendSystemMessage(Component.translatable("§cСердце базы разрушено."));
        Campaign.heartLost();
        Store.remove("heart." + owner);
        Store.remove("hearthp." + owner);
        Siege s = SIEGES.remove(owner);
        if (s != null) hide(s);
    }

    private static void finish(String owner, ServerPlayer p, boolean dawn) {
        Siege s = SIEGES.remove(owner);
        Store.remove("hearthp." + owner);
        if (s == null) return;
        hide(s);
        if (!dawn || p == null) return;
        if (s.attackers.size() < NEED_ATTACKERS) {
            p.sendSystemMessage(Component.translatable("§7Сердце цело, но осады почти не было: награды нет."));
            return;
        }
        p.sendSystemMessage(Component.translatable("§6Сердце базы выстояло!"));
        Progression.addTokens(p, 5);
        Achievements.grant(p, "heart");
        Loot.giveOneOf(p, "diamond:3,iron_ingot:12", "emerald:12,golden_apple:2", "*diamond_pickaxe:1", "netherite_scrap:1");
    }
}
