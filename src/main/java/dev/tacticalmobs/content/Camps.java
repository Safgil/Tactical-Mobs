package dev.tacticalmobs.content;

import dev.tacticalmobs.TacticalMobs;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.util.Griefing;
import dev.tacticalmobs.util.Ids;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Лагеря мобов: растут каждую ночь, пока игрок не сломает бочку в центре. */
public final class Camps {
    private static final int MAX_LEVEL = 5;
    private static final int MAX_CAMPS = 2;
    private static final Map<String, Long> GUARD_COOLDOWN = new HashMap<>();

    private Camps() {}

    public static void register() {
        Threat.register();
        Defense.register();
        Tactics.register();
        ServerTickEvents.END_SERVER_TICK.register(Camps::tick);
    }

    private static void tick(MinecraftServer server) {
        if (server.getTickCount() % 20 != 0) return;
        var c = TacticalConfig.get().content;
        if (!c.camps) return;
        ServerLevel level = server.overworld();
        long time = level.getOverworldClockTime();
        long day = Math.floorDiv(time, 24000L), tod = Math.floorMod(time, 24000L);
        boolean night = tod >= 13000 && tod < 23000;

        for (String key : Store.keys("camp.")) {
            BlockPos at = Store.parsePos(key.substring(5));
            if (at == null) {
                Store.remove(key);
            } else if (level.hasChunkAt(at)) {
                if (level.getBlockState(at).getBlock() != Blocks.BARREL) destroyed(level, key, at);
                else if (night) guard(level, key, at, Math.max(1, Store.getInt(key)));
            }
        }

        if (!night || Store.get("camps.day", "").equals(Long.toString(day)) || level.players().isEmpty()) return;
        Store.set("camps.day", day);
        for (String key : Store.keys("camp.")) grow(level, key);
        if (day >= c.graceDays && Store.keys("camp.").size() < MAX_CAMPS && Griefing.allowed(level)
                && level.getRandom().nextDouble() < c.campChance) {
            ServerPlayer p = level.players().get(level.getRandom().nextInt(level.players().size()));
            if (!p.isSpectator() && !p.isCreative()) spawn(level, p);
        }
    }

    /** Ставит лагерь в 50-80 блоках от игрока. */
    static boolean spawn(ServerLevel level, ServerPlayer p) {
        RandomSource rnd = level.getRandom();
        for (int attempt = 0; attempt < 24; attempt++) {
            double angle = rnd.nextDouble() * Math.PI * 2.0, dist = 50 + rnd.nextDouble() * 30;
            int x = Mth.floor(p.getX() + Math.cos(angle) * dist);
            int z = Mth.floor(p.getZ() + Math.sin(angle) * dist);
            if (!level.hasChunkAt(new BlockPos(x - 6, 0, z - 6)) || !level.hasChunkAt(new BlockPos(x + 6, 0, z + 6))
                    || !level.hasChunkAt(new BlockPos(x - 6, 0, z + 6)) || !level.hasChunkAt(new BlockPos(x + 6, 0, z - 6))
                    || nearHome(x, z)) continue;
            BlockPos center = surface(level, x, z);
            if (!flat(level, center)) continue;
            Store.set("camp." + Store.pos(center), 1);
            build(level, center, 1);
            for (ServerPlayer o : level.players()) {
                o.sendSystemMessage(Component.translatable("§cМобы разбили лагерь: %s %s %s. Сломай бочку, пока он не разросся.", x, center.getY(), z));
            }
            return true;
        }
        return false;
    }

    /** Команда оператора: /camp */
    static void command(ServerPlayer p) {
        if (!(p.level() instanceof ServerLevel level) || level != level.getServer().overworld()) return;
        if (!TacticalConfig.get().content.camps || !Griefing.allowed(level) || !spawn(level, p)) {
            p.sendSystemMessage(Component.translatable("Лагерь не поставить: выключено или нет ровного свободного места."));
        }
    }

    private static boolean nearHome(int x, int z) {
        for (String prefix : new String[]{"bed.", "heart.", "camp."}) {
            for (String key : Store.keys(prefix)) {
                BlockPos at = Store.parsePos(prefix.equals("camp.") ? key.substring(5) : Store.get(key, ""));
                if (at != null && Math.hypot(at.getX() - x, at.getZ() - z) < 48) return true;
            }
        }
        return false;
    }

    private static BlockPos surface(ServerLevel level, int x, int z) {
        return new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
    }

