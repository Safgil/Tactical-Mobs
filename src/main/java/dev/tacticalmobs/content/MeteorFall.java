package dev.tacticalmobs.content;

import dev.tacticalmobs.util.Lang;
import dev.tacticalmobs.TacticalMobs;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.util.Griefing;
import dev.tacticalmobs.util.Ids;
import dev.tacticalmobs.util.Scheduler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.level.levelgen.Heightmap;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Падение настоящих метеоритов: кратер зависит от размера метеорита и его скорости. */
public final class MeteorFall {
    static final String[] SPEED_NAMES = {"slow", "medium", "fast", "max"};
    private static final String[] SPEED_TITLES = {"медленный", "средний", "быстрый", "на максимальной скорости"};
    /** Доля от наибольшего кратера и время полёта в тиках. */
    private static final double[] SPEED_POWER = {0.4, 0.6, 0.8, 1.0};
    private static final int[] FLIGHT = {80, 60, 45, 30};
    /** Поперечник метеоритов 1-10 и наибольший кратер (ширина, глубина) на максимальной скорости. */
    private static final int[] SIZE = {2, 3, 3, 4, 4, 5, 6, 6, 7, 8};
    private static final int[] WIDTH = {8, 15, 15, 22, 22, 29, 36, 36, 43, 50};
    private static final int[] DEPTH = {8, 13, 13, 19, 19, 24, 29, 29, 35, 40};
    private static final int BLOCKS_PER_TICK = 3000;
    private static final int LOWEST = -59;
    private static final int SINK_TICKS = 30, HOLD_TICKS = 20;

    private record Part(int x, int y, int z, String block, String facing, String shape) {}

    private static final List<List<Part>> MODELS = load();
    private static long busyUntil;
    /** Метеорит, который сейчас падает: нужен, чтобы доделать его при остановке сервера. */
    private static Fall pending;

    private enum Result { OK, BUSY, NO_PLACE }

    private static final class Fall {
        final ServerLevel level;
        final BlockPos hit;
        final int number, width, depth;
        final List<int[]> columns = new ArrayList<>();
        int next; // первый ещё не выкопанный столбец

