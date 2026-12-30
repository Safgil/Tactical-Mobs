package dev.tacticalmobs;

import dev.tacticalmobs.util.Lang;
import dev.tacticalmobs.ai.MobBrain;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.event.BloodMoon;
import dev.tacticalmobs.event.MobAttachListener;
import dev.tacticalmobs.event.WorldSoundListener;
import dev.tacticalmobs.noise.NoiseManager;
import dev.tacticalmobs.util.BlockRestore;
import dev.tacticalmobs.util.DigClaims;
import dev.tacticalmobs.util.Matchers;
import dev.tacticalmobs.util.Scheduler;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Главный класс мода: загружает конфиг и регистрирует все слушатели. */
public class TacticalMobs implements ModInitializer {
    public static final String MOD_ID = "tacticalmobs";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static MinecraftServer server;

    /** Сервер нужен голосовому плагину: он вызывается из другого потока. */
    public static MinecraftServer server() {
        return server;
    }

    @Override
    public void onInitialize() {
        dev.tacticalmobs.net.NetworkPayloads.register(); // до client entrypoint и любых отправок
        dev.tacticalmobs.content.Ward.register();       // блок оберега
        dev.tacticalmobs.content.DefenseBlocks.register(); // турель и шипы
        dev.tacticalmobs.content.Ores.register();       // шесть руд
        dev.tacticalmobs.content.CreativeTab.register(); // вкладка в творческом режиме и список для JEI
        TacticalConfig.load();
        Matchers.init();

        String version = net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer(MOD_ID)
                .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?");
        LOGGER.info(Lang.t("Tactical Mobs %s загружен", version));
        ServerLifecycleEvents.SERVER_STARTED.register(s -> {
            server = s;
            BlockRestore.load(s);
            // самопроверка: видно в логе, что включено и что реально происходит
            var c = TacticalConfig.get();
            LOGGER.info(Lang.t("[проверка] digToTarget=%s, diggers=%s, dig.minAggressionLevel=%s, dig.maxHardness=%s, creeperBreach=%s, mobGriefing разрешён=%s", c.features.digToTarget, c.mobs.diggers.size(), c.dig.minAggressionLevel, c.dig.maxHardness, c.features.creeperBreach, dev.tacticalmobs.util.Griefing.allowed(s.overworld())));
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> { // мир ещё не сохранён
            dev.tacticalmobs.content.MeteorFall.finishNow();
            Scheduler.flush();
            BlockRestore.flush(s);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            server = null;
            NoiseManager.clear();
            MobBrain.clear();
            Scheduler.clear();
            BloodMoon.clear();
            BloodMoon.resetForced();
            BlockRestore.clear();
            DigClaims.clear();
            dev.tacticalmobs.util.PlacedBlocks.clear();
            dev.tacticalmobs.util.MobUtil.clearCache();
            dev.tacticalmobs.ai.goals.CreeperBreachGoal.clearReservations();
            dev.tacticalmobs.event.BloodNightExtras.unload();
        });
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            BlockRestore.tick(s);
            // горячая перезагрузка конфига: правки tacticalmobs.json подхватываются без перезапуска
            if (s.getTickCount() % 100 == 0 && TacticalConfig.get().features.hotReload && TacticalConfig.reloadIfChanged()) {
                Matchers.init();
                LOGGER.info(Lang.t("Конфиг Tactical Mobs перечитан. Новые цели ИИ получат только мобы, загруженные после этого."));
            }
        });

        MobAttachListener.register();   // навешиваем цели ИИ на мобов
        WorldSoundListener.register();  // события мира -> источники шума
        dev.tacticalmobs.noise.NoiseHudSync.register(); // шкала шума на экране
        Scheduler.register();           // отложенные задачи (например, удаление паутины)
        BloodMoon.register();           // кровавая луна
        dev.tacticalmobs.event.NightComboRewards.register(); // ночные комбо и награды за убийства
        dev.tacticalmobs.event.HardMechanics.register(); // вожаки, прыжки, захват
        dev.tacticalmobs.content.Store.register();       // данные контента в папке мира
        dev.tacticalmobs.ai.goals.WebTrapGoal.register(); // уборка паутины после краша
        dev.tacticalmobs.content.Roles.register();       // командир, шаман, щитоносец
        dev.tacticalmobs.content.Uniques.register();     // редкие уникальные мобы
        dev.tacticalmobs.content.Nights.register();      // особые ночи и босс
        dev.tacticalmobs.content.Gadgets.register();     // приманка, ловушки, сигнализация
        dev.tacticalmobs.content.Contracts.register();   // контракты и цепочки
        dev.tacticalmobs.content.Quests.register();      // квесты жителей
        dev.tacticalmobs.content.Progression.register();  // смена ассортимента лавки
        dev.tacticalmobs.content.Foes.register();        // новые противники и боссы ночей
        dev.tacticalmobs.content.Nemesis.register();     // заклятый враг
        dev.tacticalmobs.content.ItemSets.register();    // бонусы комплектов
        dev.tacticalmobs.content.Community.register();   // общая цель сервера
        dev.tacticalmobs.content.Camps.register();       // лагеря мобов
        dev.tacticalmobs.content.VillageRaid.register(); // набеги на деревни
        dev.tacticalmobs.content.Heart.register();       // сердце базы
        dev.tacticalmobs.content.Campaign.register();    // кампания кошмара: большие осады и финал
        dev.tacticalmobs.content.Bestiary.register();    // бестиарий
        dev.tacticalmobs.content.ContentCommands.register();
        dev.tacticalmobs.content.Perks.register();       // перки за жетоны
        dev.tacticalmobs.content.Artifacts.register();   // уникальные предметы; строго до GuideBook
        dev.tacticalmobs.content.Relics.register();      // предметы со способностями
        dev.tacticalmobs.content.Crafts100.register();   // 100 крафтов
        dev.tacticalmobs.content.GearPerks.register();   // бонусы комплектов и снаряжения
        dev.tacticalmobs.content.CraftsStage4.register(); // №76–100
        dev.tacticalmobs.content.ArmorFx.register();      // частицы брони
        dev.tacticalmobs.content.Revive.register();      // нокаут; после Artifacts и до GuideBook
        dev.tacticalmobs.content.NightReport.register(); // итоги ночи
        dev.tacticalmobs.content.Achievements.register();
        dev.tacticalmobs.content.NetherHunt.register();  // отряды в Незере
        dev.tacticalmobs.content.GuideBook.register();   // книга с командами

        LOGGER.info(Lang.t("Tactical Mobs загружен."));
    }
}
