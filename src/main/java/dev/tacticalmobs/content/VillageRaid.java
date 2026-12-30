package dev.tacticalmobs.content;

import dev.tacticalmobs.config.TacticalConfig;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

import java.util.List;

/** Ночной набег на деревню рядом с игроком. Все жители дожили до утра: награда и скидки у торговцев. */
public final class VillageRaid {
    private static final double CHANCE = 0.25;

    private VillageRaid() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(VillageRaid::tick);
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
            died(entity);
            return true;
        });
    }

    private static boolean isVillager(LivingEntity e) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString().equals("minecraft:villager");
    }

    private static void died(LivingEntity e) {
        if (Store.get("vil.night", "").isEmpty()) return;
        String id = e.getUUID().toString();
        if (Store.get("vil.people", "").contains(id)) Store.set("vil.lost", Store.getInt("vil.lost") + 1);
        if (Store.get("vil.raiders", "").contains(id)) Store.set("vil.killed", Store.getInt("vil.killed") + 1);
    }

    private static void tick(MinecraftServer server) {
        if (server.getTickCount() % 100 != 0) return;
        ServerLevel level = server.overworld();
        if (level == null) return;
        long time = level.getOverworldClockTime();
        long day = Math.floorDiv(time, 24000L), tod = Math.floorMod(time, 24000L);
        String active = Store.get("vil.night", "");
        if (!active.isEmpty()) {
            if (tod < 13000L || tod >= 23000L || !active.equals(Long.toString(day))) finish(level);
            return;
        }
        var c = TacticalConfig.get().content;
        if (!c.villageRaid || tod < 14000L || tod >= 18000L || day < c.graceDays
                || Store.get("vil.day", "").equals(Long.toString(day))) return;
        for (ServerPlayer p : level.players()) {
            if (p.isCreative() || p.isSpectator()) continue;
            List<Mob> people = level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(40.0),
                    m -> m.isAlive() && isVillager(m));
            if (people.size() < 3) continue;
            Store.set("vil.day", day); // бросок один раз за ночь
            if (level.getRandom().nextDouble() < CHANCE) start(level, p, people, day);
            return;
        }
    }

    private static void start(ServerLevel level, ServerPlayer p, List<Mob> people, long day) {
        List<Mob> raiders = Nights.wave(level, p, people.get(0).blockPosition(), 8, "minecraft:zombie", "minecraft:husk");
        if (raiders.isEmpty()) return;
        for (Mob raider : raiders) raider.setTarget(people.get(level.getRandom().nextInt(people.size())));
        Store.set("vil.night", day);
        Store.set("vil.people", String.join(",", people.stream().map(m -> m.getUUID().toString()).toList()));
        Store.set("vil.raiders", String.join(",", raiders.stream().map(m -> m.getUUID().toString()).toList()));
        Store.set("vil.pos", Store.pos(people.get(0).blockPosition()));
        Store.remove("vil.lost");
        Store.remove("vil.killed");
        for (ServerPlayer other : level.players()) {
            other.sendSystemMessage(Component.translatable("§cНабег на деревню! Защити жителей до утра."));
        }
    }

    private static void finish(ServerLevel level) {
        var center = Store.parsePos(Store.get("vil.pos", ""));
        int raiders = Store.get("vil.raiders", "").split(",").length;
        // сон без боя наградой не считается: нужно перебить хотя бы половину нападавших
        boolean won = Store.getInt("vil.lost") == 0 && Store.getInt("vil.killed") * 2 >= raiders;
        for (ServerPlayer p : level.players()) {
            if (center == null || p.isCreative() || p.isSpectator() || p.blockPosition().distSqr(center) > 9216.0) continue;
            if (won) {
                p.sendSystemMessage(Component.translatable("§6Деревня отстояна! Жители дают скидки."));
                p.addEffect(new MobEffectInstance(MobEffects.HERO_OF_THE_VILLAGE, 48000, 0));
                Progression.addTokens(p, 10);
                Progression.addPoints(p, 30);
            } else {
                p.sendSystemMessage(Component.translatable("§7Набег закончился, но награды нет."));
            }
        }
        for (String k : new String[]{"night", "people", "raiders", "pos", "lost", "killed"}) Store.remove("vil." + k);
    }
}