    private static boolean flat(ServerLevel level, BlockPos center) {
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                BlockPos top = surface(level, center.getX() + dx, center.getZ() + dz);
                BlockState ground = level.getBlockState(top.below());
                if (Math.abs(top.getY() - center.getY()) > 1 || !ground.getFluidState().isEmpty()
                        || ground.hasBlockEntity() || !level.getBlockState(top).canBeReplaced()) return false;
            }
        }
        return true;
    }

    private static void set(ServerLevel level, BlockPos pos, String id) {
        if (!level.getBlockState(pos).canBeReplaced()) return; // чужие блоки не трогаем
        Block block = BuiltInRegistries.BLOCK.getOptional(Ids.parse("minecraft:" + id)).orElse(null);
        if (block != null) level.setBlock(pos, block.defaultBlockState(), 3);
    }

    /** Достраивает то, что полагается этому уровню. */
    private static void build(ServerLevel level, BlockPos center, int size) {
        int x = center.getX(), z = center.getZ();
        if (size == 1) {
            level.setBlock(center, Blocks.BARREL.defaultBlockState(), 3);
            set(level, surface(level, x + 2, z), "campfire");
        } else if (size <= 4) { // по палатке за ночь
            int[][] corner = {{-4, -4}, {4, -4}, {-4, 4}};
            int tx = x + corner[size - 2][0], tz = z + corner[size - 2][1];
            BlockPos base = surface(level, tx, tz);
            set(level, base.offset(-1, 0, 0), "oak_fence");
            set(level, base.offset(1, 0, 0), "oak_fence");
            for (int dx = -1; dx <= 1; dx++) set(level, base.offset(dx, 1, 0), "black_wool");
        } else {
            for (int i = -5; i <= 5; i++) { // частокол с проходами посередине
                if (Math.abs(i) <= 1) continue;
                set(level, surface(level, x + i, z - 5), "oak_fence");
                set(level, surface(level, x + i, z + 5), "oak_fence");
                set(level, surface(level, x - 5, z + i), "oak_fence");
                set(level, surface(level, x + 5, z + i), "oak_fence");
            }
        }
    }

    private static void grow(ServerLevel level, String key) {
        BlockPos at = Store.parsePos(key.substring(5));
        if (at == null) return;
        int size = Math.max(1, Store.getInt(key));
        if (!level.hasChunkAt(at)) return; // растёт, только пока местность загружена
        if (size < MAX_LEVEL && Griefing.allowed(level)) {
            size++;
            Store.set(key, size);
            build(level, at, size);
        }
        // большой лагерь посылает отряд к ближайшему игроку
        if (size < 3) return;
        long day = Math.floorDiv(level.getOverworldClockTime(), 24000L);
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || p.isCreative() || p.blockPosition().distSqr(at) > 160 * 160) continue;
            if (Nights.raided(p, day)) continue; // не больше одного отряда за ночь
            List<Mob> mobs = Nights.wave(level, p, p.blockPosition(), size, "minecraft:zombie", "minecraft:skeleton",
                    "minecraft:spider");
            if (mobs.isEmpty()) continue;
            for (Mob m : mobs) m.setTarget(p);
            Nights.markRaided(p, day);
            p.sendSystemMessage(Component.translatable("§cИз лагеря вышел отряд."));
            break;
        }
    }

    private static void guard(ServerLevel level, String key, BlockPos at, int size) {
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || p.isCreative() || p.blockPosition().distSqr(at) > 32 * 32) continue;
            long now = level.getGameTime();
            if (now < GUARD_COOLDOWN.getOrDefault(key, 0L) && GUARD_COOLDOWN.get(key) - now <= 1200) return;
            GUARD_COOLDOWN.put(key, now + 1200);
            for (Mob m : Nights.wave(level, p, at, 1 + size, "minecraft:zombie", "minecraft:skeleton")) m.setTarget(p);
            return;
        }
    }

    private static void destroyed(ServerLevel level, String key, BlockPos at) {
        int size = Math.max(1, Store.getInt(key));
        Store.remove(key);
        GUARD_COOLDOWN.remove(key);
        Threat.campDestroyed(level, at, size);
        Campaign.campDestroyed();
        String table = size <= 2 ? "small" : size <= 4 ? "medium" : "large";
        // награда: на месте лагерной бочки появляется новая, с добычей
        BlockPos reward = at;
        if (level.getBlockState(reward).canBeReplaced()) {
            level.setBlock(reward, Blocks.BARREL.defaultBlockState(), 3);
            RandomizableContainer.setBlockEntityLootTable(level, level.getRandom(), reward,
                    ResourceKey.create(Registries.LOOT_TABLE, Ids.of(TacticalMobs.MOD_ID,
                            table.equals("large") ? "chests/camp/large" : "chests/meteorite/" + table)));
        }
        for (ServerPlayer p : level.players()) {
            p.sendSystemMessage(Component.translatable("§aЛагерь мобов уровня %s разрушен!", size));
        }
    }
}
