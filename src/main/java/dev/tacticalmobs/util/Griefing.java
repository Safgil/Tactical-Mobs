package dev.tacticalmobs.util;

import dev.tacticalmobs.config.TacticalConfig;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.gamerules.GameRules;

/** Проверка игрового правила mob_griefing. */
public final class Griefing {
    private Griefing() {}

    public static boolean allowed(ServerLevel level) {
        if (!TacticalConfig.get().features.respectMobGriefing) return true;
        return level.getGameRules().get(GameRules.MOB_GRIEFING);
    }
}
