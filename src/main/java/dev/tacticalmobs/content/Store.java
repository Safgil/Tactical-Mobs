package dev.tacticalmobs.content;

import dev.tacticalmobs.util.Lang;
import dev.tacticalmobs.TacticalMobs;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/** Данные контента (контракты, кровати, ловушки, рекорды) в папке мира. */
public final class Store {
    private static final Properties DATA = new Properties();
    private static Path file;
    private static boolean dirty;

    private Store() {}

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(Store::load);
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> save());
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> { DATA.clear(); file = null; dirty = false; });
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            if (dirty && s.getTickCount() % 100 == 0) save();
        });
    }

    public static String get(String key, String def) { return DATA.getProperty(key, def); }

    public static int getInt(String key) {
        try {
            return Integer.parseInt(DATA.getProperty(key, "0"));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public static void set(String key, Object value) {
        String v = String.valueOf(value);
        if (!v.equals(DATA.put(key, v))) dirty = true;
    }

    public static void remove(String key) {
        if (DATA.remove(key) != null) dirty = true;
    }

    public static List<String> keys(String prefix) {
        List<String> out = new ArrayList<>();
        for (String k : DATA.stringPropertyNames()) if (k.startsWith(prefix)) out.add(k);
        return out;
    }

    public static String pos(BlockPos p) { return p.getX() + "," + p.getY() + "," + p.getZ(); }

    public static BlockPos parsePos(String s) {
        try {
            String[] a = s.split(",");
            return new BlockPos(Integer.parseInt(a[0]), Integer.parseInt(a[1]), Integer.parseInt(a[2]));
        } catch (Exception e) {
            return null;
        }
    }

    private static void load(MinecraftServer server) {
        DATA.clear();
        file = server.getWorldPath(LevelResource.ROOT).resolve("tacticalmobs-content.properties");
        if (!Files.exists(file)) return;
        try (var in = Files.newBufferedReader(file)) {
            DATA.load(in);
        } catch (Exception e) {
            TacticalMobs.LOGGER.warn(Lang.t("Не удалось загрузить данные контента: %s", e.toString()));
            if (!dev.tacticalmobs.util.Backup.copy(file)) file = null;
        }
    }

    /** Записать сразу: смерть босса не должна потеряться при вылете сервера. */
    static void save() {
        if (file == null || !dirty) return;
        try {
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            try (var out = Files.newBufferedWriter(tmp)) {
                DATA.store(out, "Tactical Mobs content");
            }
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            dirty = false;
        } catch (Exception e) {
            TacticalMobs.LOGGER.warn(Lang.t("Не удалось сохранить данные контента: %s", e.toString()));
        }
    }
}
