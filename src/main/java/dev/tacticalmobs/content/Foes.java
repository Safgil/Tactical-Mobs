package dev.tacticalmobs.content;

import dev.tacticalmobs.ai.MobBrain;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.event.BloodMoon;
import dev.tacticalmobs.event.NightComboRewards;
import dev.tacticalmobs.util.BlockRestore;
import dev.tacticalmobs.util.Griefing;
import dev.tacticalmobs.util.MineUtil;
import dev.tacticalmobs.util.Scheduler;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Крюкач, знаменосец, поджигатель и боссы особых ночей. */
public final class Foes {
    private static final List<Roles.Role> ENEMIES = List.of(Roles.Role.HOOKMAN, Roles.Role.BANNER, Roles.Role.ARSONIST);
    private static final List<Roles.Role> BOSSES = List.of(Roles.Role.FROSTLORD, Roles.Role.CHIEF, Roles.Role.MATRIARCH,
            Roles.Role.NIGHTMARE);
    private static final int ARSON_LIMIT = 16;
    private static final String NIGHTMARE_NIGHT = "NIGHTMARE";

    private static ServerBossEvent bar;
    private static UUID barBoss;
    private static int nightmareSeconds;

    private Foes() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(Foes::tick);
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof Mob m && isBoss(m)) defeated(m);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            clearBar();
            nightmareSeconds = 0;
        });
    }

    static boolean isBoss(Mob m) {
        Roles.Role role = Roles.of(m);
        return role != null && BOSSES.contains(role);
    }

    static List<Roles.Role> all() {
        List<Roles.Role> out = new ArrayList<>(ENEMIES);
        out.addAll(BOSSES);
        return out;
    }

    // ------------------------------------------------------------------ появление

    private static String typeOf(Roles.Role role) {
        return role == Roles.Role.FROSTLORD ? "minecraft:stray"
                : role == Roles.Role.MATRIARCH ? "minecraft:spider"
                : role == Roles.Role.NIGHTMARE ? "minecraft:husk" : "minecraft:zombie"; // кадавр не горит на солнце
    }

    private static Mob create(ServerLevel level, ServerPlayer p, Roles.Role role) {
        Mob m = Nights.spawn(level, typeOf(role), p.blockPosition(), 20, 30, p.blockPosition());
        if (m == null) return null;
        Roles.apply(m, role);
        String hand = switch (role) {
            case HOOKMAN -> "fishing_rod";
            case BANNER -> "iron_sword";
            case ARSONIST -> "flint_and_steel";
            case CHIEF, NIGHTMARE -> "iron_sword";
            default -> null;
        };
        if (hand != null) wear(m, EquipmentSlot.MAINHAND, hand);
        if (role == Roles.Role.BANNER) wear(m, EquipmentSlot.HEAD, "red_banner");
        if (role == Roles.Role.CHIEF) wear(m, EquipmentSlot.HEAD, "golden_helmet");
        if (role == Roles.Role.NIGHTMARE) {
            wear(m, EquipmentSlot.HEAD, "netherite_helmet");
            wear(m, EquipmentSlot.CHEST, "diamond_chestplate");
        }
        m.setTarget(p);
        return m;
    }

    static void wear(Mob m, EquipmentSlot slot, String id) {
        var item = Loot.item("minecraft:" + id);
        if (item == null) return;
        m.setItemSlot(slot, new ItemStack(item));
        m.setDropChance(slot, 0.0F);
    }

    /** Босс вне особой ночи (финал кампании). */
    static Mob summonBoss(ServerLevel level, ServerPlayer p, Roles.Role role) {
        Mob m = create(level, p, role);
        if (m != null) track(level, m, "");
        return m;
    }

    /** /foe для проверки и боссы ночей. */
    static void summon(ServerPlayer p, Roles.Role role) {
        if (!(p.level() instanceof ServerLevel level)) return;
        Mob m = create(level, p, role);
        if (m == null) {
            p.sendSystemMessage(Component.translatable("Не нашлось места для появления."));
        } else if (BOSSES.contains(role)) {
            track(level, m, "");
        }
    }

    private static void track(ServerLevel level, Mob boss, String nightKind) {
        boss.setPersistenceRequired();
        Store.set("foe.boss", boss.getUUID());
        Store.set("foe.night", nightKind);
        for (ServerPlayer p : level.players()) {
            p.sendSystemMessage(Component.translatable("§5%s явился!", Component.translatable(Roles.of(boss).title)));
        }
    }

    private static void tick(MinecraftServer server) {
        if (server.getTickCount() % 20 != 0) return;
        ServerLevel level = server.overworld();
        if (level == null) return;
        var c = TacticalConfig.get().content;
        long time = level.getOverworldClockTime();
        long day = Math.floorDiv(time, 24000L), tod = Math.floorMod(time, 24000L);
        Nights.Kind kind = Nights.active();
        List<ServerPlayer> players = level.players().stream().filter(p -> !p.isSpectator() && !p.isCreative()).toList();

        Roles.Role wanted = kind == Nights.Kind.FROST ? Roles.Role.FROSTLORD
                : kind == Nights.Kind.THIEVES ? Roles.Role.CHIEF
                : kind == Nights.Kind.SPIDER ? Roles.Role.MATRIARCH : null;
        if (c.nightBosses && wanted != null && !players.isEmpty()
                && !Store.get("foe.day", "").equals(Long.toString(day))) {
            Mob boss = create(level, players.get(level.getRandom().nextInt(players.size())), wanted);
            if (boss != null) {
                Store.set("foe.day", day);
                track(level, boss, kind.name());
            }
        }

        // босс кошмарной луны приходит не сразу, чтобы игроки успели подготовиться
        var n = TacticalConfig.get().nightmare;
        nightmareSeconds = BloodMoon.nightmare() ? nightmareSeconds + 1 : 0;
        boolean alive = NIGHTMARE_NIGHT.equals(Store.get("foe.night", "")) && !Store.get("foe.boss", "").isEmpty();
        if (n.boss && BloodMoon.nightmare() && nightmareSeconds >= n.bossDelaySeconds && !alive && !players.isEmpty()
                && !Store.get("foe.nightmareDay", "").equals(Long.toString(day))) {
            Mob boss = create(level, players.get(level.getRandom().nextInt(players.size())), Roles.Role.NIGHTMARE);
            if (boss != null) {
                Store.set("foe.nightmareDay", day);
                track(level, boss, NIGHTMARE_NIGHT);
            }
        }
        updateBar(level, kind);

        if (c.newFoes && server.getTickCount() % 200 == 0 && tod >= 14000 && tod < 22000 && day >= c.graceDays) {
            for (ServerPlayer p : players) {
                if (level.getRandom().nextDouble() >= c.foeChance * Presets.mobs()) continue;
                Roles.Role role = ENEMIES.get(level.getRandom().nextInt(c.arson ? ENEMIES.size() : ENEMIES.size() - 1));
                boolean present = !level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(48.0),
                        m -> m.isAlive() && Roles.is(m, role)).isEmpty();
                if (!present) create(level, p, role);
            }
        }
    }

    private static void updateBar(ServerLevel level, Nights.Kind kind) {
        String id = Store.get("foe.boss", "");
        if (id.isEmpty()) {
            clearBar();
            return;
        }
        UUID uuid = UUID.fromString(id);
        if (!(level.getEntity(uuid) instanceof Mob boss) || !boss.isAlive()) {
            clearBar(); // выгружен или убит
            return;
        }
        String night = Store.get("foe.night", "");
        boolean nightmareBoss = night.equals(NIGHTMARE_NIGHT);
        boolean over = nightmareBoss ? !BloodMoon.nightmare() : !night.isEmpty() && !night.equals(kind.name());
        if (over) { // его ночь кончилась
            if (nightmareBoss) Store.remove("foe.nightmareDay"); // повторный /nightmare снова приведёт босса
            boss.discard();
            Store.remove("foe.boss");
            clearBar();
            return;
        }
        if (bar == null || !uuid.equals(barBoss)) {
            clearBar();
            bar = new ServerBossEvent(UUID.randomUUID(), Component.translatable(Roles.of(boss).title),
                    BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);
            barBoss = uuid;
        }
        bar.setProgress(Mth.clamp(boss.getHealth() / boss.getMaxHealth(), 0.0F, 1.0F));
        for (ServerPlayer p : level.players()) if (!bar.getPlayers().contains(p)) bar.addPlayer(p);
    }

    private static void clearBar() {
        if (bar != null) bar.removeAllPlayers();
        bar = null;
        barBoss = null;
    }

    private static void defeated(Mob boss) {
        if (!(boss.level() instanceof ServerLevel level)) return;
        if (boss.getUUID().toString().equals(Store.get("foe.boss", ""))) {
            Store.remove("foe.boss");
            clearBar();
        }
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || p.isCreative() || p.distanceToSqr(boss) > 4096.0) continue;
            p.sendSystemMessage(Component.translatable("§6%s повержен!", Component.translatable(Roles.of(boss).title)));
            Progression.addTokens(p, 6);
            Loot.giveOneOf(p, "diamond:5,golden_apple:2", "netherite_scrap:2", "*diamond_sword:1,emerald:12",
                    "totem_of_undying:1", "*diamond_chestplate:1");
            NightComboRewards.addBonus(p, 15);
            if (Roles.is(boss, Roles.Role.NIGHTMARE)) { // сверх обычной добычи босса
                Progression.addTokens(p, 10);
                Loot.giveAll(p, "netherite_ingot:1,diamond:8,totem_of_undying:1");
                NightComboRewards.addBonus(p, 25);
            }
        }
    }

    // ------------------------------------------------------------------ способности

    /** Раз в секунду из Roles.tick. */
    static void abilities(Mob mob, ServerLevel level, Roles.Role role) {
        if (!ENEMIES.contains(role) && !BOSSES.contains(role)) return;
        int second = mob.tickCount / 20;
        ServerPlayer target = mob.getTarget() instanceof ServerPlayer p && p.isAlive() ? p : null;
        switch (role) {
            case HOOKMAN -> {
                if (target != null && second % 6 == 0) hook(level, mob, target);
            }
            case BANNER -> {
                if (second % 2 != 0) return;
                for (Mob a : level.getEntitiesOfClass(Mob.class, mob.getBoundingBox().inflate(10.0),
                        m -> m != mob && m.isAlive() && m instanceof Enemy)) {
                    a.addEffect(new MobEffectInstance(MobEffects.SPEED, 60, 0));
                    a.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 60, 0));
                }
            }
            case ARSONIST -> {
                if (second % 2 == 0) burn(level, mob);
            }
            case FROSTLORD -> {
                if (second % 4 == 0) {
                    affect(level, mob, 10.0, new MobEffectInstance(MobEffects.SLOWNESS, 60, 1));
                    level.sendParticles(ParticleTypes.SNOWFLAKE, mob.getX(), mob.getY() + 1.0, mob.getZ(), 60, 3.0, 1.0, 3.0, 0.02);
                }
                if (second % 12 == 0 && target != null) Nights.wave(level, target, mob.blockPosition(), 2, "minecraft:stray");
            }
            case CHIEF -> {
                mob.addEffect(new MobEffectInstance(MobEffects.SPEED, 60, 1));
                if (second % 8 == 0) {
                    affect(level, mob, 6.0, new MobEffectInstance(MobEffects.BLINDNESS, 40, 0));
                    level.sendParticles(ParticleTypes.LARGE_SMOKE, mob.getX(), mob.getY() + 1.0, mob.getZ(), 80, 2.0, 1.0, 2.0, 0.02);
                }
                if (second % 15 == 0 && target != null) {
                    for (Mob m : Nights.wave(level, target, mob.blockPosition(), 2, "minecraft:zombie")) {
                        Roles.apply(m, Roles.Role.THIEF);
                        m.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                        m.addTag(NightExtras.NIGHT_THIEF);
                        MobBrain.of(m).uniqueAnnounced = true;
                        m.setTarget(target);
                    }
                }
            }
            case MATRIARCH -> {
                affect(level, mob, 3.0, new MobEffectInstance(MobEffects.POISON, 40, 0));
                if (second % 8 == 0 && target != null && level.getEntitiesOfClass(Mob.class,
                        mob.getBoundingBox().inflate(16.0), m -> m.isAlive()).size() < 10) {
                    for (int i = 0; i < 2; i++) {
                        Mob child = Nights.spawn(level, "minecraft:cave_spider", mob.blockPosition(), 2, 5, target.blockPosition());
                        if (child != null) child.setTarget(target);
                    }
                }
            }
            case NIGHTMARE -> NightmareBoss.tick(mob, level, target, second);
            default -> { }
        }
    }

    static void affect(ServerLevel level, Mob mob, double radius, MobEffectInstance effect) {
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || p.isCreative() || p.distanceToSqr(mob) > radius * radius) continue;
            p.addEffect(new MobEffectInstance(effect));
        }
    }

    private static void hook(ServerLevel level, Mob mob, ServerPlayer p) {
        double dist = mob.distanceTo(p);
        if (p.isCreative() || p.isSpectator() || dist < 4.0 || dist > 14.0 || !mob.hasLineOfSight(p)) return;
        Vec3 pull = mob.position().subtract(p.position()).multiply(1, 0, 1).normalize().scale(1.1).add(0.0, 0.45, 0.0);
        p.setDeltaMovement(pull);
        p.connection.send(new ClientboundSetEntityMotionPacket(p.getId(), pull)); // движением игрока управляет клиент
        level.playSound(null, p.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 0.5F, 2.0F);
    }

    /** Выжигает по одному соседнему деревянному блоку. Настоящий огонь не ставится, чтобы пожар не расползался. */
    private static void burn(ServerLevel level, Mob mob) {
        if (!TacticalConfig.get().content.arson || !Griefing.allowed(level)) return;
        MobBrain.State st = MobBrain.of(mob);
        if (st.uniqueTimer >= ARSON_LIMIT) return;
        for (BlockPos found : BlockPos.betweenClosed(mob.blockPosition().offset(-1, 0, -1), mob.blockPosition().offset(1, 2, 1))) {
            BlockState state = level.getBlockState(found);
            if (!wooden(state)) continue;
            BlockPos pos = found.immutable();
            st.uniqueTimer++;
            level.sendParticles(ParticleTypes.FLAME, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 30, 0.5, 0.5, 0.5, 0.01);
            Scheduler.runLaterDroppable(level, 30, () -> {
                if (!mob.isAlive() || level.getBlockState(pos) != state) return;
                if (!BlockRestore.record(level, pos, state)) {
                    MineUtil.dropWithChance(level, pos, Block.getDrops(state, level, pos, null));
                }
                level.destroyBlock(pos, false);
            });
            return;
        }
    }

    private static boolean wooden(BlockState s) {
        return s.is(BlockTags.PLANKS) || s.is(BlockTags.WOODEN_STAIRS) || s.is(BlockTags.WOODEN_SLABS)
                || s.is(BlockTags.WOODEN_DOORS) || s.is(BlockTags.WOODEN_FENCES) || s.is(BlockTags.WOODEN_TRAPDOORS);
    }
}
