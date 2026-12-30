package dev.tacticalmobs.content;

import dev.tacticalmobs.TacticalMobs;
import dev.tacticalmobs.ai.MobBrain;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.event.BloodMoon;
import dev.tacticalmobs.event.NightComboRewards;
import dev.tacticalmobs.noise.NoiseManager;
import dev.tacticalmobs.util.Ids;
import dev.tacticalmobs.util.MobUtil;
import dev.tacticalmobs.util.Scheduler;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Особые ночи и босс кровавой луны. Поведение ночей 2.5.0 вынесено в NightExtras. */
public final class Nights {
    public enum Kind {
        NONE("", ""),
        SIEGE("Ночь осады", "Враги идут к вашей кровати. Три волны!"),
        FOG("Туманная ночь", "Туман сгущается. Они вас слышат."),
        STORM("Грозовая ночь", "Гремит гром. Шагов почти не слышно."),
        SPIDER("Паучье гнездо", "Отовсюду слышен шорох лапок."),
        END("Ночь Края", "Воздух дрожит. Эндермены пробуждаются."),
        GOLD("Золотая ночь", "Где-то бегают курьеры с добычей."),
        UNDERMINE("Подкоп", "Под ногами стучат кирки."),
        ECLIPSE("Затмение", "Они идут гасить свет. Запасайся факелами."),
        JUMPERS("Ночь прыгунов", "Стены их не удержат."),
        TITANS("Ночь титанов", "Земля дрожит от тяжёлых шагов."),
        THIEVES("Ночь воров", "Крепче держи вещи."),
        SILENT("Тихая ночь", "Слишком тихо. Оглядывайся."),
        FROST("Мороз", "Идут зимогоры. Держись у огня."),
        METEORS("Звездопад", "Спокойная ночь. Лови добычу с неба.");

        public final String title;
        final String start;

        Kind(String title, String start) {
            this.title = title;
            this.start = start;
        }
    }

    private static final long DAY = 24000L;

    private static Kind active = Kind.NONE;
    private static Kind forced = Kind.NONE;
    private static long forcedDay;
    private static long stoppedDay = Long.MIN_VALUE; // ночь, отменённая командой /night stop
    private static long lastTod;
    private static long duskDay = -1;
    private static ServerBossEvent bar;

    private static Mob boss;
    private static ServerBossEvent bossBar;

    private static final Set<UUID> DIED = new HashSet<>();
    private static final Map<UUID, Integer> KILLS = new HashMap<>();

    private Nights() {}

    public static Kind active() {
        return active;
    }

    /** Тип особой ночи для номера дня: считается от сида, сохранять не нужно. */
    static Kind kindFor(ServerLevel level, long day) {
        var c = TacticalConfig.get().content;
        if (!c.specialNights || day < c.graceDays || BloodMoon.isBloodDay(level, day)) return Kind.NONE;
        long h = (day + 104729L) * 0x9E3779B97F4A7C15L ^ level.getSeed();
        h ^= h >>> 33;
        h *= 0xC4CEB9FE1A85EC53L;
        h ^= h >>> 33;
        double r = (h >>> 11) * 0x1.0p-53;
        double[] chances = {c.siegeChance, c.fogChance, c.stormChance, c.spiderChance, c.endChance, c.goldChance,
                c.undermineChance, c.eclipseChance, c.jumpersChance, c.titansChance, c.thievesChance,
                c.silentChance, c.frostChance, c.meteorsChance}; // порядок как в Kind
        double sum = 0;
        for (int i = 0; i < chances.length; i++) {
            sum += chances[i] * Presets.nights();
            if (r < sum) return Kind.values()[i + 1];
        }
        return Kind.NONE;
    }

