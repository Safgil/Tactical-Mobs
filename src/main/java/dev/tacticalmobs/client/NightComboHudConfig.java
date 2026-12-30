package dev.tacticalmobs.client;

import dev.tacticalmobs.util.Lang;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Локальные настройки HUD; не требуют изменения серверного конфига. */
public final class NightComboHudConfig {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("tacticalmobs-hud.properties");

    public static boolean enabled = true;
    public static int width = 148;
    public static int height = 48;
    public static int rightOffset = 10;
    public static int topOffset = 10;

    public static boolean noiseEnabled = true;
    public static int noiseX = 10;
    public static int noiseY = 46;
    public static boolean threatEnabled = true;
    public static int threatX = 10;
    public static int threatY = 10;

    /** Размеры в процентах. */
    public static final int MIN_SCALE = 50, MAX_SCALE = 250;
    public static int comboScale = 100;
    public static int noiseScale = 100;
    public static int threatScale = 100;

    private NightComboHudConfig() {}

    public static void load() {
        Properties p = new Properties();
        if (Files.exists(FILE)) {
            try (InputStream in = Files.newInputStream(FILE)) {
                p.load(in);
                enabled = Boolean.parseBoolean(p.getProperty("enabled", "true"));
                width = clamp(parse(p, "width", 148), 120, 320);
                height = clamp(parse(p, "height", 48), 40, 120);
                rightOffset = clamp(parse(p, "rightOffset", 10), 0, 4000);
                topOffset = clamp(parse(p, "topOffset", 10), 0, 4000);
                noiseEnabled = Boolean.parseBoolean(p.getProperty("noiseEnabled", "true"));
                noiseX = clamp(parse(p, "noiseX", 10), 0, 4000);
                noiseY = clamp(parse(p, "noiseY", 46), 0, 4000);
                threatEnabled = Boolean.parseBoolean(p.getProperty("threatEnabled", "true"));
                threatX = clamp(parse(p, "threatX", 10), 0, 4000);
                threatY = clamp(parse(p, "threatY", 10), 0, 4000);
                comboScale = clamp(parse(p, "comboScale", 100), MIN_SCALE, MAX_SCALE);
                noiseScale = clamp(parse(p, "noiseScale", 100), MIN_SCALE, MAX_SCALE);
                threatScale = clamp(parse(p, "threatScale", 100), MIN_SCALE, MAX_SCALE);
                // конфиг до 2.56: шум рисовался под угрозой, оставляем его там же
                if (!p.containsKey("noiseScale") && threatEnabled) {
                    noiseX = threatX;
                    noiseY = threatY + 36;
                }
            } catch (IOException e) {
                System.err.println(Lang.t("[Tactical Mobs] Не удалось прочитать tacticalmobs-hud.properties: %s", e));
            }
        }
        save();
    }

    private static int parse(Properties p, String key, int fallback) {
        try { return Integer.parseInt(p.getProperty(key, Integer.toString(fallback)).trim()); }
        catch (RuntimeException ignored) { return fallback; }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    public static void save() {
        Properties p = new Properties();
        p.setProperty("enabled", Boolean.toString(enabled));
        p.setProperty("width", Integer.toString(clamp(width, 120, 320)));
        p.setProperty("height", Integer.toString(clamp(height, 40, 120)));
        p.setProperty("rightOffset", Integer.toString(clamp(rightOffset, 0, 4000)));
        p.setProperty("topOffset", Integer.toString(clamp(topOffset, 0, 4000)));
        p.setProperty("noiseEnabled", Boolean.toString(noiseEnabled));
        p.setProperty("noiseX", Integer.toString(noiseX));
        p.setProperty("noiseY", Integer.toString(noiseY));
        p.setProperty("threatEnabled", Boolean.toString(threatEnabled));
        p.setProperty("threatX", Integer.toString(threatX));
        p.setProperty("threatY", Integer.toString(threatY));
        p.setProperty("comboScale", Integer.toString(comboScale));
        p.setProperty("noiseScale", Integer.toString(noiseScale));
        p.setProperty("threatScale", Integer.toString(threatScale));
        try {
            Files.createDirectories(FILE.getParent());
            try (OutputStream out = Files.newOutputStream(FILE)) {
                p.store(out, "Tactical Mobs - Night Combo HUD settings");
            }
        } catch (IOException e) {
            System.err.println(Lang.t("[Tactical Mobs] Не удалось сохранить tacticalmobs-hud.properties: %s", e));
        }
    }
}
