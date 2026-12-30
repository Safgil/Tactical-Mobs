package dev.tacticalmobs.util;

import net.minecraft.network.chat.Component;

/**
 * Текст для лога на языке игры. В одиночной игре это выбранный в настройках язык;
 * на выделенном сервере - язык, загруженный самим сервером.
 */
public final class Lang {
    private Lang() {}

    public static String t(String key, Object... args) {
        Object[] safe = new Object[args.length];
        for (int i = 0; i < args.length; i++) {
            Object a = args[i];
            safe[i] = a instanceof Number || a instanceof Boolean || a instanceof String || a instanceof Component
                    ? a : String.valueOf(a);
        }
        return Component.translatable(key, safe).getString();
    }
}
