package dev.tacticalmobs.content;

import dev.tacticalmobs.ai.MobBrain;
import dev.tacticalmobs.event.HardMechanics;
import dev.tacticalmobs.util.MobUtil;
import dev.tacticalmobs.util.Scheduler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Восемь ночей 2.5.0: подкоп, затмение, прыгуны, титаны, воры, тишина, мороз, звездопад. */
public final class NightExtras {
    static final String MUTED = "tacticalmobs_muted";
    static final String TITAN = "tacticalmobs_titan";
    static final String NIGHT_THIEF = "tacticalmobs_night_thief";

    private static final Set<UUID> COLD = new HashSet<>();

    private NightExtras() {}

    static boolean hasTag(Entity e, String tag) {
        if (!e.removeTag(tag)) return false;
        e.addTag(tag);
        return true;
    }

    /** Раз в секунду для каждого игрока в выживании. */
    static void during(ServerLevel level, ServerPlayer p, Nights.Kind kind, int tick, long day, long tod, boolean forced) {
        BlockPos at = p.blockPosition();
        RandomSource rnd = level.getRandom();
        switch (kind) {
            case UNDERMINE -> {
                if (tick % 300 == 0) {
                    for (Mob m : Nights.wave(level, p, at, 3, "minecraft:zombie", "minecraft:husk")) {
                        String pick = rnd.nextInt(3) == 0 ? "minecraft:iron_pickaxe" : "minecraft:stone_pickaxe";
                        m.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Loot.item(pick)));
                        m.setTarget(p);
                    }
                }
                if (tick % 60 == 0) { // стук кирок из-под земли
                    BlockPos knock = at.offset(rnd.nextInt(13) - 6, -2 - rnd.nextInt(4), rnd.nextInt(13) - 6);
                    level.playSound(null, knock, Blocks.STONE.defaultBlockState().getSoundType().getHitSound(),
                            SoundSource.BLOCKS, 1.5F, 0.8F);
                }
            }
            case ECLIPSE -> {
                if (tick % 240 == 0) {
                    for (Mob m : Nights.wave(level, p, at, 4, "minecraft:zombie", "minecraft:skeleton", "minecraft:spider")) {
                        // только в темноте: освещённые точки отменяют появление
                        if (level.getMaxLocalRawBrightness(m.blockPosition()) > 7) m.discard();
                    }
                }
            }
            case JUMPERS -> {
                if (tick % 240 == 0) {
                    for (Mob m : Nights.wave(level, p, at, 3, "minecraft:zombie", "minecraft:husk", "minecraft:skeleton")) {
                        HardMechanics.makeJumper(m);
                        m.setTarget(p);
                    }
                }
            }
            case TITANS -> {
                // отметка в Store: перезапуск посреди ночи не приводит вторую партию
                if ((forced || tod >= 14000 && tod < 23000) && !Store.get("night.titans", "").equals(Long.toString(day))) {
                    titans(level, day);
                }
            }
            case THIEVES -> {
                if (tick % 200 == 0 && level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(48.0),
                        m -> m.isAlive() && hasTag(m, NIGHT_THIEF)).size() < 8) {
                    for (Mob m : Nights.wave(level, p, at, 3, "minecraft:zombie")) {
                        Roles.apply(m, Roles.Role.THIEF);
                        m.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                        m.addTag(NIGHT_THIEF);
                        MobBrain.of(m).uniqueAnnounced = true; // без сообщения о каждом из толпы
                        m.setTarget(p);
                    }
                }
            }
            case SILENT -> {
                if (tick % 300 == 0) Nights.wave(level, p, at, 2, "minecraft:zombie", "minecraft:skeleton", "minecraft:spider");
                // криперов не глушим: без шипения от них не спастись
                for (Mob m : level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(64.0),
                        m -> m instanceof Enemy && !m.isSilent() && !MobUtil.isType(m, "minecraft:creeper"))) {
                    m.setSilent(true);
                    m.addTag(MUTED);
                }
            }
            case FROST -> {
                if (tick % 400 == 0) Nights.wave(level, p, at, 3, "minecraft:stray");
                if (tick % 40 == 0) frost(level, p);
            }
            case METEORS -> {
                calm(level, p);
                if (tick % 1200 == 0 && !MeteorFall.tryFall(level, p)) meteor(level, p);
            }
            default -> { }
        }
    }

    private static void titans(ServerLevel level, long day) {
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || p.isCreative()) continue;
            int count = 1 + level.getRandom().nextInt(3);
            for (int i = 0; i < count; i++) {
                Mob titan = Nights.spawn(level, "minecraft:zombie", p.blockPosition(), 24, 32, p.blockPosition());
                if (titan == null) continue;
                HardMechanics.makeJuggernaut(titan);
                titan.addTag(TITAN);
                titan.setTarget(p);
                Nights.wave(level, p, titan.blockPosition(), 3, "minecraft:zombie", "minecraft:skeleton");
                Store.set("night.titans", day);
            }
        }
    }

    private static void frost(ServerLevel level, ServerPlayer p) {
        if (warm(level, p.blockPosition())) {
            COLD.remove(p.getUUID());
            return;
        }
        if (COLD.add(p.getUUID())) p.sendSystemMessage(Component.translatable("§bХолодно. Держись ближе к огню."));
        p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1, false, false));
        level.sendParticles(ParticleTypes.SNOWFLAKE, p.getX(), p.getY() + 1.0, p.getZ(), 12, 0.6, 0.8, 0.6, 0.01);
    }

    /** Огонь, лава, костёр или горящая печь в радиусе 5 блоков. */
    private static boolean warm(ServerLevel level, BlockPos center) {
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-5, -3, -5), center.offset(5, 3, 5))) {
            BlockState s = level.getBlockState(pos);
            String id = BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
            if (id.equals("fire") || id.equals("soul_fire") || id.equals("lava") || id.equals("magma_block")) return true;
            boolean heater = id.endsWith("campfire") || id.endsWith("furnace") || id.equals("smoker");
            if (heater && s.hasProperty(BlockStateProperties.LIT) && s.getValue(BlockStateProperties.LIT)) return true;
        }
        return false;
    }

    /** Звездопад: примерно три четверти свежих обычных мобов сразу убираем. */
    private static void calm(ServerLevel level, ServerPlayer p) {
        for (Mob m : level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(128.0),
                m -> m.tickCount < 40 && (m.getUUID().getLeastSignificantBits() & 3L) != 0L)) {
            if (m.hasCustomName() || m.isPersistenceRequired()) continue;
            if (MobUtil.isType(m, "minecraft:zombie", "minecraft:husk", "minecraft:zombie_villager", "minecraft:drowned",
                    "minecraft:skeleton", "minecraft:stray", "minecraft:creeper", "minecraft:spider",
                    "minecraft:enderman")) {
                m.discard();
            }
        }
    }

    private static void meteor(ServerLevel level, ServerPlayer p) {
        RandomSource rnd = level.getRandom();
        double angle = rnd.nextDouble() * Math.PI * 2.0;
        double dist = 15.0 + rnd.nextDouble() * 20.0;
        int x = Mth.floor(p.getX() + Math.cos(angle) * dist);
        int z = Mth.floor(p.getZ() + Math.sin(angle) * dist);
        if (!level.hasChunkAt(new BlockPos(x, p.blockPosition().getY(), z))) return;
        BlockPos hit = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
        p.sendSystemMessage(Component.translatable("§dПадает метеор: %s %s %s", x, hit.getY(), z));
        for (int i = 0; i < 10; i++) { // огненный след сверху вниз за 2 секунды
            double y = hit.getY() + 40 - i * 4;
            Scheduler.runLater(level, i * 4 + 1, () ->
                    level.sendParticles(ParticleTypes.FLAME, x + 0.5, y, z + 0.5, 30, 0.3, 1.0, 0.3, 0.02));
        }
        Scheduler.runLater(level, 42, () -> {
            level.sendParticles(ParticleTypes.EXPLOSION, x + 0.5, hit.getY() + 0.5, z + 0.5, 8, 1.0, 0.5, 1.0, 0.0);
            level.playSound(null, hit, SoundEvents.ANVIL_LAND, SoundSource.AMBIENT, 3.0F, 0.5F);
            drop(level, hit, "minecraft:iron_ingot", 4 + rnd.nextInt(5));
            drop(level, hit, "minecraft:gold_ingot", 3 + rnd.nextInt(4));
            if (rnd.nextDouble() < 0.5) drop(level, hit, "minecraft:emerald", 2 + rnd.nextInt(3));
            if (rnd.nextDouble() < 0.25) drop(level, hit, "minecraft:diamond", 1 + rnd.nextInt(2));
            if (rnd.nextDouble() < 0.05) drop(level, hit, "minecraft:netherite_scrap", 1);
        });
    }

    private static void drop(ServerLevel level, BlockPos pos, String id, int count) {
        Block.popResource(level, pos, new ItemStack(Loot.item(id), count));
    }

    /** Убрать следы ночи. Выгруженных мобов снимет с беззвучия onLoad. */
    static void end(ServerLevel level, Nights.Kind was) {
        COLD.clear();
        List<Mob> loaded = new ArrayList<>(); // сначала список: discard() во время обхода мира небезопасен
        for (Entity e : level.getAllEntities()) if (e instanceof Mob m) loaded.add(m);
        for (Mob m : loaded) {
            if (was == Nights.Kind.SILENT) unmute(m);
            if (was == Nights.Kind.TITANS && hasTag(m, TITAN)) m.discard();
            // вор с добычей остаётся, чтобы вещь можно было вернуть
            if (was == Nights.Kind.THIEVES && hasTag(m, NIGHT_THIEF) && !Uniques.hasLoot(m)) m.discard();
        }
    }

    public static void onLoad(Mob mob) {
        if (Nights.active() != Nights.Kind.SILENT) unmute(mob);
    }

    private static void unmute(Mob m) {
        if (m.removeTag(MUTED)) m.setSilent(false);
    }

    static void reset() {
        COLD.clear();
    }
}
