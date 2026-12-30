package dev.tacticalmobs.content;

import net.minecraft.ChatFormatting;
import dev.tacticalmobs.TacticalMobs;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.util.Ids;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;

/** Перки за жетоны (/perks). Уровни хранятся в папке мира и не теряются при смерти. */
public final class Perks {
    private enum Perk {
        HEALTH("golden_apple", "tacticalmobs.perk.health.name", "tacticalmobs.perk.health.text", 15, 25, 40, 60, 80),
        DAMAGE("iron_sword", "tacticalmobs.perk.damage.name", "tacticalmobs.perk.damage.text", 20, 35, 55, 80),
        ARMOR("iron_chestplate", "tacticalmobs.perk.armor.name", "tacticalmobs.perk.armor.text", 15, 30, 45, 65),
        SPEED("sugar", "tacticalmobs.perk.speed.name", "tacticalmobs.perk.speed.text", 20, 40, 60),
        FALL("feather", "tacticalmobs.perk.fall.name", "tacticalmobs.perk.fall.text", 10, 20, 35),
        MINER("iron_pickaxe", "tacticalmobs.perk.miner.name", "tacticalmobs.perk.miner.text", 15, 30, 50),
        TROPHY("emerald", "tacticalmobs.perk.trophy.name", "tacticalmobs.perk.trophy.text", 30, 50, 80),
        WIND("totem_of_undying", "tacticalmobs.perk.wind.name", "tacticalmobs.perk.wind.text", 70);

        final String icon, title, text;
        final int[] prices;

        Perk(String icon, String title, String text, int... prices) {
            this.icon = icon;
            this.title = title;
            this.text = text;
            this.prices = prices;
        }
    }

    private static final long WIND_COOLDOWN = 12000L; // 10 минут
    private static final int[] SLOTS = {10, 12, 14, 16, 28, 30, 32, 34};

    private Perks() {}

    private static boolean enabled() {
        return TacticalConfig.get().content.perks;
    }

    private static String key(ServerPlayer p, Perk perk) {
        return "perk." + p.getUUID() + "." + perk.name();
    }

    private static int level(ServerPlayer p, Perk perk) {
        if (!enabled()) return 0;
        return Math.max(0, Math.min(Store.getInt(key(p, perk)), perk.prices.length));
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 20 != 0) return;
            for (ServerPlayer p : server.getPlayerList().getPlayers()) apply(p);
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            apply(newPlayer);
            if (!alive) newPlayer.setHealth(newPlayer.getMaxHealth());
        });
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
            if (entity instanceof ServerPlayer p) secondWind(p);
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof Enemy && source.getEntity() instanceof ServerPlayer p) trophy(p, entity);
        });
    }

    private static void apply(ServerPlayer p) {
        set(p, Attributes.MAX_HEALTH, "perk_health", 2.0 * level(p, Perk.HEALTH), AttributeModifier.Operation.ADD_VALUE);
        set(p, Attributes.ARMOR, "perk_armor", level(p, Perk.ARMOR), AttributeModifier.Operation.ADD_VALUE);
        set(p, Attributes.MOVEMENT_SPEED, "perk_speed", 0.03 * level(p, Perk.SPEED), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        set(p, Attributes.FALL_DAMAGE_MULTIPLIER, "perk_fall", -0.15 * level(p, Perk.FALL), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        set(p, Attributes.BLOCK_BREAK_SPEED, "perk_miner", 0.10 * level(p, Perk.MINER), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
    }

    /** Постоянный модификатор: иначе при входе лишние сердца срезались бы до применения перка. */
    private static void set(ServerPlayer p, Holder<Attribute> attribute, String name, double value,
                            AttributeModifier.Operation op) {
        AttributeInstance instance = p.getAttribute(attribute);
        if (instance == null) return;
        var id = Ids.of(TacticalMobs.MOD_ID, name);
        AttributeModifier old = instance.getModifier(id);
        if (old != null && old.amount() == value) return;
        if (old != null) instance.removeModifier(id);
        if (value != 0.0) instance.addPermanentModifier(new AttributeModifier(id, value, op));
    }

    /** Множитель урона, который получает враждебный моб от игрока. */
    public static float damageMultiplier(LivingEntity victim, Object attacker) {
        if (!(victim instanceof Enemy) || !(attacker instanceof ServerPlayer p)) return 1.0F;
        return 1.0F + 0.05F * level(p, Perk.DAMAGE);
    }

    private static void secondWind(ServerPlayer p) {
        if (level(p, Perk.WIND) == 0 || !p.isAlive() || p.getHealth() > p.getMaxHealth() * 0.3F) return;
        String key = "wind." + p.getUUID();
        long now = p.level().getGameTime();
        String last = Store.get(key, "");
        if (!last.isEmpty() && now - Long.parseLong(last) < WIND_COOLDOWN) return;
        Store.set(key, now);
        p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 1));
        p.sendSystemMessage(Component.translatable("tacticalmobs.perk.wind.on").withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    private static void trophy(ServerPlayer p, LivingEntity mob) {
        if (p.getRandom().nextDouble() >= 0.05 * level(p, Perk.TROPHY)) return;
        String type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).getPath();
        Loot.giveAll(p, switch (type) {
            case "zombie", "husk", "drowned", "zombie_villager" -> "rotten_flesh:2";
            case "skeleton", "stray", "bogged" -> "bone:2";
            case "creeper" -> "gunpowder:2";
            case "spider", "cave_spider" -> "string:2";
            case "enderman" -> "ender_pearl:1";
            case "witch" -> "redstone:4";
            default -> "emerald:1";
        });
    }

    static void open(ServerPlayer p) {
        if (!enabled()) {
            p.sendSystemMessage(Component.translatable("tacticalmobs.perks.disabled"));
            return;
        }
        Gui.open(p, Component.translatable("tacticalmobs.perks.title"), gui -> {
            gui.put(4, Gui.icon("emerald", Gui.tr(ChatFormatting.YELLOW, "tacticalmobs.tokens", Progression.tokens(p)), Gui.tr(ChatFormatting.GRAY, "tacticalmobs.perks.hint")));
            Perk[] all = Perk.values();
            for (int i = 0; i < all.length; i++) {
                Perk perk = all[i];
                int have = level(p, perk);
                boolean max = have >= perk.prices.length;
                Component state = max ? Gui.tr(ChatFormatting.GOLD, "tacticalmobs.perks.max")
                        : Progression.tokens(p) >= perk.prices[have] ? Gui.tr(ChatFormatting.GREEN, "tacticalmobs.perks.upgrade") : Gui.tr(ChatFormatting.RED, "tacticalmobs.notokens");
                gui.button(SLOTS[i], Gui.icon(perk.icon, Gui.tr(ChatFormatting.WHITE, perk.title), Gui.tr(ChatFormatting.GRAY, perk.text),
                        Gui.tr(ChatFormatting.WHITE, "tacticalmobs.perks.level", have, perk.prices.length),
                        max ? "" : (Object) Gui.tr(ChatFormatting.YELLOW, "tacticalmobs.price", perk.prices[have]), state), () -> buy(p, perk));
            }
        });
    }

    private static void buy(ServerPlayer p, Perk perk) {
        int have = level(p, perk);
        if (!enabled() || have >= perk.prices.length || Progression.tokens(p) < perk.prices[have]) return;
        Progression.addTokens(p, -perk.prices[have]);
        Store.set(key(p, perk), have + 1);
        apply(p);
        p.sendSystemMessage(Component.translatable("tacticalmobs.perks.bought", Component.translatable(perk.title), have + 1).withStyle(ChatFormatting.GREEN));
    }
}
