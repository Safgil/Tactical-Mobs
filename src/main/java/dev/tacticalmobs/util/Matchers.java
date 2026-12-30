package dev.tacticalmobs.util;

import dev.tacticalmobs.config.TacticalConfig;
import net.minecraft.world.entity.Mob;
import net.minecraft.core.registries.BuiltInRegistries;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Готовые матчеры блоков и списки мобов, собранные из конфига один раз при старте. */
public final class Matchers {
    public static BlockMatcher SEE_THROUGH;
    public static BlockMatcher BREAKABLE;
    public static BlockMatcher PROJECTILE_BREAKABLE;
    public static BlockMatcher BUILD;
    public static BlockMatcher LIGHTS;
    /** Блоки, которые мобам разрешено добывать киркой/лопатой. */
    public static BlockMatcher MINE;

    private static Set<String> smart, barrierBreakers, builders, miners, diggers, rampagers, lightSaboteurs, webAllies, kiters, flankers, shadeSeekers;

    private Matchers() {}

    public static void init() {
        var c = TacticalConfig.get();
        SEE_THROUGH = new BlockMatcher(c.vision.seeThroughBlocks);
        BREAKABLE = new BlockMatcher(c.vision.breakableBlocks);
        PROJECTILE_BREAKABLE = new BlockMatcher(c.vision.projectileBreakable);
        List<String> build = new ArrayList<>(c.parkour.buildBlocks);
        build.addAll(c.parkour.extraBuildBlocks);
        BUILD = new BlockMatcher(build);
        List<String> mine = new ArrayList<>(c.tools.mineBlocks);
        mine.addAll(c.tools.mineBlocksExtra);
        MINE = new BlockMatcher(mine);
        LIGHTS = new BlockMatcher(c.tactics.lightBlocks);
        smart = set(c.mobs.smartMobs);
        barrierBreakers = set(c.mobs.barrierBreakers);
        builders = set(c.mobs.builders);
        miners = set(c.mobs.miners);
        diggers = set(c.mobs.diggers);
        rampagers = set(c.mobs.rampagers);
        lightSaboteurs = set(c.mobs.lightSaboteurs);
        webAllies = set(c.mobs.webComboAllies);
        kiters = set(c.mobs.kiters);
        flankers = set(c.mobs.flankers);
        shadeSeekers = set(c.mobs.shadeSeekers);
    }

    private static Set<String> set(List<String> l) {
        return new HashSet<>(l);
    }

    private static String id(Mob m) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(m.getType()).toString();
    }

    public static boolean isSmart(Mob m) { return smart.contains(id(m)); }
    public static boolean isBarrierBreaker(Mob m) { return barrierBreakers.contains(id(m)); }
    public static boolean isBuilder(Mob m) { return builders.contains(id(m)); }
    public static boolean isMiner(Mob m) { return miners.contains(id(m)); }
    public static boolean isDigger(Mob m) { return diggers.contains(id(m)); }
    public static boolean isRampager(Mob m) { return rampagers.contains(id(m)); }
    public static boolean isLightSaboteur(Mob m) { return lightSaboteurs.contains(id(m)); }
    public static boolean isWebAlly(Mob m) { return webAllies.contains(id(m)); }
    public static boolean isKiter(Mob m) { return kiters.contains(id(m)); }
    public static boolean isFlanker(Mob m) { return flankers.contains(id(m)); }
    public static boolean isShadeSeeker(Mob m) { return shadeSeekers.contains(id(m)); }
}
