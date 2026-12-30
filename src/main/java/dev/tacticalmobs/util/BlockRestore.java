package dev.tacticalmobs.util;

import dev.tacticalmobs.util.Lang;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import dev.tacticalmobs.TacticalMobs;
import net.minecraft.world.level.storage.LevelResource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import dev.tacticalmobs.config.TacticalConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Восстановление блоков, сломанных мобами (restore.enabled). Блок возвращается через restore.delaySeconds,
 * если на его месте пусто (игрок ничего не поставил) и в клетке нет существ. Хранится в памяти:
 * при штатной остановке сервера всё возвращается сразу. Блоки с данными (сундуки) не трогаем.
 */
public final class BlockRestore {
    private BlockRestore() {}

    /** upper не null для двухблочных предметов (двери, высокие растения). */
    private record Entry(BlockPos pos, BlockState state, BlockState upper, long due) {}

    private static final Map<ResourceKey<Level>, List<Entry>> ENTRIES = new HashMap<>();
    private static boolean dirty;
    private static boolean readOnly; // файл повреждён и копию сделать не вышло

    /** Для верхней половины двухблочного предмета возвращает позицию нижней, иначе саму позицию. */
    public static BlockPos lowerHalf(ServerLevel level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        if (s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                && s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER
                && level.getBlockState(pos.below()).is(s.getBlock())) {
            return pos.below();
        }
        return pos;
    }

    /** true, если блок запланирован к восстановлению. */
    public static boolean record(ServerLevel level, BlockPos pos, BlockState state) {
        if (!state.isAir()) dev.tacticalmobs.content.NightReport.blockBroken();
        var cfg = TacticalConfig.get().restore;
        if (!cfg.enabled || state.isAir() || state.hasBlockEntity()) return false;
        if (cfg.chance < 1.0 && level.getRandom().nextDouble() >= cfg.chance) return false; // восстанавливается только часть блоков
        List<Entry> list = ENTRIES.computeIfAbsent(level.dimension(), k -> new ArrayList<>());
        if (list.size() >= cfg.maxEntries) return false;

        BlockState upper = null;
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            BlockState above = level.getBlockState(pos.above());
            if (above.is(state.getBlock())) upper = above;
        }
        list.add(new Entry(pos.immutable(), state, upper, level.getGameTime() + cfg.delaySeconds * 20L));
        dirty = true;
        return true;
    }

    public static void tick(MinecraftServer server) {
        if (dirty && server.getTickCount() % 100 == 0) save(server);
        if (ENTRIES.isEmpty() || server.getTickCount() % 20 != 0) return;
        for (Map.Entry<ResourceKey<Level>, List<Entry>> e : ENTRIES.entrySet()) {
            ServerLevel level = server.getLevel(e.getKey());
            if (level == null) continue;
            long now = level.getGameTime();
            e.getValue().removeIf(en -> {
                if (en.due() > now) return false;
                if (!level.hasChunkAt(en.pos())) return false; // чанк не загружен: подождём
                boolean done = restore(level, en, false);
                if (done) dirty = true;
                return done;
            });
        }
    }

    /**
     * Перед остановкой сервера возвращает все блоки, даже если в клетке кто-то стоит:
     * очередь хранится только в памяти, и отложенная запись пропала бы навсегда.
     */
    public static void flush(MinecraftServer server) {
        for (Map.Entry<ResourceKey<Level>, List<Entry>> entry : ENTRIES.entrySet()) {
            ServerLevel level = server.getLevel(entry.getKey());
            if (level == null) continue;
            entry.getValue().removeIf(en -> restore(level, en, true));
        }
        save(server);
    }

    /** true, если запись больше не нужна (восстановили или место занято другим блоком). */
    private static boolean restore(ServerLevel level, Entry en, boolean force) {
        if (!level.getBlockState(en.pos()).canBeReplaced()) return true;
        if (en.upper() != null && !level.getBlockState(en.pos().above()).canBeReplaced()) return true;
        AABB box = new AABB(en.pos());
        if (en.upper() != null) box = box.minmax(new AABB(en.pos().above()));
        if (!force && !level.getEntitiesOfClass(LivingEntity.class, box, x -> true).isEmpty()) return false;

        if (en.upper() == null) {
            level.setBlock(en.pos(), en.state(), 3);
        } else { // обе половины без пересчёта формы, иначе первая тут же исчезнет
            int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
            level.setBlock(en.pos(), en.state(), flags);
            level.setBlock(en.pos().above(), en.upper(), flags);
        }
        return true;
    }

    public static void clear() {
        ENTRIES.clear();
        dirty = false;
    }

    // ------------------------------------------------------------------ файл очереди (на случай краша)

    private static final class Saved {
        JsonElement dim, pos, state, upper;
        long due;
    }

    private static Path file(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("tacticalmobs-restore.json");
    }

    private static <T> JsonElement encode(Codec<T> codec, T value) {
        return codec.encodeStart(JsonOps.INSTANCE, value).result().orElse(null);
    }

    private static <T> T decode(Codec<T> codec, JsonElement json) {
        return json == null ? null : codec.parse(JsonOps.INSTANCE, json).result().orElse(null);
    }

    private static void save(MinecraftServer server) {
        if (readOnly) return;
        List<Saved> out = new ArrayList<>();
        ENTRIES.forEach((dim, list) -> {
            for (Entry en : list) {
                Saved s = new Saved();
                s.dim = encode(Level.RESOURCE_KEY_CODEC, dim);
                s.pos = encode(BlockPos.CODEC, en.pos());
                s.state = encode(BlockState.CODEC, en.state());
                s.upper = en.upper() == null ? null : encode(BlockState.CODEC, en.upper());
                s.due = en.due();
                out.add(s);
            }
        });
        try {
            Path target = file(server);
            Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
            Files.writeString(tmp, new Gson().toJson(out));
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            dirty = false;
        } catch (Exception e) {
            TacticalMobs.LOGGER.warn(Lang.t("Не удалось сохранить очередь восстановления: %s", e.toString()));
        }
    }

    public static void load(MinecraftServer server) {
        clear();
        readOnly = false;
        Path source = file(server);
        if (!Files.exists(source)) return;
        try {
            Saved[] saved = new Gson().fromJson(Files.readString(source), Saved[].class);
            if (saved == null) return;
            boolean skipped = false;
            for (Saved s : saved) {
                ResourceKey<Level> dim = decode(Level.RESOURCE_KEY_CODEC, s.dim);
                BlockPos pos = decode(BlockPos.CODEC, s.pos);
                BlockState state = decode(BlockState.CODEC, s.state);
                if (dim == null || pos == null || state == null) {
                    skipped = true;
                    continue;
                }
                ENTRIES.computeIfAbsent(dim, k -> new ArrayList<>())
                        .add(new Entry(pos, state, decode(BlockState.CODEC, s.upper), s.due));
            }
            if (skipped) readOnly = !Backup.copy(source);
        } catch (Exception e) {
            TacticalMobs.LOGGER.warn(Lang.t("Не удалось загрузить очередь восстановления: %s", e.toString()));
            readOnly = !Backup.copy(source);
        }
    }
}
