package dev.tacticalmobs.content;

import dev.tacticalmobs.config.TacticalConfig;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Items;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Кооп: в особую ночь игрок падает вместо смерти, напарник поднимает его, присев рядом. */
public final class Revive {
    private static final int HOLD_SECONDS = 4;

    private static final class Down {
        final long until;
        int progress;

        Down(long until) {
            this.until = until;
        }
    }

    private static final Map<UUID, Down> DOWNED = new HashMap<>();
    private static final Map<UUID, Integer> USED = new HashMap<>();

    private Revive() {}

    /** Регистрировать после Artifacts (тотем стража важнее) и до GuideBook (книга убирается только при смерти). */
    public static void register() {
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) ->
                !(entity instanceof ServerPlayer p && knockDown(p, source)));
        ServerTickEvents.END_SERVER_TICK.register(Revive::tick);
        // нокаут переживает перезапуск; Store.register() вызывается раньше, данные уже прочитаны
        ServerLifecycleEvents.SERVER_STARTED.register(s -> restore());
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            DOWNED.clear();
            USED.clear();
        });
    }

    private static final String KEY = "down.";

    private static void restore() {
        for (String key : Store.keys(KEY)) {
            try {
                DOWNED.put(UUID.fromString(key.substring(KEY.length())), new Down(Long.parseLong(Store.get(key, "0"))));
            } catch (IllegalArgumentException e) {
                Store.remove(key); // запись испорчена
            }
        }
    }

    /** Снимает игрока с учёта лежачих. false, если он не лежал. */
    private static boolean forget(UUID id) {
        Store.remove(KEY + id);
        return DOWNED.remove(id) != null;
    }

    /** true, если смерть заменена нокаутом. */
    private static boolean knockDown(ServerPlayer p, DamageSource source) {
        var c = TacticalConfig.get().content;
        if (forget(p.getUUID())) return false; // добили лежачего
        if (!c.revive || !NightReport.specialNight() || p.isCreative() || p.isSpectator()) return false;
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        // обычный тотем бессмертия срабатывает сам
        if (p.getMainHandItem().is(Items.TOTEM_OF_UNDYING) || p.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) return false;
        if (USED.getOrDefault(p.getUUID(), 0) >= c.revivesPerNight || !hasPartner(p)) return false;

        int seconds = Math.max(5, c.reviveSeconds);
        long until = p.level().getGameTime() + seconds * 20L;
        DOWNED.put(p.getUUID(), new Down(until));
        Store.set(KEY + p.getUUID(), until);
        USED.merge(p.getUUID(), 1, Integer::sum);
        NightReport.downs++;
        p.setHealth(6.0F);
        p.clearFire();
        int ticks = effectTicks();
        p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, ticks, 4));
        p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ticks, 6));
        p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, ticks, 4));
        p.addEffect(new MobEffectInstance(MobEffects.MINING_FATIGUE, ticks, 4));
        p.addEffect(new MobEffectInstance(MobEffects.GLOWING, ticks, 0));
        broadcast(p, Component.translatable("§c%s без сил! Присядьте рядом на %s секунды, есть %s секунд.", p.getName().getString(), HOLD_SECONDS, seconds));
        return true;
    }

    private static boolean standing(ServerPlayer other, ServerPlayer p) {
        return other != p && other.level() == p.level() && other.isAlive() && !other.isCreative()
                && !other.isSpectator() && !DOWNED.containsKey(other.getUUID());
    }

    private static boolean hasPartner(ServerPlayer p) {
        if (!(p.level() instanceof ServerLevel level)) return false;
        for (ServerPlayer other : level.players()) {
            if (standing(other, p) && other.distanceToSqr(p) <= 4096.0) return true;
        }
        return false;
    }

    private static void tick(MinecraftServer server) {
        if (server.getTickCount() % 20 != 0) return;
        boolean night = NightReport.specialNight();
        if (!night) USED.clear();
        if (DOWNED.isEmpty()) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Down down = DOWNED.get(p.getUUID());
            if (down == null) continue;
            // после входа даём миру определить, идёт ли ещё особая ночь
            if (p.tickCount < 100) continue;
            if (!p.isAlive()) {
                forget(p.getUUID());
                continue;
            }
            if (!night) { // рассвет поднимает всех
                raise(p);
                continue;
            }
            ServerPlayer helper = null;
            for (ServerPlayer other : server.getPlayerList().getPlayers()) {
                if (standing(other, p) && other.isCrouching() && other.distanceToSqr(p) <= 6.25) helper = other;
            }
            if (helper != null) {
                if (++down.progress >= HOLD_SECONDS) {
                    raise(p);
                    NightReport.revives++;
                    Achievements.grant(helper, "revive");
                }
                continue;
            }
            down.progress = 0;
            long left = (down.until - p.level().getGameTime()) / 20L;
            if (left <= 0 || !hasPartner(p)) finish(p);
            else if (left % 5 == 0) p.sendSystemMessage(Component.translatable("§cОсталось секунд: %s", left));
        }
    }

    private static void raise(ServerPlayer p) {
        forget(p.getUUID());
        clearEffects(p);
        p.setHealth(8.0F);
        p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 1));
        broadcast(p, Component.translatable("§a%s снова на ногах.", p.getName().getString()));
    }

    private static void finish(ServerPlayer p) {
        forget(p.getUUID());
        clearEffects(p);
        if (p.level() instanceof ServerLevel level) {
            p.hurtServer(level, level.damageSources().genericKill(), Float.MAX_VALUE);
        }
    }

    private static int effectTicks() {
        return (Math.max(5, TacticalConfig.get().content.reviveSeconds) + 2) * 20;
    }

    /** Снимает только эффекты нокаута: от маяка, зелий и т.п. остаются. */
    private static void clearEffects(ServerPlayer p) {
        removeOwn(p, MobEffects.RESISTANCE, 4);
        removeOwn(p, MobEffects.SLOWNESS, 6);
        removeOwn(p, MobEffects.WEAKNESS, 4);
        removeOwn(p, MobEffects.MINING_FATIGUE, 4);
        removeOwn(p, MobEffects.GLOWING, 0);
    }

    private static void removeOwn(ServerPlayer p, Holder<MobEffect> effect, int amplifier) {
        MobEffectInstance e = p.getEffect(effect);
        if (e != null && e.getAmplifier() == amplifier && !e.isInfiniteDuration() && e.getDuration() <= effectTicks()) {
            p.removeEffect(effect);
        }
    }

    private static void broadcast(ServerPlayer p, Component text) {
        if (!(p.level() instanceof ServerLevel level)) return;
        level.getServer().getPlayerList().broadcastSystemMessage(text, false);
    }
}
