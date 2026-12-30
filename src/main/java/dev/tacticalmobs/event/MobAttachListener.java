package dev.tacticalmobs.event;

import dev.tacticalmobs.util.Lang;
import dev.tacticalmobs.ai.MobBrain;
import dev.tacticalmobs.TacticalMobs;
import dev.tacticalmobs.ai.goals.*;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.mixin.MobAccessor;
import dev.tacticalmobs.util.Ids;
import dev.tacticalmobs.util.Matchers;
import dev.tacticalmobs.util.MobUtil;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Навешивает тактические цели на каждого враждебного моба при загрузке в мир. */
public final class MobAttachListener {
    private MobAttachListener() {}

    public static void register() {
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (!(entity instanceof PathfinderMob mob) || !(entity instanceof Enemy)) return;
            if (!MobBrain.markAttached(mob)) return; // этот экземпляр уже обработан
            dev.tacticalmobs.content.NightExtras.onLoad(mob); // беззвучие после «Тихой ночи»
            MobUtil.restoreSound(mob); // беззвучие крипера, выгруженного во время подкрадывания
            dev.tacticalmobs.content.Roles.roll(mob); // до выдачи блоков: щит занимает вторую руку
            attach(mob);
            giveBlocksOnce(mob);
            giveSapperOnce(mob); // до обычных инструментов: иначе руку займёт лопата
            giveToolOnce(mob);
        });
    }

    private static void attach(PathfinderMob mob) {
        var f = TacticalConfig.get().features;
        GoalSelector gs = ((MobAccessor) mob).tacticalmobs$getGoalSelector();

        gs.addGoal(0, new BrainTickGoal(mob));                       // спринт, стамина, вызов подмоги
        gs.addGoal(0, new ForcedMoveGoal(mob));                      // приманка и паника
        gs.addGoal(1, new SupportGoal(mob));                         // шаман и щитоносец (по роли)
        // Универсальный подъём/спуск по лестничным пролётам при преследовании цели.
        gs.addGoal(1, new LadderClimbGoal(mob));
        if (f.retreatAndHeal) gs.addGoal(0, new RetreatHealGoal(mob)); // 0: прерывает стройку, лестницу и прокоп

        if (Matchers.isSmart(mob)) {
            if (f.openDoors && mob.getNavigation() instanceof GroundPathNavigation nav) {
                nav.setCanOpenDoors(true);
                gs.addGoal(2, new OpenDoorGoal(mob, false));
            }
            if (f.pressButtons) gs.addGoal(3, new PressButtonGoal(mob));
        }
        if (Matchers.isBarrierBreaker(mob)) gs.addGoal(2, new BreakBarrierGoal(mob));
        // буйство на макс. агрессии: приоритет 0, чтобы прерывать уже идущую стройку
        if (f.aggression && f.rampage && Matchers.isRampager(mob)) gs.addGoal(0, new RampageGoal(mob));
        if (Matchers.isBuilder(mob) && (f.pillaring || f.bridging)) {
            // приоритет 1: должен перебивать ванильную атаку (2), иначе моб стоит под игроком и не строит
            gs.addGoal(1, new HazardBridgeGoal(mob)); // раньше обычной стройки: лава и широкая вода за ним
            gs.addGoal(1, new PillarBridgeGoal(mob));
            if (f.gatherBlocks) gs.addGoal(1, new GatherBlocksGoal(mob)); // подбор/добыча блоков для стройки
        }
        if (f.digToTarget && Matchers.isDigger(mob)) {
            gs.addGoal(1, new DigToTargetGoal(mob)); // прокоп к спрятавшемуся игроку
            if (TacticalConfig.get().dig.debug) {
                TacticalMobs.LOGGER.info(Lang.t("[dig] цель прокопа добавлена мобу %s %s", mob.getName().getString(), mob.blockPosition().toShortString()));
            }
        }
        if (Matchers.isLightSaboteur(mob)) {
            gs.addGoal(5, new LightSabotageGoal(mob));
            gs.addGoal(1, new LightSabotageGoal(mob, true)); // затмение: свет важнее погони
        }

        if (MobUtil.isType(mob, "minecraft:creeper")) {
            if (f.creeperBreach) gs.addGoal(2, new CreeperBreachGoal(mob)); // внезапный взрыв у стены
            gs.addGoal(3, new CreeperAmbushGoal(mob));
        } else {
            gs.addGoal(3, new StrafeFromAimGoal(mob));
        }
        if (MobUtil.isType(mob, "minecraft:spider", "minecraft:cave_spider")) {
            gs.addGoal(4, new WebTrapGoal(mob));
        }
        gs.addGoal(4, new InvestigateNoiseGoal(mob));

        if (f.kiting && Matchers.isKiter(mob)) gs.addGoal(3, new KiteGoal(mob));
        if (f.flanking && Matchers.isFlanker(mob)) gs.addGoal(4, new FlankGoal(mob));
        if (f.seekShade && Matchers.isShadeSeeker(mob)) gs.addGoal(4, new SeekShadeGoal(mob));
        if (f.endermanSwap && MobUtil.isType(mob, "minecraft:enderman")) gs.addGoal(2, new EndermanSwapGoal(mob));
        if (MobUtil.isType(mob, "minecraft:enderman")) gs.addGoal(2, new EndermanSummonGoal(mob));
    }

    /** Метка в NBT моба: бросок на инструмент делается один раз за жизнь, а не при каждой загрузке чанка. */
    private static final String TOOL_ROLLED_TAG = "tacticalmobs_tool_rolled";

    /** С некоторым шансом выдаёт добытчику кирку или лопату в основную руку (если она пуста). */
    private static void giveToolOnce(PathfinderMob mob) {
        var cfg = TacticalConfig.get();
        if (!cfg.features.spawnWithTools || !Matchers.isMiner(mob)) return;
        if (!mob.addTag(TOOL_ROLLED_TAG)) return; // уже бросали кубик для этого моба
        if (!mob.getMainHandItem().isEmpty()) return;
        if (cfg.tools.toolItems.isEmpty() || mob.getRandom().nextDouble() >= cfg.tools.giveToolChance) return;

        String id = cfg.tools.toolItems.get(mob.getRandom().nextInt(cfg.tools.toolItems.size()));
        Item item = BuiltInRegistries.ITEM.getOptional(Ids.parse(id)).orElse(null);
        if (item == null) return;
        mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(item));
    }

    private static final String SAPPER_ROLLED_TAG = "tacticalmobs_sapper_rolled";

    /** Сапёр: добытчик с киркой. Бросок один раз за жизнь моба, особые мобы не участвуют. */
    private static void giveSapperOnce(PathfinderMob mob) {
        var cfg = TacticalConfig.get();
        if (!cfg.features.digToTarget || !cfg.dig.sappersOnly) return;
        if (!Matchers.isMiner(mob) || !Matchers.isDigger(mob) || !mob.addTag(SAPPER_ROLLED_TAG)) return;
        if (dev.tacticalmobs.content.Roles.of(mob) != null || !mob.getMainHandItem().isEmpty()) return;
        if (mob.getRandom().nextDouble() >= cfg.dig.sapperChance) return;
        mob.setItemSlot(EquipmentSlot.MAINHAND,
                new ItemStack(mob.getRandom().nextInt(3) == 0 ? Items.IRON_PICKAXE : Items.STONE_PICKAXE));
    }

    /** Бросок на строительные блоки выполняется один раз за жизнь моба, включая перезагрузки чанков. */
    private static final String BLOCKS_ROLLED_TAG = "tacticalmobs_blocks_rolled";

    private static void giveBlocksOnce(PathfinderMob mob) {
        var p = TacticalConfig.get().parkour;
        if (!Matchers.isBuilder(mob) || !mob.addTag(BLOCKS_ROLLED_TAG)) return;
        if (!mob.getOffhandItem().isEmpty()) return;
        if (mob.getRandom().nextDouble() >= p.giveBlocksChance) return;

        Item item = BuiltInRegistries.ITEM.getOptional(Ids.parse(p.giveBlocksItem)).orElse(null);
        if (item == null) return;
        mob.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(item, p.giveBlocksCount));
    }
}