    /** /night: принудительно включает ночь до следующего утра. NONE отменяет. */
    static void force(MinecraftServer server, Kind kind) {
        forced = kind;
        forcedDay = Math.floorDiv(server.overworld().getOverworldClockTime(), DAY);
        stoppedDay = kind == Kind.NONE ? forcedDay : Long.MIN_VALUE;
        Store.remove("night.titans"); // повторный /night titans снова приводит титанов
        Store.remove("night.waves"); // и волны осады начинаются заново
        NightPresence.clear("special");
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(Nights::tick);
        // мир мог не успеть сохраниться после победы: убитый босс из старого сохранения убирается
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity instanceof Mob m && !Store.get("dead." + m.getUUID(), "").isEmpty()) {
                Scheduler.runLater(level, 1, m::discard);
            }
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayer p) {
                DIED.add(p.getUUID());
                return;
            }
            if (!(entity instanceof Mob m) || !(m instanceof Enemy)) return;
            if (Roles.is(m, Roles.Role.BOSS) || Foes.isBoss(m) || NightExtras.hasTag(m, NightExtras.TITAN)
                    || m.getUUID().toString().equals(Store.get("campaign.lord", ""))) {
                Store.set("dead." + m.getUUID(), 1);
                Store.save();
            }
            if (source.getEntity() instanceof ServerPlayer p) KILLS.merge(p.getUUID(), 1, Integer::sum);
            if (Roles.is(m, Roles.Role.BOSS)) bossKilled(m);
            if (Roles.is(m, Roles.Role.COURIER) && source.getEntity() instanceof ServerPlayer p && !p.isCreative()) {
                courierBag(p);
            }
            if (NightExtras.hasTag(m, NightExtras.TITAN) && source.getEntity() instanceof ServerPlayer p && !p.isCreative()) {
                Loot.giveOneOf(p, "diamond:3", "netherite_scrap:1", "*diamond_axe:1", "emerald:10,enchanted_book:1");
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            active = Kind.NONE;
            forced = Kind.NONE;
            stoppedDay = Long.MIN_VALUE;
            bar = null;
            bossBar = null;
            boss = null;
            duskDay = -1;
            DIED.clear();
            KILLS.clear();
            NightExtras.reset();
            NoiseManager.hearingScale(1.0);
        });
    }

    private static void tick(MinecraftServer server) {
        if (server.getTickCount() % 20 != 0) return;
        ServerLevel level = server.overworld();
        if (level == null) return;
        long time = level.getOverworldClockTime();
        long day = Math.floorDiv(time, DAY);
        long tod = Math.floorMod(time, DAY);
        boolean night = tod >= 13000 && tod < 23000;
        if (forced != Kind.NONE && (day != forcedDay || (!night && lastTod >= 22500))) forced = Kind.NONE;

        Kind want = Kind.NONE;
        if (forced != Kind.NONE) want = forced;
        else if (night && !BloodMoon.active() && day != stoppedDay && !Campaign.siegeDay(day)) want = kindFor(level, day);

        if (tod >= 12000 && tod < 13000 && day != duskDay && day != stoppedDay && kindFor(level, day) == Kind.SIEGE
                && !Campaign.siegeDay(day)) {
            duskDay = day;
            say(server, Component.translatable("§6Приближается осада. Готовьте оборону!"));
        }
        if (want != active) {
            if (active != Kind.NONE) end(server, level, !night && lastTod >= 22500);
            if (want != Kind.NONE) begin(server, level, want);
        }
        if (night) lastTod = tod;
        else lastTod = 0;

        if (active != Kind.NONE) {
            NightPresence.tick("special", level, day, tod);
            during(server, level, day, tod);
        }
        tickBoss(level, tod, night);
    }

    private static void begin(MinecraftServer server, ServerLevel level, Kind kind) {
        active = kind;
        DIED.clear();
        bar = new ServerBossEvent(UUID.randomUUID(), Component.translatable(kind.title),
                BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.PROGRESS);
        say(server, Component.translatable("§e%s. %s", Component.translatable(kind.title), Component.translatable(kind.start)));
        NoiseManager.hearingScale(kind == Kind.FOG ? 2.0 : kind == Kind.STORM ? 0.4 : 1.0);
        if (kind == Kind.STORM) command(server, "weather thunder 600s");
    }

    private static void end(MinecraftServer server, ServerLevel level, boolean natural) {
        Kind was = active;
        active = Kind.NONE;
        NoiseManager.hearingScale(1.0);
        if (bar != null) bar.removeAllPlayers();
        bar = null;
        if (was == Kind.FOG) {
            var id = Ids.of(TacticalMobs.MOD_ID, "fog_sight");
            for (Entity e : level.getAllEntities()) {
                if (!(e instanceof Mob m)) continue;
                AttributeInstance range = m.getAttribute(Attributes.FOLLOW_RANGE);
                if (range != null && range.hasModifier(id)) range.removeModifier(id);
            }
        }
        if (was == Kind.STORM) command(server, "weather clear");
        NightExtras.end(level, was);
        say(server, Component.translatable("§7%s закончилась.", Component.translatable(was.title)));
        Store.remove("night.waves");
        if (!natural) {
            NightPresence.clear("special");
            return;
        }
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || p.isCreative() || DIED.contains(p.getUUID())) continue;
            if (!NightPresence.enough("special", p)) {
                p.sendSystemMessage(Component.translatable("§7Вы пропустили большую часть ночи: награды нет."));
                continue;
            }
            Loot.giveOneOf(p, switch (was) {
                case SIEGE -> new String[]{"emerald:8,iron_ingot:10,golden_apple:2", "*iron_chestplate:1,arrow:32", "diamond:2,cooked_beef:12"};
                case FOG -> new String[]{"ender_pearl:4,experience_bottle:8", "spyglass:1,golden_carrot:10", "*bow:1,spectral_arrow:16"};
                case STORM -> new String[]{"gunpowder:12,tnt:3", "copper_ingot:24,experience_bottle:8", "*crossbow:1,arrow:24"};
                case SPIDER -> new String[]{"string:20,golden_carrot:8", "spider_eye:8,golden_apple:2", "*iron_sword:1,experience_bottle:6"};
                case END -> new String[]{"ender_pearl:8", "ender_chest:1,experience_bottle:8", "*iron_pickaxe:1,ender_pearl:3"};
                case GOLD -> new String[]{"gold_ingot:14,emerald:6", "golden_apple:3,golden_carrot:12", "saddle:1,name_tag:1,emerald:10"};
                case UNDERMINE -> new String[]{"iron_ingot:20,emerald:4", "*iron_pickaxe:1,diamond:1", "obsidian:8,torch:32"};
                case ECLIPSE -> new String[]{"torch:64,glowstone:8", "lantern:8,experience_bottle:8", "golden_carrot:12,emerald:6"};
                case JUMPERS -> new String[]{"arrow:48,emerald:6", "*bow:1,spectral_arrow:16", "golden_apple:2,slime_ball:8"};
                case TITANS -> new String[]{"iron_block:3,golden_apple:2", "diamond:3", "netherite_scrap:1,emerald:8"};
                case THIEVES -> new String[]{"emerald:12", "gold_ingot:10,name_tag:1", "diamond:2"};
                case SILENT -> new String[]{"bell:1,emerald:6", "spyglass:1,golden_carrot:8", "ender_pearl:5"};
                case FROST -> new String[]{"campfire:2,cooked_beef:16", "leather_boots:1,experience_bottle:8", "diamond:2,arrow:24"};
                case METEORS -> new String[]{"experience_bottle:6", "glowstone_dust:12", "amethyst_shard:8"};
                case NONE -> new String[]{""};
            });
            boolean bedSafe = was == Kind.SIEGE && bedOf(level, p) != null;
            if (bedSafe) Loot.giveOneOf(p, "diamond:4,enchanted_book:1", "*diamond_pickaxe:1,diamond:2", "totem_of_undying:1,emerald:12");
            Contracts.nightSurvived(p, was.name().toLowerCase(java.util.Locale.ROOT), bedSafe);
        }
        NightPresence.clear("special"); // после наград: перемотка на тот же день не должна видеть старый счёт
    }

    private static void during(MinecraftServer server, ServerLevel level, long day, long tod) {
        int tick = server.getTickCount();
        if (bar != null) {
            bar.setProgress(Mth.clamp(1.0F - (tod - 13000) / 10000.0F, 0.0F, 1.0F));
            for (ServerPlayer p : level.players()) if (!bar.getPlayers().contains(p)) bar.addPlayer(p);
            for (ServerPlayer p : new ArrayList<>(bar.getPlayers())) if (p.level() != level) bar.removePlayer(p);
        }
        // спать нельзя
        for (ServerPlayer p : level.players()) {
            if (!p.isSleeping()) continue;
            p.stopSleepInBed(true, true);
            p.sendSystemMessage(Component.translatable("Сейчас не до сна: %s.", Component.translatable(active.title)));
        }
        RandomSource rnd = level.getRandom();
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || p.isCreative()) continue;
            switch (active) {
                case FOG -> {
                    if (tick % 100 == 0 && level.canSeeSky(p.blockPosition())) {
                        p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 80, 0, false, false));
                    }
                    shortSight(level, p);
                }
                case STORM -> {
                    if (tick % 600 == 0 && roomForStormCreeper(level, p)) {
                        BlockPos at = spot(level, EntityTypeIds.of("minecraft:creeper"), p.blockPosition(), 24, 36);
                        if (at != null) command(server, "summon minecraft:creeper " + at.getX() + " " + at.getY() + " " + at.getZ() + " {powered:1b}");
                    }
                }
                case SPIDER -> {
                    if (tick % 200 == 0) wave(level, p, p.blockPosition(), 3, "minecraft:spider", "minecraft:cave_spider");
                }
                case END -> {
                    if (tick % 300 == 0) wave(level, p, p.blockPosition(), 2, "minecraft:enderman");
                }
                case GOLD -> {
                    if (tick % 1200 == 0) {
                        Mob courier = spawn(level, "minecraft:zombie", p.blockPosition(), 18, 28, p.blockPosition());
                        if (courier != null) {
                            Roles.apply(courier, Roles.Role.COURIER);
                            wave(level, p, courier.blockPosition(), 3, "minecraft:zombie", "minecraft:skeleton");
                        }
                    }
                }
                default -> NightExtras.during(level, p, active, tick, day, tod, forced != Kind.NONE);
            }
        }
        if (active == Kind.SIEGE) {
            long[] times = {14000, 17000, 20000};
            // номер волны хранится в данных мира: после перезапуска пройденные волны не повторяются
            String[] saved = Store.get("night.waves", "").split("/");
            int waves = saved.length == 2 && saved[0].equals(Long.toString(day)) ? Integer.parseInt(saved[1]) : 0;
            if (waves < times.length && tod >= times[waves]) {
                Store.set("night.waves", day + "/" + (waves + 1));
                siegeWave(level, waves + 1);
            }
        }
    }

    /** Заряженных криперов в грозу не копим: не больше 3 криперов рядом и общий предел мобов. */
    private static boolean roomForStormCreeper(ServerLevel level, ServerPlayer p) {
        var near = level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(48.0),
                m -> m instanceof Enemy && m.isAlive());
        if (near.size() >= TacticalConfig.get().content.maxMobsNearPlayer) return false;
        return near.stream().filter(m -> MobUtil.isType(m, "minecraft:creeper")).count() < 3;
    }

    private static void shortSight(ServerLevel level, ServerPlayer p) {
        var id = Ids.of(TacticalMobs.MOD_ID, "fog_sight");
        for (Mob m : level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(48.0), m -> m instanceof Enemy)) {
            AttributeInstance range = m.getAttribute(Attributes.FOLLOW_RANGE);
            if (range != null && !range.hasModifier(id)) {
                range.addTransientModifier(new AttributeModifier(id, -0.65, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
        }
    }

    private static BlockPos bedOf(ServerLevel level, ServerPlayer p) {
        BlockPos bed = Store.parsePos(Store.get("bed." + p.getUUID(), ""));
        if (bed == null || !level.hasChunkAt(bed)) return null;
        return level.getBlockState(bed).getBlock() instanceof BedBlock ? bed : null;
    }

    private static void siegeWave(ServerLevel level, int number) {
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || p.isCreative()) continue;
            BlockPos bed = bedOf(level, p);
            BlockPos target = bed != null ? bed : p.blockPosition();
            p.sendSystemMessage(Component.translatable("§cОсада: волна %s из 3!", number));
            wave(level, p, target, 3 + number * 2, "minecraft:zombie", "minecraft:skeleton", "minecraft:husk", "minecraft:spider");
            Mob shield = spawn(level, "minecraft:zombie", target, 24, 32, target);
            if (shield != null) Roles.apply(shield, Roles.Role.SHIELD);
            if (number >= 2) {
                Mob special = spawn(level, "minecraft:zombie", target, 24, 32, target);
                if (special != null) Roles.apply(special, number == 2 ? Roles.Role.SHAMAN : Roles.Role.COMMANDER);
            }
        }
    }

    // ------------------------------------------------------------------ босс кровавой луны

    private static void tickBoss(ServerLevel level, long tod, boolean night) {
        var c = TacticalConfig.get().content;
        // после перезапуска или выгрузки чанка находим того же босса
        String savedId = Store.get("bloodboss.id", "");
        if ((boss == null || !boss.isAlive()) && !savedId.isEmpty()
                && level.getEntity(UUID.fromString(savedId)) instanceof Mob found && found.isAlive()) {
            boss = found;
        }
        if (!BloodMoon.active()) {
            Store.remove("bloodboss.done");
            Store.remove("bloodboss.called");
            KILLS.clear();
        } else if (c.bloodBoss && Store.get("bloodboss.done", "").isEmpty() && boss == null && night && tod >= 19000) {
            for (ServerPlayer p : level.players()) {
                if (p.isSpectator() || p.isCreative() || KILLS.getOrDefault(p.getUUID(), 0) < c.bossKillsRequired) continue;
                Mob m = spawn(level, "minecraft:zombie", p.blockPosition(), 20, 28, p.blockPosition());
                if (m == null) continue;
                Roles.apply(m, Roles.Role.BOSS);
                boss = m;
                Store.set("bloodboss.id", m.getUUID());
                Store.set("bloodboss.done", true);
                say(level.getServer(), Component.translatable("§5%s явился!", Component.translatable(Roles.Role.BOSS.title)));
                wave(level, p, m.blockPosition(), 4, "minecraft:zombie", "minecraft:skeleton");
                break;
            }
        }
        if (boss == null) return;
        if (!boss.isAlive()) { // убит или выгружен
            if (bossBar != null) bossBar.removeAllPlayers();
            boss = null;
            return;
        }
        if (!BloodMoon.active()) { // днём полосу не показываем
            if (bossBar != null) bossBar.removeAllPlayers();
            return;
        }
        if (bossBar == null) {
            bossBar = new ServerBossEvent(UUID.randomUUID(), Component.translatable(Roles.Role.BOSS.title),
                    BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);
        }
        float health = boss.getHealth() / boss.getMaxHealth();
        bossBar.setProgress(Mth.clamp(health, 0.0F, 1.0F));
        for (ServerPlayer p : level.players()) if (!bossBar.getPlayers().contains(p)) bossBar.addPlayer(p);
        if (Store.get("bloodboss.called", "").isEmpty() && health < 0.5F) {
            Store.set("bloodboss.called", true);
            for (ServerPlayer p : level.players()) {
                if (p.distanceToSqr(boss) > 2304.0) continue;
                wave(level, p, boss.blockPosition(), 4, "minecraft:zombie", "minecraft:skeleton", "minecraft:spider");
                break;
            }
        }
    }

    /** Обычная часть мешка курьера: выпадает один из этих наборов. */
    private static final String[] COURIER_GOODS = {
            "diamond:2", "iron_ingot:12,copper_ingot:16", "redstone:24,lapis_lazuli:16", // руда
            "golden_carrot:10", "cooked_beef:12,pumpkin_pie:4", "honey_bottle:4,cake:1", // припасы
            "ender_pearl:4", "arrow:32,spectral_arrow:16", "tnt:4,gunpowder:8", "firework_rocket:16", // походное
            "potion/healing:2", "potion/swiftness:1,potion/strength:1", "splash/healing:2", // зелья
            "experience_bottle:12", "name_tag:2", "saddle:1,lead:3", "spyglass:1,compass:1", "slime_ball:10,quartz:24",
            "*iron_sword:1", "*bow:1", "*crossbow:1", "*iron_chestplate:1", "*fishing_rod:1"};

    /** Редкая часть (10%). */
    private static final String[] COURIER_RARE = {
            "enchanted_book:2", "totem_of_undying:1", "netherite_scrap:2", "*diamond_pickaxe:1", "*diamond_sword:1",
            "shulker_shell:2", "diamond_horse_armor:1", "trident:1", "music_disc_pigstep:1"};

    /** Мешок курьера: золото и изумруды, два разных набора, изредка редкость или особый предмет. */
    private static void courierBag(ServerPlayer p) {
        var rnd = p.getRandom();
        p.sendSystemMessage(Component.translatable("§6Мешок курьера твой!"));
        Loot.giveAll(p, "gold_ingot:" + (3 + rnd.nextInt(4)) + ",emerald:" + (2 + rnd.nextInt(3)));
        int first = rnd.nextInt(COURIER_GOODS.length);
        int second = (first + 1 + rnd.nextInt(COURIER_GOODS.length - 1)) % COURIER_GOODS.length;
        Loot.giveAll(p, COURIER_GOODS[first]);
        Loot.giveAll(p, COURIER_GOODS[second]);
        if (rnd.nextInt(10) == 0) Loot.giveOneOf(p, COURIER_RARE);
        if (rnd.nextInt(25) == 0) {
            String[] relics = {"magnet", "grapple", "phoenix_feather", "lucky_coin", "endless_loaf", "venom_fang"};
            p.sendSystemMessage(Component.translatable("§dНа дне мешка что-то необычное!"));
            Crafts.reward(p, relics[rnd.nextInt(relics.length)]);
        }
    }

    private static void bossKilled(Mob m) {
        if (!(m.level() instanceof ServerLevel level)) return;
        if (bossBar != null) bossBar.removeAllPlayers();
        boss = null;
        Store.remove("bloodboss.id");
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || p.isCreative() || p.distanceToSqr(m) > 2304.0) continue;
            p.sendSystemMessage(Component.translatable("§6%s повержен!", Component.translatable(Roles.Role.BOSS.title)));
            Loot.giveAll(p, "diamond:6,enchanted_book:1");
            Loot.giveOneOf(p, "*diamond_sword:1", "*diamond_chestplate:1", "trident:1", "netherite_scrap:2");
            NightComboRewards.addBonus(p, 20);
            String key = "rec." + p.getUUID();
            Store.set(key + ".name", p.getName().getString());
            Store.set(key + ".boss", Store.getInt(key + ".boss") + 1);
        }
    }

    // ------------------------------------------------------------------ спавн

    /** Точка спавна в кольце min..max вокруг центра или null. */
    private static BlockPos spot(ServerLevel level, EntityType<?> type, BlockPos center, int min, int max) {
        if (type == null) return null;
        RandomSource rnd = level.getRandom();
        for (int i = 0; i < 12; i++) {
            double a = rnd.nextDouble() * Math.PI * 2.0;
            double d = min + rnd.nextDouble() * (max - min);
            int x = Mth.floor(center.getX() + Math.cos(a) * d);
            int z = Mth.floor(center.getZ() + Math.sin(a) * d);
            if (!level.hasChunkAt(new BlockPos(x, center.getY(), z))) continue;
            BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
            if (SpawnPlacements.isSpawnPositionOk(type, level, pos)) return pos;
        }
        return null;
    }

    static Mob spawn(ServerLevel level, String id, BlockPos center, int min, int max, BlockPos goal) {
        if (level.getDifficulty() == Difficulty.PEACEFUL) return null;
        EntityType<?> type = EntityTypeIds.of(id);
        BlockPos pos = spot(level, type, center, min, max);
        if (pos == null) return null;
        Entity e = type.spawn(level, pos, EntitySpawnReason.EVENT);
        if (!(e instanceof Mob m)) return null;
        MobBrain.State st = MobBrain.of(m);
        st.investigatePos = Vec3.atCenterOf(goal);
        st.investigateUntil = level.getGameTime() + 1200;
        return m;
    }

    /** Приходил ли уже этой ночью к игроку ночной отряд (угроза, ответ на тактику или лагерь). */
    static boolean raided(ServerPlayer p, long day) {
        return Store.get("raid.day." + p.getUUID(), "").equals(Long.toString(day));
    }

    static void markRaided(ServerPlayer p, long day) {
        Store.set("raid.day." + p.getUUID(), day);
    }

    static List<Mob> wave(ServerLevel level, ServerPlayer p, BlockPos center, int count, String... ids) {
        int near = level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(48.0),
                m -> m instanceof Enemy && m.isAlive()).size();
        int want = (int) Math.max(1, Math.round(count * Presets.mobs()));
        want = Math.min(want, TacticalConfig.get().content.maxMobsNearPlayer - near);
        List<Mob> out = new ArrayList<>();
        for (int i = 0; i < want; i++) {
            Mob m = spawn(level, ids[level.getRandom().nextInt(ids.length)], center, 20, 32, center);
            if (m != null) out.add(m);
        }
        return out;
    }

    private static final class EntityTypeIds {
        static EntityType<?> of(String id) {
            return BuiltInRegistries.ENTITY_TYPE.getOptional(Ids.parse(id)).orElse(null);
        }
    }

    private static void say(MinecraftServer server, Component text) {
        server.getPlayerList().broadcastSystemMessage(text, false);
    }

    private static void command(MinecraftServer server, String text) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), text);
    }
}