        Fall(ServerLevel level, BlockPos hit, int number, int width, int depth) {
            this.level = level;
            this.hit = hit;
            this.number = number;
            this.width = width;
            this.depth = depth;
            int radius = width / 2;
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) columns.add(new int[]{dx, dz});
            }
        }
    }

    private MeteorFall() {}

    private static List<List<Part>> load() {
        List<List<Part>> out = new ArrayList<>();
        for (int i = 0; i < SIZE.length; i++) out.add(new ArrayList<>());
        try (var in = MeteorFall.class.getResourceAsStream("/tacticalmobs/meteorites.tsv")) {
            if (in != null) {
                for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
                    String[] a = line.strip().split(" ");
                    if (a.length != 7) continue;
                    out.get(Integer.parseInt(a[0]) - 1).add(new Part(Integer.parseInt(a[1]), Integer.parseInt(a[2]),
                            Integer.parseInt(a[3]), a[4], a[5], a[6]));
                }
            }
        } catch (java.io.IOException | RuntimeException e) {
            TacticalMobs.LOGGER.error(Lang.t("Не удалось прочитать модели метеоритов"), e);
        }
        return out;
    }

    private static int roll(double[] weights, int count, RandomSource rnd) {
        double total = 0;
        for (int i = 0; i < Math.min(count, weights.length); i++) total += Math.max(0, weights[i]);
        double x = rnd.nextDouble() * total;
        for (int i = 0; i < Math.min(count, weights.length); i++) {
            x -= Math.max(0, weights[i]);
            if (x < 0) return i;
        }
        return 0;
    }

    /** true, если вместо обычного метеора упал настоящий. */
    static boolean tryFall(ServerLevel level, ServerPlayer p) {
        var c = TacticalConfig.get().content;
        if (!c.meteorCraters || !Griefing.allowed(level) || p.isSpectator()) return false;
        long day = Math.floorDiv(level.getOverworldClockTime(), 24000L);
        int done = Store.get("met.day", "").equals(Long.toString(day)) ? Store.getInt("met.count") : 0;
        if (done >= c.meteorCratersPerNight) return false;
        int number = roll(c.meteorSizeChances, SIZE.length, level.getRandom()) + 1;
        int speed = roll(c.meteorSpeedChances, SPEED_POWER.length, level.getRandom());
        if (fall(level, p, number, speed) != Result.OK) return false;
        Store.set("met.day", day);
        Store.set("met.count", done + 1);
        return true;
    }

    /** /meteor номер скорость: проверка для оператора. */
    static void command(ServerPlayer p, int number, int speed) {
        if (!(p.level() instanceof ServerLevel level) || level != level.getServer().overworld()) return;
        String error = switch (fall(level, p, number, speed)) {
            case OK -> null;
            case BUSY -> "Предыдущий метеорит ещё падает, попробуй через несколько секунд.";
            case NO_PLACE -> "Не нашлось безопасного места (рядом кровать, сердце базы или игроки).";
        };
        if (error != null) p.sendSystemMessage(Component.translatable(error));
    }

    /** Сколько блоков должно остаться между краем кратера и кроватью игрока. */
    private static final int BED_GAP = 20;

    /** Есть ли рядом кровать или сердце базы, записанные модом. */
    private static boolean protectedNear(int x, int z, int craterRadius) {
        for (String prefix : new String[]{"bed.", "heart."}) {
            int limit = craterRadius + (prefix.equals("bed.") ? BED_GAP : 16);
            for (String key : Store.keys(prefix)) {
                BlockPos at = Store.parsePos(Store.get(key, ""));
                if (at != null && Math.hypot(at.getX() - x, at.getZ() - z) <= limit) return true;
            }
        }
        return false;
    }

    private static boolean loaded(ServerLevel level, int x, int y, int z, int radius) {
        for (int dx = -radius; dx <= radius + 15; dx += 16) {
            for (int dz = -radius; dz <= radius + 15; dz += 16) {
                if (!level.hasChunkAt(new BlockPos(x + Math.min(dx, radius), y, z + Math.min(dz, radius)))) return false;
            }
        }
        return true;
    }

    private static Result fall(ServerLevel level, ServerPlayer p, int number, int speed) {
        long now = level.getGameTime();
        if (now < busyUntil && busyUntil - now <= 400) return Result.BUSY; // предыдущий кратер ещё копается
        RandomSource rnd = level.getRandom();
        int width = Math.max(3, (int) Math.round(WIDTH[number - 1] * SPEED_POWER[speed]));
        int depth = Math.max(2, (int) Math.round(DEPTH[number - 1] * SPEED_POWER[speed]));
        int radius = width / 2;
        for (int attempt = 0; attempt < 12; attempt++) {
            double angle = rnd.nextDouble() * Math.PI * 2.0;
            double dist = radius + 16 + rnd.nextDouble() * 20.0;
            int x = Mth.floor(p.getX() + Math.cos(angle) * dist);
            int z = Mth.floor(p.getZ() + Math.sin(angle) * dist);
            if (!loaded(level, x, p.blockPosition().getY(), z, radius + 2) || protectedNear(x, z, radius)) continue;
            if (level.players().stream().anyMatch(o -> Math.hypot(o.getX() - x, o.getZ() - z) < radius + 10)) continue;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            launch(level, new BlockPos(x, y, z), number, speed, width, depth);
            return Result.OK;
        }
        return Result.NO_PLACE;
    }

    private static void launch(ServerLevel level, BlockPos hit, int number, int speed, int width, int depth) {
        int flight = FLIGHT[speed], size = SIZE[number - 1];
        busyUntil = level.getGameTime() + 400;
        Fall fall = new Fall(level, hit, number, width, depth);
        pending = fall;
        Component text = Component.translatable("§dМетеорит %s×%s×%s, %s! Удар: %s %s %s", size, size, size,
                Component.translatable(SPEED_TITLES[speed]), hit.getX(), hit.getY(), hit.getZ());
        for (ServerPlayer o : level.players()) o.sendSystemMessage(text);
        for (int t = 1; t <= flight; t++) { // в полёте виден только «хитбокс» и огненный след
            double left = 1.0 - t / (double) flight;
            double x = hit.getX() - size / 2 + left * 40, y = hit.getY() + left * 70, z = hit.getZ() - size / 2 + left * 20;
            Scheduler.runLaterDroppable(level, t, () -> {
                hitbox(level, x, y, z, size);
                double cx = x + size / 2.0, cy = y + size, cz = z + size / 2.0;
                particles(level, ParticleTypes.FLAME, cx, cy, cz, 4 * size, size * 0.25, 0.02);
                particles(level, ParticleTypes.LARGE_SMOKE, cx, cy + 1, cz, size, size * 0.25, 0.01);
            });
        }
        Scheduler.runLaterDroppable(level, flight + 1, () -> {
            particles(level, ParticleTypes.EXPLOSION, hit.getX() + 0.5, hit.getY() + 1.0, hit.getZ() + 0.5,
                    width, width * 0.25, 0.0);
            level.playSound(null, hit, SoundEvents.ANVIL_LAND, SoundSource.AMBIENT, 6.0F, 0.4F);
            dig(fall);
        });
    }

    private static boolean breakable(ServerLevel level, BlockPos pos, BlockState state) {
        // сундуки и прочие блоки с данными, коренная порода и сердце базы остаются
        return !state.isAir() && !state.hasBlockEntity() && state.getDestroySpeed(level, pos) >= 0
                && !Heart.isHeart(level, pos);
    }

    /** Копает кратер порциями, чтобы сервер не замирал. */
    private static void dig(Fall fall) {
        digSome(fall, BLOCKS_PER_TICK);
        if (fall.next < fall.columns.size()) {
            // пока копается кратер, хитбокс висит в точке удара
            int size = SIZE[fall.number - 1];
            hitbox(fall.level, fall.hit.getX() - size / 2, fall.hit.getY(), fall.hit.getZ() - size / 2, size);
            Scheduler.runLaterDroppable(fall.level, 1, () -> dig(fall));
            return;
        }
        sink(fall.level, fall.hit, fall.number, fall.depth, 1);
    }

    /** При остановке сервера: сразу докапывает кратер и ставит метеорит с добычей. */
    public static void finishNow() {
        Fall fall = pending;
        if (fall == null) return;
        digSome(fall, Integer.MAX_VALUE);
        place(fall.level, fall.hit, fall.number, fall.depth);
    }

    private static void digSome(Fall fall, int budget) {
        ServerLevel level = fall.level;
        BlockPos hit = fall.hit;
        int width = fall.width, depth = fall.depth;
        List<int[]> columns = fall.columns;
        RandomSource rnd = level.getRandom();
        double radius = width / 2.0;
        int changed = 0, i = fall.next;
        for (; i < columns.size() && changed < budget; i++) {
            int x = hit.getX() + columns.get(i)[0], z = hit.getZ() + columns.get(i)[1];
            double t = Math.hypot(columns.get(i)[0], columns.get(i)[1]) / radius + rnd.nextDouble() * 0.08;
            if (t >= 1.0) continue;
            int floor = Math.max(LOWEST, hit.getY() - (int) Math.round(depth * (1.0 - t * t)));
            int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int y = top; y >= floor; y--) {
                pos.set(x, y, z);
                if (!breakable(level, pos, level.getBlockState(pos))) continue;
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                changed++;
            }
            pos.set(x, floor - 1, z);
            if (rnd.nextDouble() < 0.6 * (1.0 - t) && breakable(level, pos, level.getBlockState(pos))) {
                level.setBlock(pos, (rnd.nextDouble() < 0.3 ? Blocks.MAGMA_BLOCK : Blocks.BLACKSTONE).defaultBlockState(), 2);
            }
        }
        fall.next = i;
    }

    /** Хитбокс опускается на дно кратера и там превращается в метеорит. */
    private static void sink(ServerLevel level, BlockPos hit, int number, int depth, int step) {
        int size = SIZE[number - 1];
        double floor = Math.max(LOWEST, hit.getY() - depth);
        double y = hit.getY() + (floor - hit.getY()) * Math.min(1.0, step / (double) SINK_TICKS);
        hitbox(level, hit.getX() - size / 2, y, hit.getZ() - size / 2, size);
        if (step < SINK_TICKS + HOLD_TICKS) {
            Scheduler.runLaterDroppable(level, 1, () -> sink(level, hit, number, depth, step + 1));
            return;
        }
        place(level, hit, number, depth);
        particles(level, ParticleTypes.EXPLOSION, hit.getX() + 0.5, floor + size / 2.0, hit.getZ() + 0.5, size * 2, size * 0.4, 0.0);
        particles(level, ParticleTypes.FLAME, hit.getX() + 0.5, floor + size / 2.0, hit.getZ() + 0.5, size * 20, size * 0.6, 0.05);
        level.playSound(null, BlockPos.containing(hit.getX(), floor, hit.getZ()), SoundEvents.ANVIL_LAND,
                SoundSource.AMBIENT, 4.0F, 0.7F);
    }

    /** Двенадцать белых рёбер куба, как хитбокс в F3+B; (x, y, z) - нижний угол. */
    private static void hitbox(ServerLevel level, double x, double y, double z, int size) {
        DustParticleOptions white = new DustParticleOptions(0xFFFFFF, 0.6F);
        int steps = size * 2;
        for (int i = 0; i <= steps; i++) {
            double d = size * i / (double) steps;
            for (int a = 0; a <= size; a += size) {
                for (int b = 0; b <= size; b += size) {
                    particles(level, white, x + d, y + a, z + b, 1, 0.0, 0.0);
                    particles(level, white, x + a, y + d, z + b, 1, 0.0, 0.0);
                    particles(level, white, x + a, y + b, z + d, 1, 0.0, 0.0);
                }
            }
        }
    }

    /** Частицы, видимые издалека (обычные сервер шлёт только в пределах 32 блоков). */
    private static void particles(ServerLevel level, ParticleOptions type, double x, double y, double z,
                                  int count, double spread, double velocity) {
        level.sendParticles(type, true, true, x, y, z, count, spread, spread, spread, velocity);
    }

    private static void place(ServerLevel level, BlockPos hit, int number, int depth) {
        int size = SIZE[number - 1];
        BlockPos corner = new BlockPos(hit.getX() - size / 2, Math.max(LOWEST, hit.getY() - depth), hit.getZ() - size / 2);
        for (Part part : MODELS.get(number - 1)) {
            Block block = BuiltInRegistries.BLOCK.getOptional(Ids.parse("minecraft:" + part.block())).orElse(null);
            if (block == null) continue;
            BlockPos pos = corner.offset(part.x(), part.y(), part.z());
            BlockState old = level.getBlockState(pos);
            if (!old.isAir() && !breakable(level, pos, old)) continue;
            BlockState state = block.defaultBlockState();
            if (!part.facing().equals("-") && state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
                state = state.setValue(BlockStateProperties.HORIZONTAL_FACING,
                        Direction.valueOf(part.facing().toUpperCase(Locale.ROOT)));
            }
            if (!part.shape().equals("-") && state.hasProperty(BlockStateProperties.STAIRS_SHAPE)) {
                state = state.setValue(BlockStateProperties.STAIRS_SHAPE,
                        StairsShape.valueOf(part.shape().toUpperCase(Locale.ROOT)));
            }
            boolean barrel = block == Blocks.BARREL;
            if (barrel) state = state.setValue(BlockStateProperties.FACING, Direction.UP);
            level.setBlock(pos, state, 2);
            if (barrel) {
                String table = number <= 3 ? "small" : number <= 7 ? "medium" : "large";
                RandomizableContainer.setBlockEntityLootTable(level, level.getRandom(), pos,
                        ResourceKey.create(Registries.LOOT_TABLE, Ids.of(TacticalMobs.MOD_ID, "chests/meteorite/" + table)));
            }
        }
        BlockPos top = corner.offset(size / 2, size, size / 2);
        RandomSource rnd = level.getRandom();
        drop(level, top, "minecraft:iron_ingot", 3 + number + rnd.nextInt(4));
        drop(level, top, "minecraft:gold_ingot", 2 + number + rnd.nextInt(3));
        if (rnd.nextDouble() < 0.05 * number) drop(level, top, "minecraft:diamond", 1 + rnd.nextInt(3));
        if (rnd.nextDouble() < 0.02 * number) drop(level, top, "minecraft:netherite_scrap", 1);
        busyUntil = 0;
        pending = null;
    }

    private static void drop(ServerLevel level, BlockPos pos, String id, int count) {
        var item = Loot.item(id);
        if (item != null) Block.popResource(level, pos, new net.minecraft.world.item.ItemStack(item, count));
    }
}
