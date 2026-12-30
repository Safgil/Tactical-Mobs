package dev.tacticalmobs.content;

import net.minecraft.ChatFormatting;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;

import java.util.List;

/** Бестиарий: сведения открываются первым убийством, слабое место после нескольких. */
public final class Bestiary {
    private record Entry(String key, String icon, int need) {
        /** Ключ перевода: name, info или tip. */
        String lang(String part) {
            return "tacticalmobs.beast." + key + "." + part;
        }
    }

    private static final List<Entry> ENTRIES = List.of(
            new Entry("zombie", "rotten_flesh", 10),
            new Entry("husk", "sand", 10),
            new Entry("skeleton", "bone", 10),
            new Entry("stray", "snowball", 10),
            new Entry("spider", "string", 10),
            new Entry("cave_spider", "spider_eye", 10),
            new Entry("creeper", "gunpowder", 10),
            new Entry("enderman", "ender_pearl", 5),
            new Entry("witch", "glass_bottle", 5),
            new Entry("drowned", "trident", 5),
            new Entry("phantom", "phantom_membrane", 5),
            new Entry("commander", "iron_helmet", 3),
            new Entry("shaman", "golden_apple", 3),
            new Entry("shield", "shield", 3),
            new Entry("courier", "chest", 3),
            new Entry("boss", "nether_star", 1),
            new Entry("bellringer", "bell", 1),
            new Entry("thief", "name_tag", 3),
            new Entry("double", "glass", 1),
            new Entry("bomber", "tnt", 1),
            new Entry("necro", "wither_rose", 1),
            new Entry("hunter", "spyglass", 1),
            new Entry("guardian", "amethyst_shard", 1),
            new Entry("rider", "saddle", 1),
            new Entry("hookman", "fishing_rod", 3),
            new Entry("banner", "white_banner", 3),
            new Entry("arsonist", "flint_and_steel", 3),
            new Entry("frostlord", "blue_ice", 1),
            new Entry("chief", "black_banner", 1),
            new Entry("matriarch", "cobweb", 1),
            new Entry("nightmare", "ender_eye", 1));

    private Bestiary() {}

    public static void register() {
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (!(entity instanceof Mob mob) || !(source.getEntity() instanceof ServerPlayer p) || p.isCreative()) return;
            Roles.Role role = Roles.of(mob);
            String key = role != null ? role.key() : BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).getPath();
            for (Entry e : ENTRIES) {
                if (!e.key().equals(key)) continue;
                int n = kills(p, e) + 1;
                Store.set("beast." + p.getUUID() + "." + key, n);
                if (n == 1) p.sendSystemMessage(Component.translatable("tacticalmobs.beast.found", Component.translatable(e.lang("name"))).withStyle(ChatFormatting.AQUA));
                return;
            }
        });
    }

    private static int kills(ServerPlayer p, Entry e) {
        return Store.getInt("beast." + p.getUUID() + "." + e.key());
    }

    static void open(ServerPlayer p) {
        Gui.open(p, Component.translatable("tacticalmobs.beast.title"), gui -> {
            for (int i = 0; i < ENTRIES.size(); i++) {
                Entry e = ENTRIES.get(i);
                int n = kills(p, e);
                if (n == 0) {
                    gui.put(i, Gui.icon("gray_dye", "§8???", Gui.tr(ChatFormatting.GRAY, "tacticalmobs.beast.unknown")));
                } else {
                    Component tip = n >= e.need()
                            ? Gui.tr(ChatFormatting.GREEN, "tacticalmobs.beast.weak", Component.translatable(e.lang("tip")))
                            : Gui.tr(ChatFormatting.DARK_GRAY, "tacticalmobs.beast.locked", e.need() - n);
                    gui.put(i, Gui.icon(e.icon(), Gui.tr(ChatFormatting.WHITE, e.lang("name")),
                            Gui.tr(ChatFormatting.GRAY, e.lang("info")), tip, Gui.tr(ChatFormatting.GRAY, "tacticalmobs.beast.kills", n)));
                }
            }
        });
    }
}
