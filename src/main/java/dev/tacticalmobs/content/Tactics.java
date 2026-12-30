package dev.tacticalmobs.content;

import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.event.BloodMoon;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.List;

/**
 * Мобы учатся: ночью копятся секунды по трём привычкам, и на самую заметную приходит свой ответ.
 * Каждый рассвет накопленное уменьшается вдвое, так что смена тактики помогает.
 */
final class Tactics {
    private static final int THRESHOLD = 60;
    private static final int CAP = 180;

    private enum Habit {
        HEIGHT("стрельба с высоты", "§6Мобы заметили, что ты отбиваешься сверху. Идут пауки и скелеты."),
        UNDERGROUND("укрытие под землёй", "§6Мобы заметили, что ты прячешься под землёй. Идут копатели."),
        DOORS("оборона за дверями", "§6Мобы заметили, что ты держишься за дверями. Идут ломать вход.");

        final String title, warning;

        Habit(String title, String warning) {
            this.title = title;
            this.warning = warning;
        }
    }

    private Tactics() {}

    static void register() {
        ServerTickEvents.END_SERVER_TICK.register(Tactics::tick);
    }

    /** Команда /tactics. */
    static void show(ServerPlayer p) {
        int[] s = load(p);
        p.sendSystemMessage(Component.translatable("§6Что мобы о тебе знают §7(ответ с %s):", THRESHOLD));
        for (Habit h : Habit.values()) {
            p.sendSystemMessage(Component.translatable(h.title).withStyle(net.minecraft.ChatFormatting.GRAY).append("§f: " + s[h.ordinal()]));
        }
    }

    private static int[] load(ServerPlayer p) {
        int[] out = new int[Habit.values().length];
        String[] parts = Store.get("habit." + p.getUUID(), "").split(",");
        if (parts.length != out.length) return out;
        try {
            for (int i = 0; i < out.length; i++) out[i] = Integer.parseInt(parts[i]);
        } catch (NumberFormatException e) {
            return new int[out.length];
        }
        return out;
    }

    private static void save(ServerPlayer p, int[] s) {
        Store.set("habit." + p.getUUID(), s[0] + "," + s[1] + "," + s[2]);
    }

    private static void tick(MinecraftServer server) {
        if (server.getTickCount() % 20 != 0) return;
        var c = TacticalConfig.get().content;
        if (!c.learning) return;
        ServerLevel level = server.overworld();
        long time = level.getOverworldClockTime();
        long day = Math.floorDiv(time, 24000L), tod = Math.floorMod(time, 24000L);
        boolean night = tod >= 13000 && tod < 23000;
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || p.isCreative() || !p.isAlive()) continue;
            if (!night) {
                forget(p, day);
                continue;
            }
            int[] s = load(p);
            observe(level, p, s);
            save(p, s);
            if (tod >= 16000 && tod <= 20000 && day >= c.graceDays && !BloodMoon.isBloodDay(level, day)
                    && !Nights.raided(p, day)
                    && !Store.get("tactics.day." + p.getUUID(), "").equals(Long.toString(day))
                    && level.getRandom().nextInt(45) == 0) {
                answer(level, p, s, day);
            }
        }
    }

    private static void forget(ServerPlayer p, long day) {
        String key = "tactics.forgot." + p.getUUID();
        if (Store.get(key, "").equals(Long.toString(day))) return;
        Store.set(key, day);
        int[] s = load(p);
        for (int i = 0; i < s.length; i++) s[i] /= 2;
        save(p, s);
    }

    private static void observe(ServerLevel level, ServerPlayer p, int[] s) {
        List<Mob> near = level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(24.0),
                m -> m instanceof Enemy && m.isAlive());
        if (near.isEmpty()) return;
        List<Mob> hunters = new ArrayList<>(near);
        hunters.removeIf(m -> m.getTarget() != p);

        if (hunters.stream().anyMatch(m -> p.getY() - m.getY() >= 4)) add(s, Habit.HEIGHT);

        BlockPos at = p.blockPosition();
        int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ());
        if (!level.canSeeSky(at) && at.getY() < surface - 4) add(s, Habit.UNDERGROUND);

        if (hunters.stream().anyMatch(m -> m.distanceToSqr(p) <= 144) && closedDoorNear(level, at)) {
            add(s, Habit.DOORS);
        }
    }

    private static void add(int[] s, Habit h) {
        s[h.ordinal()] = Math.min(CAP, s[h.ordinal()] + 1);
    }

    private static boolean closedDoorNear(ServerLevel level, BlockPos at) {
        for (BlockPos pos : BlockPos.betweenClosed(at.offset(-2, 0, -2), at.offset(2, 1, 2))) {
            var state = level.getBlockState(pos);
            if (state.getBlock() instanceof DoorBlock && !state.getValue(DoorBlock.OPEN)) return true;
        }
        return false;
    }

    private static void answer(ServerLevel level, ServerPlayer p, int[] s, long day) {
        Habit top = Habit.HEIGHT;
        for (Habit h : Habit.values()) if (s[h.ordinal()] > s[top.ordinal()]) top = h;
        if (s[top.ordinal()] < THRESHOLD) return;

        BlockPos center = p.blockPosition();
        List<Mob> mobs = new ArrayList<>();
        switch (top) {
            case HEIGHT -> mobs.addAll(Nights.wave(level, p, center, 4, "minecraft:spider", "minecraft:skeleton"));
            case UNDERGROUND -> {
                mobs.addAll(Nights.wave(level, p, center, 3, "minecraft:zombie"));
                for (Mob m : mobs) hold(m, "minecraft:iron_pickaxe");
            }
            case DOORS -> {
                mobs.addAll(Nights.wave(level, p, center, 3, "minecraft:zombie"));
                for (Mob m : mobs) hold(m, "minecraft:iron_axe");
                mobs.addAll(Nights.wave(level, p, center, 1, "minecraft:creeper"));
            }
        }
        if (mobs.isEmpty()) return; // не нашлось места: попробуем позже
        for (Mob m : mobs) m.setTarget(p);
        Store.set("tactics.day." + p.getUUID(), day);
        Nights.markRaided(p, day);
        s[top.ordinal()] /= 2;
        save(p, s);
        p.sendSystemMessage(Component.translatable(top.warning));
    }

    private static void hold(Mob mob, String id) {
        var item = Loot.item(id);
        if (item == null) return;
        mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(item));
        mob.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
    }
}
