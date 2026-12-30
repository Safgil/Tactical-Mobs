package dev.tacticalmobs.util;

import net.minecraft.resources.Identifier;

/**
 * Единая точка создания идентификаторов.
 * Если в твоей версии класс/методы называются иначе, править нужно только здесь.
 */
public final class Ids {
    private Ids() {}

    public static Identifier parse(String s) {
        return Identifier.parse(s);
    }

    public static Identifier of(String namespace, String path) {
        return Identifier.fromNamespaceAndPath(namespace, path);
    }
}
