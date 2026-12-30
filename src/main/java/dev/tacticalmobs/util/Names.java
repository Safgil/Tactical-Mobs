package dev.tacticalmobs.util;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

/** Имя моба для проверок в коде: ключ перевода, а у старых мобов - сам текст. От языка не зависит. */
public final class Names {
    private Names() {}

    public static String id(Component name) {
        if (name == null) return "";
        return name.getContents() instanceof TranslatableContents t ? t.getKey() : name.getString();
    }
}
