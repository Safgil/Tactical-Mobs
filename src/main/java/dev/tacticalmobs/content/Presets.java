package dev.tacticalmobs.content;

import dev.tacticalmobs.config.TacticalConfig;

/** Пресет сложности: "easy", "normal" или "hardcore". Умножает шансы, сами настройки в файле не меняет. */
public final class Presets {
    private Presets() {}

    private static double pick(double easy, double hard) {
        String p = TacticalConfig.get().preset;
        if ("easy".equalsIgnoreCase(p)) return easy;
        if ("hardcore".equalsIgnoreCase(p)) return hard;
        return 1.0;
    }

    /** Множитель шансов особых ночей. */
    public static double nights() { return pick(0.5, 1.5); }

    /** Множитель шансов особых мобов и размера волн. */
    public static double mobs() { return pick(0.5, 1.8); }
}
