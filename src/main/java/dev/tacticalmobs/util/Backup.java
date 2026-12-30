package dev.tacticalmobs.util;

import dev.tacticalmobs.util.Lang;
import dev.tacticalmobs.TacticalMobs;

import java.nio.file.Files;
import java.nio.file.Path;

/** Копия файла данных, который не удалось прочитать, чтобы следующее сохранение его не уничтожило. */
public final class Backup {
    private Backup() {}

    /** false, если копию сделать не удалось: тогда исходный файл перезаписывать нельзя. */
    public static boolean copy(Path file) {
        Path to = file.resolveSibling(file.getFileName() + "." + System.currentTimeMillis() + ".bak");
        try {
            Files.copy(file, to);
            TacticalMobs.LOGGER.warn(Lang.t("Повреждённый файл сохранён как %s", to));
            return true;
        } catch (Exception e) {
            TacticalMobs.LOGGER.error(Lang.t("Не удалось скопировать %s, перезаписывать его не буду: %s", file, e.toString()));
            return false;
        }
    }
}
