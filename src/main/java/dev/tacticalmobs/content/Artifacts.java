package dev.tacticalmobs.content;

import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.util.Scheduler;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Уникальные предметы: крафтятся на верстаке (data/tacticalmobs/recipe), опознаются по custom_data.
 * Список с рецептами: /crafts.
 */
public final class Artifacts {
    private static final int VEIN_LIMIT = 64, TREE_LIMIT = 128;
    private static final Map<String, Long> COOLDOWN = new HashMap<>();

    private Artifacts() {}

    private static boolean enabled() {
        return TacticalConfig.get().content.artifacts;
    }

    static String id(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return "";
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? "" : data.copyTag().getStringOr("tm_unique", "");
    }

    /** true, если перезарядка прошла; тогда она запускается заново. */
    private static boolean ready(ServerPlayer p, String what, int ticks) {
        String key = p.getUUID() + what;
        long now = p.level().getGameTime();
        if (now < COOLDOWN.getOrDefault(key, 0L)) return false;
        COOLDOWN.put(key, now + ticks);
        return true;
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> COOLDOWN.clear());
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 20 != 0 || !enabled()) return;
            for (ServerPlayer p : server.getPlayerList().getPlayers()) wear(p);
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
                !(enabled() && entity instanceof ServerPlayer p && source.is(DamageTypeTags.IS_FALL)
                        && id(p.getItemBySlot(EquipmentSlot.FEET)).equals("wind_boots")));
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) ->
                !(enabled() && entity instanceof ServerPlayer p && saved(p, source)));
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
            if (enabled() && !blocked && taken > 0 && entity instanceof Mob m && m instanceof Enemy
                    && source.getEntity() instanceof ServerPlayer p) hit(p, m, source);
        });
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (!enabled() || !(player instanceof ServerPlayer p) || !(level instanceof ServerLevel sl)) {
                return InteractionResult.PASS;
            }
            ItemStack stack = p.getItemInHand(hand);
            return use(p, sl, stack, id(stack)) ? InteractionResult.SUCCESS : InteractionResult.PASS;
        });
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, be) -> {
            if (enabled() && player instanceof ServerPlayer p && level instanceof ServerLevel sl && !p.isCrouching()) {
                chainBreak(p, sl, pos, state);
            }
        });
    }

    private static void effect(LivingEntity e, Holder<MobEffect> effect, int ticks, int amplifier) {
        e.addEffect(new MobEffectInstance(effect, ticks, amplifier));
    }

    private static void wear(ServerPlayer p) {
        String head = id(p.getItemBySlot(EquipmentSlot.HEAD));
        String chest = id(p.getItemBySlot(EquipmentSlot.CHEST));
        if (head.equals("night_helmet")) passive(p, MobEffects.NIGHT_VISION);
        if (chest.equals("guard_cuirass")) passive(p, MobEffects.RESISTANCE);
        if (chest.equals("salamander")) passive(p, MobEffects.FIRE_RESISTANCE);
        if (id(p.getItemBySlot(EquipmentSlot.LEGS)).equals("runner_leggings")
                || id(p.getItemBySlot(EquipmentSlot.FEET)).equals("wind_boots")) passive(p, MobEffects.SPEED);
    }

    private static void passive(ServerPlayer p, Holder<MobEffect> effect) {
        // 300 тиков: ночное зрение короче 200 тиков мигает
        p.addEffect(new MobEffectInstance(effect, 300, 0, true, false));
    }

    private static boolean saved(ServerPlayer p, DamageSource source) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false; // пустота и /kill
        if (!DeathSaves.available(p)) return false;
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (!id(stack).equals("guard_totem")) continue;
            stack.shrink(1);
            DeathSaves.used(p);
            p.setHealth(10.0F);
            p.clearFire();
            effect(p, MobEffects.REGENERATION, 200, 1);
            effect(p, MobEffects.RESISTANCE, 100, 2);
            for (Mob m : around(p, p, 8.0)) {
                double dx = m.getX() - p.getX(), dz = m.getZ() - p.getZ();
                double d = Math.max(0.1, Math.hypot(dx, dz));
                m.push(dx / d * 1.5, 0.5, dz / d * 1.5);
            }
            p.level().playSound(null, p.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 1.0F, 0.6F);
            p.sendSystemMessage(Component.translatable("§dТотем стража спас тебя!"));
            return true;
        }
        return false;
    }

    private static List<Mob> around(ServerPlayer p, LivingEntity center, double radius) {
        return p.level().getEntitiesOfClass(Mob.class, center.getBoundingBox().inflate(radius),
                m -> m instanceof Enemy && m.isAlive());
    }

    private static void hit(ServerPlayer p, Mob m, DamageSource source) {
        // дополнительный урон наших предметов идёт магией и сюда повторно не попадает
        if (source.is(DamageTypes.INDIRECT_MAGIC) || !(p.level() instanceof ServerLevel level)) return;
        String weapon = id(source.getWeaponItem());
        if (source.getDirectEntity() instanceof Projectile) {
            if (weapon.equals("thunder_bow") && ready(p, weapon, 300)) lightning(p, level, m);
            return;
        }
        if (source.getDirectEntity() != p) return;
        switch (weapon) {
            case "moon_blade" -> {
                long tod = Math.floorMod(level.getServer().overworld().getOverworldClockTime(), 24000L);
                if (tod >= 13000 && tod < 23000 && ready(p, weapon, 10)) p.heal(1.0F);
            }
            case "frost_blade" -> effect(m, MobEffects.SLOWNESS, 60, 2);
            case "wither_sting" -> effect(m, MobEffects.WITHER, 100, 1);
            case "giant_hammer" -> {
                if (!ready(p, weapon, 20)) return;
                for (Mob other : around(p, m, 3.0)) {
                    if (other != m) other.hurtServer(level, level.damageSources().indirectMagic(p, p), 6.0F);
                }
            }
            default -> { }
        }
    }

    /** Молния только для вида (без пожара), урон наносится чуть позже, когда пройдёт неуязвимость после стрелы. */
    static void lightning(ServerPlayer p, ServerLevel level, Mob m) {
        LightningBolt bolt = new LightningBolt(EntityTypes.LIGHTNING_BOLT, level);
        bolt.setPos(m.getX(), m.getY(), m.getZ());
        bolt.setVisualOnly(true);
        level.addFreshEntity(bolt);
        Scheduler.runLaterDroppable(level, 12, () -> {
            if (m.isAlive()) m.hurtServer(level, level.damageSources().indirectMagic(p, p), 8.0F);
        });
    }

    /** Множитель урона топора палача. */
    public static float damageMultiplier(LivingEntity victim, DamageSource source) {
        if (!enabled() || !(victim instanceof Enemy) || !(source.getEntity() instanceof ServerPlayer p)
                || source.getDirectEntity() != p || !id(p.getMainHandItem()).equals("executioner")) return 1.0F;
        return victim.getHealth() <= victim.getMaxHealth() * 0.35F ? 1.5F : 1.0F;
    }

    private static boolean use(ServerPlayer p, ServerLevel level, ItemStack stack, String what) {
        boolean consume = true;
        switch (what) {
            case "hunter_beacon" -> {
                if (!ready(p, what, 1200)) return true;
                for (Mob m : around(p, p, 32.0)) effect(m, MobEffects.GLOWING, 200, 0);
                consume = false;
            }
            case "heart_kit" -> {
                if (!Heart.repair(p, 50)) {
                    p.sendSystemMessage(Component.translatable("§7Сейчас сердце чинить не нужно."));
                    return true;
                }
            }
            case "return_scroll" -> {
                if (!goHome(p, level)) return true;
            }
            case "frost_bomb" -> {
                for (Mob m : around(p, p, 8.0)) {
                    m.hurtServer(level, level.damageSources().indirectMagic(p, p), 6.0F);
                    effect(m, MobEffects.SLOWNESS, 160, 3);
                }
            }
            case "medkit" -> {
                if (p.getHealth() >= p.getMaxHealth()) return true;
                p.setHealth(p.getMaxHealth());
            }
            case "berserk" -> {
                effect(p, MobEffects.STRENGTH, 600, 1);
                effect(p, MobEffects.SPEED, 600, 1);
            }
            default -> {
                return false;
            }
        }
        level.playSound(null, p.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.4F, 1.8F);
        if (consume && !p.isCreative()) stack.shrink(1);
        return true;
    }

    private static boolean goHome(ServerPlayer p, ServerLevel level) {
        if (level != level.getServer().overworld()) {
            p.sendSystemMessage(Component.translatable("§7Свиток работает только в Верхнем мире."));
            return false;
        }
        for (String prefix : new String[]{"heart.", "bed."}) {
            BlockPos pos = Store.parsePos(Store.get(prefix + p.getUUID(), ""));
            if (pos == null) continue;
            BlockPos to = pos.above();
            if (!free(level, to) || !free(level, to.above())) continue;
            p.stopRiding();
            p.teleportTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5);
            p.fallDistance = 0;
            return true;
        }
        p.sendSystemMessage(Component.translatable("§7Некуда возвращаться: заложи сердце базы или нажми по кровати."));
        return false;
    }

    private static boolean free(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                && level.getBlockState(pos).getFluidState().isEmpty();
    }

    /** Кирка жилокопа и топор лесоруба: ломают соседние такие же блоки. */
    private static void chainBreak(ServerPlayer p, ServerLevel level, BlockPos start, BlockState first) {
        ItemStack tool = p.getMainHandItem();
        String what = id(tool);
        Block block = first.getBlock();
        String path = BuiltInRegistries.BLOCK.getKey(block).getPath();
        boolean vein = what.equals("vein_pick") && (path.endsWith("_ore") || path.equals("ancient_debris"));
        boolean tree = what.equals("lumber_axe") && first.is(BlockTags.LOGS);
        if (!vein && !tree) return;
        int limit = vein ? VEIN_LIMIT : TREE_LIMIT;
        var queue = new ArrayDeque<BlockPos>();
        Set<BlockPos> seen = new HashSet<>();
        queue.add(start);
        seen.add(start);
        int broken = 0;
        while (!queue.isEmpty() && broken < limit) {
            BlockPos from = queue.poll();
            for (BlockPos found : BlockPos.betweenClosed(from.offset(-1, -1, -1), from.offset(1, 1, 1))) {
                if (broken >= limit || tool.isEmpty()) return;
                BlockState state = level.getBlockState(found);
                if (!state.is(block) || !seen.add(found.immutable())) continue;
                BlockPos pos = found.immutable();
                Block.dropResources(state, level, pos, null, p, tool);
                level.removeBlock(pos, false);
                tool.hurtAndBreak(1, p, EquipmentSlot.MAINHAND);
                queue.add(pos);
                broken++;
            }
        }
    }
}
