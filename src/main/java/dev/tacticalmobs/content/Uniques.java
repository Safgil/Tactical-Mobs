package dev.tacticalmobs.content;

import dev.tacticalmobs.TacticalMobs;
import dev.tacticalmobs.ai.MobBrain;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.event.BloodMoon;
import dev.tacticalmobs.util.Ids;
import dev.tacticalmobs.util.MobUtil;
import dev.tacticalmobs.util.Scheduler;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Редкие уникальные мобы: появление, поведение и трофеи. */
public final class Uniques {
    private record Kind(Roles.Role role, String base, double chance) {}

    private static final List<Kind> KINDS = List.of(
            new Kind(Roles.Role.BELLRINGER, "minecraft:skeleton", 0.005),
            new Kind(Roles.Role.THIEF, "minecraft:zombie", 0.004),
            new Kind(Roles.Role.DOUBLE, "minecraft:zombie", 0.003),
            new Kind(Roles.Role.BOMBER, "minecraft:creeper", 0.003),
            new Kind(Roles.Role.NECRO, "minecraft:skeleton", 0.002),
            new Kind(Roles.Role.HUNTER, "minecraft:spider", 0.002),
            new Kind(Roles.Role.GUARDIAN, "minecraft:enderman", 0.002),
            new Kind(Roles.Role.RIDER, "minecraft:skeleton", 0.002));

    private record Death(BlockPos pos, EntityType<?> type, long time) {}

    private static final Map<UUID, Long> LIVE = new HashMap<>();
    private static final List<Death> DEATHS = new ArrayList<>();
    private static final Set<UUID> RAISED = new HashSet<>();
    private static final Map<UUID, Integer> RAISE_COUNT = new HashMap<>();
    private static boolean suppress; // служебный спавн: роли не бросаем

    private Uniques() {}

    public static List<Roles.Role> roles() {
        return KINDS.stream().map(Kind::role).toList();
    }

