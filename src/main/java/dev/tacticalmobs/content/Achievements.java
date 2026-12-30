package dev.tacticalmobs.content;

import dev.tacticalmobs.config.TacticalConfig;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;

import java.util.List;

/** Достижения: сами JSON лежат в data/tacticalmobs/advancement, выдаются командой /advancement. */
public final class Achievements {
    private static final List<Roles.Role> BOSSES = List.of(Roles.Role.BOSS, Roles.Role.FROSTLORD,
            Roles.Role.CHIEF, Roles.Role.MATRIARCH, Roles.Role.NIGHTMARE);

    private Achievements() {}

    public static void register() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                server.execute(() -> grant(handler.player, "root")));
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (!(entity instanceof Mob m) || !(m.level() instanceof ServerLevel level)) return;
            Roles.Role role = Roles.of(m);
            if (role == null || !BOSSES.contains(role)) return;
            for (ServerPlayer p : level.players()) {
                if (p.isSpectator() || p.isCreative() || p.distanceToSqr(m) > 4096.0) continue;
                grant(p, "boss");
                grant(p, "all_bosses " + role.key());
                if (role == Roles.Role.NIGHTMARE) grant(p, "nightmare_boss");
            }
        });
    }

    /** what: имя достижения, при необходимости с критерием через пробел. */
    public static void grant(ServerPlayer p, String what) {
        if (!TacticalConfig.get().content.achievements || !(p.level() instanceof ServerLevel level)) return;
        var server = level.getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
                "advancement grant " + p.getName().getString() + " only tacticalmobs:" + what);
    }
}
