package dev.tacticalmobs.content;

import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.util.Scheduler;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Предметы с собственными способностями. Крафт: /crafts. Опознаются по custom_data tm_unique. */
public final class Relics {
    private static final Map<String, Long> COOLDOWN = new HashMap<>();

    private Relics() {}

    private static boolean enabled() {
        return TacticalConfig.get().content.artifacts;
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> COOLDOWN.clear());
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (!enabled()) return;
            int tick = server.getTickCount();
            if (tick % 5 != 0) return;
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (p.isSpectator()) continue;
                if (holds(p, "magnet")) magnet(p);
                if (tick % 20 == 0) passives(p);
            }
        });
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (!enabled() || !(player instanceof ServerPlayer p) || !(level instanceof ServerLevel sl)) {
                return InteractionResult.PASS;
            }
            return use(p, sl, Artifacts.id(p.getItemInHand(hand))) ? InteractionResult.SUCCESS : InteractionResult.PASS;
        });
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
            if (!enabled() || blocked || taken <= 0) return;
            if (entity instanceof ServerPlayer p) {
                hurt(p);
            } else if (entity instanceof Mob m && m instanceof Enemy && source.getEntity() instanceof ServerPlayer p) {
                hit(p, m, source);
            }
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (!enabled()) return;
            if (entity instanceof ServerPlayer p) {
                // точка гибели для «Компаса смерти»: только Верхний мир
                if (p.level() instanceof ServerLevel sl && sl == sl.getServer().overworld()) {
                    Store.set("death." + p.getUUID(), Store.pos(p.blockPosition()));
                }
            } else if (entity instanceof Mob m && m instanceof Enemy && source.getEntity() instanceof ServerPlayer p) {
                killed(p, source);
            }
        });
    }

    private static boolean holds(ServerPlayer p, String what) {
        return Artifacts.id(p.getMainHandItem()).equals(what) || Artifacts.id(p.getOffhandItem()).equals(what);
    }

    private static boolean wears(ServerPlayer p, EquipmentSlot slot, String what) {
        return Artifacts.id(p.getItemBySlot(slot)).equals(what);
    }

    private static void effect(LivingEntity e, Holder<MobEffect> effect, int ticks, int amplifier) {
        e.addEffect(new MobEffectInstance(effect, ticks, amplifier));
    }

    private static void passive(ServerPlayer p, Holder<MobEffect> effect, int amplifier) {
        p.addEffect(new MobEffectInstance(effect, 300, amplifier, true, false));
    }

    private static void passives(ServerPlayer p) {
        if (wears(p, EquipmentSlot.FEET, "frog_boots")) passive(p, MobEffects.JUMP_BOOST, 1);
        if (wears(p, EquipmentSlot.HEAD, "miner_helm")) passive(p, MobEffects.HASTE, 1);
        if (holds(p, "sea_amulet")) passive(p, MobEffects.WATER_BREATHING, 0);
        if (holds(p, "lava_charm")) passive(p, MobEffects.FIRE_RESISTANCE, 0);
    }

    private static void magnet(ServerPlayer p) {
        if (p.isCrouching()) return; // присев, магнит можно временно выключить
        Vec3 to = p.position().add(0, 0.5, 0);
        for (ItemEntity item : p.level().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(8.0), e -> e.isAlive())) {
            Vec3 d = to.subtract(item.position());
            if (d.lengthSqr() > 1.0) item.setDeltaMovement(d.normalize().scale(0.45));
        }
    }

    private static List<Mob> foes(ServerPlayer p, LivingEntity center, double radius) {
        return p.level().getEntitiesOfClass(Mob.class, center.getBoundingBox().inflate(radius),
                m -> m instanceof Enemy && m.isAlive());
    }

    private static List<ServerPlayer> allies(ServerPlayer p, double radius) {
        return p.level().getEntitiesOfClass(ServerPlayer.class, p.getBoundingBox().inflate(radius),
                o -> o.isAlive() && !o.isSpectator());
    }

    private static boolean cooling(ServerPlayer p, String what) {
        long left = COOLDOWN.getOrDefault(p.getUUID() + what, 0L) - p.level().getGameTime();
        if (left <= 0) return false;
        p.sendSystemMessage(Component.translatable("§7Перезарядка: %s с", (left / 20 + 1)));
        return true;
    }

    private static void cool(ServerPlayer p, String what, int seconds) {
        COOLDOWN.put(p.getUUID() + what, p.level().getGameTime() + seconds * 20L);
    }

    private static void launch(ServerPlayer p, Vec3 velocity) {
        p.setDeltaMovement(velocity);
        p.connection.send(new ClientboundSetEntityMotionPacket(p.getId(), velocity)); // движением игрока управляет клиент
        p.fallDistance = 0;
    }

    private static void push(Mob m, Vec3 from, double strength, double up) {
        double dx = m.getX() - from.x, dz = m.getZ() - from.z;
        double d = Math.max(0.1, Math.hypot(dx, dz));
        m.push(dx / d * strength, up, dz / d * strength);
    }

    private static void magic(ServerPlayer p, Mob m, float damage) {
        if (p.level() instanceof ServerLevel level) m.hurtServer(level, level.damageSources().indirectMagic(p, p), damage);
    }

    /** Ближайший враг под прицелом (в пределах конуса примерно 15 градусов). */
    private static Mob aimed(ServerPlayer p, double range) {
        Vec3 look = p.getLookAngle();
        Mob best = null;
        double bestDist = range * range;
        for (Mob m : foes(p, p, range)) {
            Vec3 to = m.position().add(0, 1.0, 0).subtract(p.position().add(0, 1.6, 0));
            if (to.lengthSqr() < bestDist && to.normalize().dot(look) > 0.96 && p.hasLineOfSight(m)) {
                best = m;
                bestDist = to.lengthSqr();
            }
        }
        return best;
    }

    private static boolean free(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                && level.getBlockState(pos).getFluidState().isEmpty();
    }

    private static void warp(ServerPlayer p, ServerLevel level, double x, double y, double z) {
        level.sendParticles(ParticleTypes.PORTAL, p.getX(), p.getY() + 1.0, p.getZ(), 30, 0.4, 0.8, 0.4, 0.5);
        p.stopRiding();
        p.teleportTo(x, y, z);
        p.fallDistance = 0;
    }

    /** true, если это наш активный предмет (сработал он или нет). */
    private static boolean use(ServerPlayer p, ServerLevel level, String what) {
        int seconds = switch (what) {
            case "grapple" -> 3;
            case "freeze_staff" -> 30;
            case "golem_horn" -> 180;
            case "blink_fang" -> 8;
            case "flame_staff" -> 10;
            case "storm_rod" -> 20;
            case "healer_censer" -> 45;
            case "gravity_orb" -> 20;
            case "war_drum" -> 90;
            case "shadow_cloak" -> 60;
            case "ore_rod" -> 20;
            case "phoenix_feather" -> 15;
            case "death_compass" -> 600;
            case "endless_loaf" -> 30;
            default -> 0;
        };
        if (seconds == 0) return false;
        if (cooling(p, what)) return true;
        if (!ability(p, level, what)) return true;
        cool(p, what, Upgrades.cooldown(p, what, seconds));
        level.playSound(null, p.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.3F, 1.8F);
        return true;
    }

    private static boolean ability(ServerPlayer p, ServerLevel level, String what) {
        switch (what) {
            case "grapple" -> {
                HitResult hit = p.pick(32.0, 1.0F, false);
                if (hit.getType() != HitResult.Type.BLOCK) return fail(p, Component.translatable("Крюку не за что зацепиться."));
                Vec3 d = hit.getLocation().subtract(p.position());
                double speed = Math.min(2.4, 0.5 + d.length() * 0.08);
                launch(p, d.normalize().scale(speed).add(0, 0.35, 0));
                effect(p, MobEffects.SLOW_FALLING, 60, 0);
            }
            case "freeze_staff" -> {
                for (Mob m : foes(p, p, 8.0)) {
                    effect(m, MobEffects.SLOWNESS, 100, 6);
                    effect(m, MobEffects.WEAKNESS, 100, 1);
                    level.sendParticles(ParticleTypes.CLOUD, m.getX(), m.getY() + 1.0, m.getZ(), 12, 0.3, 0.6, 0.3, 0.01);
                }
            }
            case "golem_horn" -> {
                Mob golem = Nights.spawn(level, "minecraft:iron_golem", p.blockPosition(), 2, 6, p.blockPosition());
                if (golem == null) return fail(p, Component.translatable("Голему негде встать."));
                Scheduler.runLater(level, 1200, () -> {
                    if (golem.isAlive()) golem.discard();
                });
            }
            case "blink_fang" -> {
                Vec3 look = p.getLookAngle();
                for (int dist = 12; dist >= 2; dist--) {
                    BlockPos to = BlockPos.containing(p.getX() + look.x * dist, p.getY() + look.y * dist, p.getZ() + look.z * dist);
                    if (free(level, to) && free(level, to.above())) {
                        warp(p, level, to.getX() + 0.5, to.getY(), to.getZ() + 0.5);
                        return true;
                    }
                }
                return fail(p, Component.translatable("Там нет места."));
            }
            case "flame_staff" -> {
                Vec3 look = p.getLookAngle();
                for (Mob m : foes(p, p, 10.0)) {
                    if (m.position().subtract(p.position()).normalize().dot(look) < 0.6 || !p.hasLineOfSight(m)) continue;
                    m.igniteForSeconds(6);
                    magic(p, m, 6.0F);
                }
                for (int i = 2; i <= 9; i++) {
                    level.sendParticles(ParticleTypes.FLAME, p.getX() + look.x * i, p.getY() + 1.4 + look.y * i,
                            p.getZ() + look.z * i, 6, 0.2, 0.2, 0.2, 0.01);
                }
            }
            case "storm_rod" -> {
                Mob m = aimed(p, 32.0);
                if (m == null) return fail(p, Component.translatable("Наведись на врага."));
                Artifacts.lightning(p, level, m);
            }
            case "healer_censer" -> {
                for (ServerPlayer o : allies(p, 8.0)) {
                    o.heal(8.0F);
                    effect(o, MobEffects.REGENERATION, 120, 1);
                    level.sendParticles(ParticleTypes.HAPPY_VILLAGER, o.getX(), o.getY() + 1.0, o.getZ(), 15, 0.5, 0.7, 0.5, 0.0);
                }
            }
            case "gravity_orb" -> {
                Vec3 center = p.position().add(p.getLookAngle().scale(6.0));
                for (Mob m : foes(p, p, 14.0)) {
                    Vec3 d = center.subtract(m.position());
                    if (d.lengthSqr() > 0.25) m.push(d.normalize().x * 1.2, 0.35, d.normalize().z * 1.2);
                }
                level.sendParticles(ParticleTypes.PORTAL, center.x, center.y + 1.0, center.z, 60, 1.0, 1.0, 1.0, 0.3);
            }
            case "war_drum" -> {
                for (ServerPlayer o : allies(p, 12.0)) {
                    effect(o, MobEffects.STRENGTH, 400, 0);
                    effect(o, MobEffects.SPEED, 400, 0);
                }
            }
            case "shadow_cloak" -> {
                effect(p, MobEffects.INVISIBILITY, 300, 0);
                effect(p, MobEffects.SPEED, 300, 1);
                for (Mob m : foes(p, p, 24.0)) {
                    if (m.getTarget() == p) m.setTarget(null);
                }
            }
            case "ore_rod" -> {
                return findOre(p, level);
            }
            case "phoenix_feather" -> {
                launch(p, new Vec3(p.getDeltaMovement().x, 1.5, p.getDeltaMovement().z));
                effect(p, MobEffects.SLOW_FALLING, 200, 0);
            }
            case "death_compass" -> {
                BlockPos pos = Store.parsePos(Store.get("death." + p.getUUID(), ""));
                if (pos == null || level != level.getServer().overworld()) {
                    return fail(p, Component.translatable("Некуда: нужна гибель в Верхнем мире, и использовать компас надо там же."));
                }
                level.getChunk(pos); // место гибели может быть не загружено
                if (!free(level, pos) || !free(level, pos.above())) return fail(p, Component.translatable("Место гибели завалено или залито."));
                warp(p, level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
                effect(p, MobEffects.RESISTANCE, 100, 2);
            }
            case "endless_loaf" -> {
                if (!p.getFoodData().needsFood()) return fail(p, Component.translatable("Ты не голоден."));
                p.getFoodData().eat(6, 0.6F);
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private static boolean fail(ServerPlayer p, Component text) {
        p.sendSystemMessage(Component.empty().append(text).withStyle(net.minecraft.ChatFormatting.GRAY));
        return false;
    }

    private static boolean findOre(ServerPlayer p, ServerLevel level) {
        BlockPos from = p.blockPosition(), best = null;
        String bestName = "";
        int bestRank = 0, count = 0;
        double bestDist = Double.MAX_VALUE;
        for (BlockPos pos : BlockPos.betweenClosed(from.offset(-12, -12, -12), from.offset(12, 12, 12))) {
            var block = level.getBlockState(pos).getBlock();
            String path = BuiltInRegistries.BLOCK.getKey(block).getPath();
            int rank = path.equals("ancient_debris") ? 4 : path.endsWith("diamond_ore") ? 3
                    : path.endsWith("emerald_ore") || path.endsWith("gold_ore") ? 2 : path.endsWith("_ore") ? 1 : 0;
            if (rank == 0) continue;
            count++;
            double d = pos.distSqr(from);
            if (rank > bestRank || rank == bestRank && d < bestDist) {
                best = pos.immutable();
                bestRank = rank;
                bestDist = d;
                bestName = path;
            }
        }
        if (best == null) return fail(p, Component.translatable("Руды поблизости нет."));
        p.sendSystemMessage(Component.translatable("§bРуд рядом: %s. Самая ценная: ", count)
                .append(new ItemStack(level.getBlockState(best).getBlock()).getHoverName())
                .append(" — " + best.getX() + " " + best.getY() + " " + best.getZ()));
        return true;
    }

    private static void hit(ServerPlayer p, Mob m, DamageSource source) {
        // дополнительный урон наших предметов идёт магией и сюда повторно не попадает
        if (source.is(DamageTypes.INDIRECT_MAGIC) || !(p.level() instanceof ServerLevel level)) return;
        String weapon = Artifacts.id(source.getWeaponItem());
        if (source.getDirectEntity() instanceof Projectile) {
            switch (weapon) {
                case "swap_bow" -> {
                    if (cooling(p, weapon)) return;
                    cool(p, weapon, 6);
                    double x = m.getX(), y = m.getY(), z = m.getZ();
                    m.teleportTo(p.getX(), p.getY(), p.getZ());
                    warp(p, level, x, y, z);
                }
                case "burst_crossbow" -> {
                    for (Mob other : foes(p, m, 3.5)) {
                        if (other != m) magic(p, other, 7.0F);
                    }
                    level.sendParticles(ParticleTypes.FLAME, m.getX(), m.getY() + 1.0, m.getZ(), 40, 1.2, 0.8, 1.2, 0.02);
                }
                case "snare_bow" -> {
                    effect(m, MobEffects.SLOWNESS, 100, 5);
                    effect(m, MobEffects.GLOWING, 200, 0);
                }
                default -> { }
            }
            return;
        }
        if (source.getDirectEntity() != p) return;
        switch (weapon) {
            case "chain_blade" -> {
                int jumps = 0;
                for (Mob other : foes(p, m, 4.0)) {
                    if (other == m) continue;
                    magic(p, other, 5.0F);
                    if (++jumps >= 2) break;
                }
            }
            case "titan_axe" -> {
                if (!cooling(p, weapon)) {
                    cool(p, weapon, 3);
                    m.push(0, 0.9, 0);
                }
            }
            case "venom_fang" -> {
                effect(m, MobEffects.POISON, 100, 1);
                effect(m, MobEffects.WEAKNESS, 100, 0);
                if (m.isInvertedHealAndHarm()) effect(m, MobEffects.WITHER, 100, 0); // нежить яда не боится
            }
            default -> { }
        }
    }

    private static void hurt(ServerPlayer p) {
        if (!wears(p, EquipmentSlot.HEAD, "storm_crown")) return;
        long now = p.level().getGameTime();
        if (now < COOLDOWN.getOrDefault(p.getUUID() + "crown", 0L)) return;
        cool(p, "crown", 8);
        for (Mob m : foes(p, p, 5.0)) push(m, p.position(), 1.4, 0.45);
    }

    private static void killed(ServerPlayer p, DamageSource source) {
        switch (Artifacts.id(source.getWeaponItem())) {
            case "vampire_blade" -> p.heal(4.0F);
            case "soul_scythe" -> {
                effect(p, MobEffects.ABSORPTION, 300, 1);
                effect(p, MobEffects.STRENGTH, 100, 0);
            }
            default -> { }
        }
        if (holds(p, "lucky_coin") && p.getRandom().nextDouble() < 0.15) Loot.give(p, "minecraft:emerald", 1);
    }
}