    /** true, если бросать обычную роль этому мобу уже не нужно. */
    static boolean roll(Mob mob) {
        if (suppress) return true;
        var c = TacticalConfig.get().content;
        if (!c.uniqueMobs || !(mob.level() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return false;
        long time = level.getOverworldClockTime();
        long tod = Math.floorMod(time, 24000L);
        if (tod < 13000 || tod >= 23000 || Math.floorDiv(time, 24000L) < c.graceDays) return false;

        boolean nightmare = BloodMoon.nightmare();
        boolean blood = BloodMoon.active();
        double mult = Presets.mobs() * (nightmare ? c.uniqueNightmareBonus : blood ? c.uniqueBloodBonus : 1.0);
        double r = mob.getRandom().nextDouble();
        double sum = 0;
        for (Kind kind : KINDS) {
            if (!MobUtil.isType(mob, kind.base())) continue;
            // у крипера всего один уникальный вариант и криперов мало: шанс подрывника задаётся отдельно
            double chance = kind.role() == Roles.Role.BOMBER ? c.bomberChance : kind.chance();
            sum += chance * mult;
            if (r >= sum) continue;
            // не больше одного уникального на игрока; в кровавую 2, в кошмарную 3
            long now = level.getGameTime();
            LIVE.values().removeIf(seen -> now - seen > 200 || seen > now);
            int limit = Math.max(1, level.players().size()) * (nightmare ? 3 : blood ? 2 : 1);
            if (LIVE.size() >= limit) return false;
            Roles.apply(mob, kind.role());
            LIVE.put(mob.getUUID(), now);
            return true;
        }
        return false;
    }

    /** /unique: призвать для проверки. */
    static void summon(ServerPlayer p, Roles.Role role) {
        if (!(p.level() instanceof ServerLevel level)) return;
        for (Kind kind : KINDS) {
            if (kind.role() != role) continue;
            Mob m = spawnPlain(level, type(kind.base()), p.blockPosition());
            if (m != null) Roles.apply(m, role);
        }
    }

    private static EntityType<?> type(String id) {
        return BuiltInRegistries.ENTITY_TYPE.getOptional(Ids.parse(id)).orElse(null);
    }

    private static Mob spawnPlain(ServerLevel level, EntityType<?> type, BlockPos pos) {
        if (type == null) return null;
        suppress = true;
        try {
            Entity e = type.spawn(level, pos, EntitySpawnReason.EVENT);
            return e instanceof Mob m ? m : null;
        } finally {
            suppress = false;
        }
    }

    /** Отметка на мобе, которая переживает перезапуск. true, если её ещё не было. */
    private static boolean mark(Mob mob, String name) {
        AttributeInstance hp = mob.getAttribute(Attributes.MAX_HEALTH);
        var id = Ids.of(TacticalMobs.MOD_ID, name);
        if (hp == null || hp.hasModifier(id)) return false;
        hp.addPermanentModifier(new AttributeModifier(id, 0.0, AttributeModifier.Operation.ADD_VALUE));
        return true;
    }

    private static boolean marked(Mob mob, String name) {
        AttributeInstance hp = mob.getAttribute(Attributes.MAX_HEALTH);
        return hp != null && hp.hasModifier(Ids.of(TacticalMobs.MOD_ID, name));
    }

    static boolean hasLoot(Mob mob) {
        return marked(mob, "thief_loot");
    }

    /** Раз в секунду из Roles.tick. */
    static void tick(Mob mob, ServerLevel level, Roles.Role role) {
        if (!roles().contains(role)) return;
        long now = level.getGameTime();
        // воры из «Ночи воров» не занимают лимит уникальных
        if (!NightExtras.hasTag(mob, NightExtras.NIGHT_THIEF)) LIVE.put(mob.getUUID(), now);
        MobBrain.State st = MobBrain.of(mob);
        if (!st.uniqueAnnounced) {
            for (ServerPlayer p : level.players()) {
                if (p.isSpectator() || p.distanceToSqr(mob) > 1024.0) continue;
                st.uniqueAnnounced = true;
                p.sendSystemMessage(Component.translatable("§5Поблизости кто-то необычный: %s.", Component.translatable(role.title)));
                level.playSound(null, p.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 2.0F, 0.7F);
            }
        }
        ServerPlayer target = mob.getTarget() instanceof ServerPlayer p && p.isAlive() ? p : null;
        switch (role) {
            case BELLRINGER -> bellringer(mob, level, st, target, now);
            case THIEF -> {
                if (!mob.isBaby()) command(level, "data merge entity " + mob.getUUID() + " {IsBaby:1b}");
                // убегает с добычей; приманка сильнее страха
                boolean lured = now < st.forcedUntil && !st.forcedAway;
                if (marked(mob, "thief_loot") && !lured) {
                    for (ServerPlayer p : level.players()) {
                        if (p.isSpectator() || p.isCreative() || p.distanceToSqr(mob) > 900.0) continue;
                        Roles.flee(mob, p.position(), 40);
                        break;
                    }
                }
            }
            case DOUBLE -> {
                if (target != null && mark(mob, "double_done")) {
                    for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                            EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND}) {
                        ItemStack copy = target.getItemBySlot(slot).copy();
                        if (copy.isEmpty()) continue;
                        mob.setItemSlot(slot, copy);
                        mob.setDropChance(slot, 0.0F); // копии не выпадают
                    }
                }
            }
            case BOMBER -> {
                if (target == null || now < st.uniqueCooldown || !mob.hasLineOfSight(target)) return;
                double d = mob.distanceTo(target);
                if (d < 5.0 || d > 16.0) return;
                st.uniqueCooldown = now + 80;
                bomb(mob, level, target.blockPosition());
            }
            case NECRO -> necro(mob, level, st, target, now);
            case HUNTER -> {
                mob.setCustomNameVisible(false);
                boolean near = level.players().stream().anyMatch(p -> !p.isSpectator() && p.distanceToSqr(mob) < 36.0);
                if (near) return;
                mob.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 30, 0, false, false));
                level.sendParticles(ParticleTypes.SOUL, mob.getX(), mob.getY() + 0.2, mob.getZ(), 3, 0.3, 0.1, 0.3, 0.01);
            }
            case GUARDIAN -> {
                if (target != null) return;
                for (ServerPlayer p : level.players()) {
                    if (p.isSpectator() || p.isCreative() || p.distanceToSqr(mob) > 256.0) continue;
                    mob.setTarget(p);
                    break;
                }
            }
            case RIDER -> {
                if (!mark(mob, "rider_mounted")) return;
                Mob spider = spawnPlain(level, type("minecraft:spider"), mob.blockPosition());
                if (spider != null) command(level, "ride " + mob.getUUID() + " mount " + spider.getUUID());
            }
            default -> { }
        }
    }

    private static void bellringer(Mob mob, ServerLevel level, MobBrain.State st, ServerPlayer target, long now) {
        if (st.uniqueTimer == 0) {
            if (target == null || now < st.uniqueCooldown || !mob.hasLineOfSight(target)) return;
            st.uniqueTimer = now + 60;
            target.sendSystemMessage(Component.translatable("§cЗвонарь заметил тебя! У тебя 3 секунды."));
            return;
        }
        if (now < st.uniqueTimer) return;
        st.uniqueTimer = 0;
        st.uniqueCooldown = now + 600;
        if (target == null) return;
        level.playSound(null, mob.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.HOSTILE, 4.0F, 0.8F);
        for (Mob m : level.getEntitiesOfClass(Mob.class, mob.getBoundingBox().inflate(48.0),
                m -> m instanceof Enemy && m.isAlive())) {
            m.setTarget(target);
            MobBrain.State other = MobBrain.of(m);
            other.investigatePos = target.position();
            other.investigateUntil = now + 600;
        }
    }

    /** Заряд летит в клетку игрока и взрывается через 2 секунды; ломает блоки, если разрешён mobGriefing. */
    private static void bomb(Mob mob, ServerLevel level, BlockPos at) {
        double x = at.getX() + 0.5;
        double y = at.getY() + 0.2;
        double z = at.getZ() + 0.5;
        level.playSound(null, at, SoundEvents.TNT_PRIMED, SoundSource.HOSTILE, 1.5F, 1.0F);
        for (int delay = 0; delay < 40; delay += 8) {
            Scheduler.runLater(level, delay + 1, () ->
                    level.sendParticles(ParticleTypes.SMOKE, x, y, z, 12, 0.3, 0.2, 0.3, 0.01));
        }
        Scheduler.runLaterDroppable(level, 40, () -> level.explode(mob, x, y, z, 2.5F, Level.ExplosionInteraction.MOB));
    }

    private static void necro(Mob mob, ServerLevel level, MobBrain.State st, ServerPlayer target, long now) {
        if (target == null || now < st.uniqueCooldown || RAISE_COUNT.getOrDefault(mob.getUUID(), 0) >= 6) return;
        DEATHS.removeIf(d -> now - d.time() > 400 || d.time() > now);
        int raised = 0;
        for (Death d : new ArrayList<>(DEATHS)) {
            if (raised >= 2) break;
            if (d.pos().distSqr(mob.blockPosition()) > 256.0) continue;
            DEATHS.remove(d);
            Mob m = spawnPlain(level, d.type(), d.pos());
            if (m == null) continue;
            raised++;
            RAISED.add(m.getUUID());
            m.setTarget(target);
            level.sendParticles(ParticleTypes.SOUL, m.getX(), m.getY() + 0.8, m.getZ(), 12, 0.3, 0.5, 0.3, 0.02);
        }
        if (raised == 0) return;
        st.uniqueCooldown = now + 160;
        RAISE_COUNT.merge(mob.getUUID(), raised, Integer::sum);
    }

    private static void command(ServerLevel level, String text) {
        var server = level.getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), text);
    }

    private static void trophy(ServerPlayer p, Mob mob, Roles.Role role) {
        p.sendSystemMessage(Component.translatable("§5%s повержен. Трофей:", Component.translatable(role.title)));
        switch (role) {
            case BELLRINGER -> Loot.giveAll(p, "bell:1,emerald:8");
            case THIEF -> Loot.giveAll(p, NightExtras.hasTag(mob, NightExtras.NIGHT_THIEF) ? "emerald:2" : "emerald:10");
            case DOUBLE -> Loot.giveAll(p, "enchanted_book:1,diamond:2");
            case BOMBER -> Loot.giveAll(p, "tnt:6,gunpowder:12");
            case NECRO -> {
                if (p.getRandom().nextDouble() < 0.25) Loot.giveAll(p, "totem_of_undying:1");
                else Loot.giveAll(p, "experience_bottle:16");
            }
            case HUNTER -> {
                Loot.giveAll(p, "cobweb:6,diamond:2");
                if (mob.level() instanceof ServerLevel level) {
                    command(level, "give " + p.getName().getString()
                            + " minecraft:potion[potion_contents={potion:\"minecraft:invisibility\"}] 1");
                }
            }
            case GUARDIAN -> Loot.giveAll(p, "diamond:5,ender_pearl:8");
            case RIDER -> Loot.giveAll(p, "*bow:1,bone:16");
            default -> { }
        }
        if (!NightExtras.hasTag(mob, NightExtras.NIGHT_THIEF)) Parts.drop(p, role); // воры «Ночи воров» без детали
    }

    public static void register() {
        // вор выхватывает предмет из руки при ударе
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
            if (blocked || taken <= 0 || !(entity instanceof ServerPlayer p) || p.isCreative()) return;
            if (!(source.getEntity() instanceof Mob mob) || !Roles.is(mob, Roles.Role.THIEF)) return;
            ItemStack held = p.getMainHandItem();
            if (held.isEmpty() || !mark(mob, "thief_loot")) return;
            mob.setItemSlot(EquipmentSlot.MAINHAND, held.copy());
            mob.setDropChance(EquipmentSlot.MAINHAND, 2.0F); // выпадет всегда и без потери прочности
            mob.setPersistenceRequired(); // чтобы не исчез вместе с вещью
            p.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            p.sendSystemMessage(Component.translatable("§cВор выхватил у тебя предмет! Догони его."));
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (!(entity instanceof Mob mob) || !(entity instanceof Enemy) || !(mob.level() instanceof ServerLevel level)) return;
            Roles.Role role = Roles.of(mob);
            if (role != null && roles().contains(role)) {
                LIVE.remove(mob.getUUID());
                RAISE_COUNT.remove(mob.getUUID());
                if (source.getEntity() instanceof ServerPlayer p && !p.isCreative()
                        && !NightExtras.hasTag(mob, NightmareBoss.DOUBLE_TAG)) trophy(p, mob, role); // свита босса без трофея
            } else if (role == null && !RAISED.contains(mob.getUUID()) && DEATHS.size() < 64) {
                DEATHS.add(new Death(mob.blockPosition(), mob.getType(), level.getGameTime()));
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            LIVE.clear();
            DEATHS.clear();
            RAISED.clear();
            RAISE_COUNT.clear();
        });
    }
}
