package dev.tacticalmobs.content;

import dev.tacticalmobs.util.Names;
import net.minecraft.ChatFormatting;
import dev.tacticalmobs.config.TacticalConfig;
import dev.tacticalmobs.util.Ids;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.List;
import java.util.Locale;

/**
 * Защита базы (/defense): турели и шипы изнашиваются и чинятся железом, стражи нанимаются за жетоны.
 * Голова турели и эмблема стража — item_display, управляются командами. Запись: "вид,прочность".
 */
final class Defense {
    private static final int MAX_DEVICES = 24;
    private static final int MAX_GUARDS = 3;
    private static final int REPAIR_PER_INGOT = 25;
    private static final String GUARD_NAME = "Страж базы";

    enum Kind {
        TURRET("turret", "Турель", "tacticalmobs:turret", 100, 6),
        SPIKE("spike", "Шипы", "tacticalmobs:spikes", 40, 2);

        final String id, title, block;
        final int durability, price;

        Kind(String id, String title, String block, int durability, int price) {
            this.id = id;
            this.title = title;
            this.block = block;
            this.durability = durability;
            this.price = price;
        }

        static Kind of(String id) {
            for (Kind k : values()) if (k.id.equals(id)) return k;
            return null;
        }
    }

    private static final int GUARD_PRICE = 10;
    private static final String HP_TAG = "tm_defense_hp";

    private Defense() {}

    static void register() {
        ServerTickEvents.END_SERVER_TICK.register(Defense::tick);
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, be) -> {
            String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
            if (id.equals(Kind.TURRET.block) || id.equals(Kind.SPIKE.block)) broken(level, player, pos);
        });
    }

    static void open(ServerPlayer p) {
        if (!TacticalConfig.get().content.defense) {
            p.sendSystemMessage(Component.translatable("Защита базы отключена в конфиге."));
            return;
        }
        Gui.open(p, Component.translatable("Защита базы"), gui -> {
            gui.put(4, Gui.icon("emerald", Component.translatable("Жетоны: %s", Progression.tokens(p)).withStyle(ChatFormatting.YELLOW)));
            gui.button(20, Gui.icon("crossbow", Component.translatable("Турель").withStyle(ChatFormatting.WHITE), Component.translatable("Стреляет по врагам в 16 блоках").withStyle(ChatFormatting.GRAY),
                    Component.translatable("Цена: %s жет.", Kind.TURRET.price).withStyle(ChatFormatting.YELLOW), Component.translatable("Выдаётся предметом").withStyle(ChatFormatting.GRAY)), () -> buy(p, Kind.TURRET));
            gui.button(22, Gui.icon("pointed_dripstone", Component.translatable("Шипы").withStyle(ChatFormatting.WHITE), Component.translatable("Ранят врага, стоящего на них").withStyle(ChatFormatting.GRAY),
                    Component.translatable("Цена: %s жет.", Kind.SPIKE.price).withStyle(ChatFormatting.YELLOW), Component.translatable("Выдаются предметом").withStyle(ChatFormatting.GRAY)), () -> buy(p, Kind.SPIKE));
            gui.button(24, Gui.icon("iron_block", Component.translatable("Страж").withStyle(ChatFormatting.WHITE), Component.translatable("Железный голем рядом с тобой").withStyle(ChatFormatting.GRAY),
                    Component.translatable("Цена: %s жет.", GUARD_PRICE).withStyle(ChatFormatting.YELLOW), Component.translatable("Не больше %s поблизости", MAX_GUARDS).withStyle(ChatFormatting.GRAY)), () -> hire(p));
            gui.button(40, Gui.icon("anvil", Component.translatable("Починить всё рядом").withStyle(ChatFormatting.GREEN), Component.translatable("Радиус 16 блоков").withStyle(ChatFormatting.GRAY),
                    Component.translatable("1 железный слиток = %s прочности", REPAIR_PER_INGOT).withStyle(ChatFormatting.GRAY)), () -> repair(p));
        });
    }

    private static boolean canPay(ServerPlayer p, int price) {
        if (p.level() != p.level().getServer().overworld()) {
            p.sendSystemMessage(Component.translatable("Защиту можно ставить только в обычном мире.").withStyle(ChatFormatting.RED));
            return false;
        }
        if (Progression.tokens(p) < price) {
            p.sendSystemMessage(Component.translatable("Не хватает жетонов.").withStyle(ChatFormatting.RED));
            return false;
        }
        return true;
    }

    /** Покупка: за жетоны выдаётся предмет, игрок ставит его сам. */
    private static void buy(ServerPlayer p, Kind kind) {
        if (Progression.tokens(p) < kind.price) {
            p.sendSystemMessage(Component.translatable("Не хватает жетонов.").withStyle(ChatFormatting.RED));
            return;
        }
        Progression.addTokens(p, -kind.price);
        p.getInventory().placeItemBackInInventory(stack(kind, kind.durability));
        p.sendSystemMessage(Component.translatable("%s: предмет выдан. Поставь его на твёрдый блок.", Component.translatable(kind.title)).withStyle(ChatFormatting.GREEN));
    }

    /** Предмет устройства. Изношенный хранит остаток прочности и не складывается с новыми. */
    private static ItemStack stack(Kind kind, int hp) {
        ItemStack stack = new ItemStack(Loot.item(kind.block));
        if (hp < kind.durability) {
            CompoundTag tag = new CompoundTag();
            tag.putInt(HP_TAG, hp);
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
            stack.set(DataComponents.LORE, new ItemLore(List.of(
                    Component.translatable("Прочность: %s/%s", hp, kind.durability).withStyle(ChatFormatting.GRAY))));
        }
        return stack;
    }

    /** Установка предмета с руки (вызывается из DefenseBlocks). */
    static InteractionResult place(BlockPlaceContext context, Kind kind, Supplier<InteractionResult> vanilla) {
        // клиент только предсказывает установку, проверки делает сервер
        if (!(context.getLevel() instanceof ServerLevel level)) return vanilla.get();
        BlockPos pos = context.getClickedPos().immutable();
        Component error = null;
        if (!TacticalConfig.get().content.defense) error = Component.translatable("Защита базы отключена в конфиге.");
        else if (level != level.getServer().overworld()) error = Component.translatable("Защиту можно ставить только в обычном мире.");
        else if (!level.getBlockState(pos).getFluidState().isEmpty()
                || level.getBlockState(pos.below()).canBeReplaced()) error = Component.translatable("Нужно свободное место на твёрдом блоке.");
        else if (!Store.keys("def.").contains("def." + Store.pos(pos))
                && Store.keys("def.").size() >= MAX_DEVICES) error = Component.translatable("Достигнут предел устройств: %s", MAX_DEVICES);
        if (error != null) {
            if (context.getPlayer() instanceof ServerPlayer p) {
                p.sendSystemMessage(error.copy().withStyle(ChatFormatting.RED));
                p.containerMenu.sendAllDataToRemote(); // клиент уже «потратил» предмет, возвращаем
            }
            return InteractionResult.FAIL;
        }
        // читать до vanilla.get(): после установки стопка может опустеть
        int hp = context.getItemInHand().getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                .copyTag().getIntOr(HP_TAG, kind.durability);
        hp = Math.max(0, Math.min(kind.durability, hp));
        InteractionResult result = vanilla.get();
        if (!result.consumesAction()) return result;
        Store.set("def." + Store.pos(pos), kind.id + "," + hp);
        if (kind == Kind.TURRET) {
            removeHead(level.getServer(), pos); // мог остаться от только что сломанной
            run(level.getServer(), "summon minecraft:item_display " + headPos(pos) + " {Tags:[\"tm_turret\",\""
                    + tag(pos) + "\"],teleport_duration:6," + display("turret_head") + "}");
            if (hp == 0) turn(level.getServer(), pos, 0, 35);
        }
        return result;
    }

    /** Игрок снял устройство: возвращаем предмет с тем же износом. */
    private static void broken(Level level, Player player, BlockPos pos) {
        if (!(level instanceof ServerLevel sl) || sl != sl.getServer().overworld()) return;
        String key = "def." + Store.pos(pos);
        String[] data = Store.get(key, "").split(",");
        Kind kind = data.length == 2 ? Kind.of(data[0]) : null;
        if (kind == null) return;
        Store.remove(key);
        if (kind == Kind.TURRET) removeHead(sl.getServer(), pos);
        if (!player.isCreative()) Block.popResource(sl, pos, stack(kind, parse(data[1])));
    }

    private static void removeHead(MinecraftServer server, BlockPos pos) {
        run(server, "kill @e[type=minecraft:item_display,tag=" + tag(pos) + "]");
    }

    private static void hire(ServerPlayer p) {
        if (!canPay(p, GUARD_PRICE)) return;
        ServerLevel level = p.level().getServer().overworld();
        long near = guards(level, p);
        if (near >= MAX_GUARDS) {
            p.sendSystemMessage(Component.translatable("Рядом уже %s стража.", MAX_GUARDS).withStyle(ChatFormatting.RED));
            return;
        }
        BlockPos at = p.blockPosition().relative(p.getDirection(), 2);
        for (int dy = 0; dy < 3; dy++) {
            if (!level.getBlockState(at.above(dy)).canBeReplaced()) {
                p.sendSystemMessage(Component.translatable("Стражу здесь негде встать.").withStyle(ChatFormatting.RED));
                return;
            }
        }
        run(level.getServer(), "summon minecraft:iron_golem " + (at.getX() + 0.5) + " " + at.getY() + " " + (at.getZ() + 0.5)
                + " {CustomName:{translate:\"" + GUARD_NAME + "\",color:\"aqua\"},CustomNameVisible:1b,PersistenceRequired:1b,"
                + "Tags:[\"tm_guard\"],Health:150f,attributes:[{id:\"minecraft:max_health\",base:150.0d},"
                + "{id:\"minecraft:scale\",base:1.15d}],Passengers:[{id:\"minecraft:item_display\",Tags:[\"tm_emblem\"],"
                + display("guard_emblem") + "}]}");
        if (guards(level, p) > near) Progression.addTokens(p, -GUARD_PRICE);
    }

    private static long guards(ServerLevel level, ServerPlayer p) {
        return level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(64.0),
                m -> m.isAlive() && m.getCustomName() != null && GUARD_NAME.equals(Names.id(m.getCustomName()))).size();
    }

    private static String display(String model) {
        return "item:{id:\"minecraft:stick\",count:1,components:{\"minecraft:item_model\":\"tacticalmobs:" + model + "\"}}";
    }

    private static String headPos(BlockPos pos) {
        return (pos.getX() + 0.5) + " " + (pos.getY() + 0.875) + " " + (pos.getZ() + 0.5);
    }

    private static String tag(BlockPos pos) {
        return "tm_t_" + pos.getX() + "_" + pos.getY() + "_" + pos.getZ();
    }

    /** Поворачивает голову турели; плавность даёт teleport_duration. */
    private static void turn(MinecraftServer server, BlockPos pos, double yaw, double pitch) {
        run(server, String.format(Locale.ROOT, "tp @e[type=minecraft:item_display,tag=%s] %s %.1f %.1f",
                tag(pos), headPos(pos), yaw, pitch));
    }

    private static void run(MinecraftServer server, String command) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
    }

    private static void repair(ServerPlayer p) {
        ServerLevel level = p.level().getServer().overworld();
        if (p.level() != level) return;
        int fixed = 0, spent = 0;
        for (String key : Store.keys("def.")) {
            BlockPos pos = Store.parsePos(key.substring(4));
            String[] data = Store.get(key, "").split(",");
            if (pos == null || data.length != 2 || p.blockPosition().distSqr(pos) > 16 * 16) continue;
            Kind kind = Kind.of(data[0]);
            if (kind == null) continue;
            int hp = parse(data[1]);
            int need = (kind.durability - hp + REPAIR_PER_INGOT - 1) / REPAIR_PER_INGOT;
            int taken = takeIron(p, need);
            if (taken == 0) continue;
            Store.set(key, kind.id + "," + Math.min(kind.durability, hp + taken * REPAIR_PER_INGOT));
            if (kind == Kind.TURRET) turn(level.getServer(), pos, 0, 0);
            fixed++;
            spent += taken;
        }
        p.sendSystemMessage(fixed == 0
                ? Component.translatable("Чинить нечего или нет железных слитков.").withStyle(ChatFormatting.GRAY)
                : Component.translatable("Починено: %s, потрачено слитков: %s", fixed, spent).withStyle(ChatFormatting.GREEN));
    }

    private static int takeIron(ServerPlayer p, int need) {
        int taken = 0;
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize() && taken < need; i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.getItem() != Loot.item("minecraft:iron_ingot")) continue;
            int n = Math.min(need - taken, stack.getCount());
            stack.shrink(n);
            taken += n;
        }
        return taken;
    }

    private static int parse(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static void tick(MinecraftServer server) {
        if (server.getTickCount() % 10 != 0 || !TacticalConfig.get().content.defense) return;
        ServerLevel level = server.overworld();
        boolean shoot = server.getTickCount() % 30 == 0;
        boolean second = server.getTickCount() % 20 == 0;
        if (second) { // эмблема погибшего стража не должна висеть в воздухе
            run(server, "tag @e[type=minecraft:item_display,tag=tm_emblem] add tm_orphan");
            run(server, "execute as @e[tag=tm_guard] on passengers run tag @s remove tm_orphan");
            run(server, "kill @e[type=minecraft:item_display,tag=tm_orphan]");
        }
        for (String key : Store.keys("def.")) {
            BlockPos pos = Store.parsePos(key.substring(4));
            String[] data = Store.get(key, "").split(",");
            Kind kind = data.length == 2 ? Kind.of(data[0]) : null;
            if (pos == null || kind == null) {
                Store.remove(key);
                continue;
            }
            if (!level.hasChunkAt(pos)) continue;
            if (!BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).toString().equals(kind.block)) {
                Store.remove(key); // сломали
                if (kind == Kind.TURRET) removeHead(server, pos);
                continue;
            }
            int hp = parse(data[1]);
            if (hp <= 0) {
                if (second) smoke(level, pos);
                continue;
            }
            int before = hp;
            if (kind == Kind.SPIKE) {
                for (Mob m : enemies(level, new AABB(pos))) {
                    m.hurtServer(level, level.damageSources().magic(), 4.0F);
                    hp--;
                }
            } else {
                // мобы вплотную ломают турель
                if (second) hp -= 2 * enemies(level, new AABB(pos).inflate(1.5)).size();
                if (shoot && hp > 0 && fire(level, pos)) hp--;
            }
            if (hp <= 0 && kind == Kind.TURRET) turn(server, pos, 0, 35); // сломанная опускает стволы
            if (hp != before) Store.set(key, kind.id + "," + Math.max(0, hp));
        }
    }

    private static List<Mob> enemies(ServerLevel level, AABB box) {
        return level.getEntitiesOfClass(Mob.class, box, m -> m instanceof Enemy && m.isAlive());
    }

    private static void smoke(ServerLevel level, BlockPos pos) {
        level.sendParticles(ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
                6, 0.2, 0.2, 0.2, 0.01);
    }

    /** Выстрел по ближайшему видимому врагу. Урон наносится сразу, след рисуется частицами. */
    private static boolean fire(ServerLevel level, BlockPos pos) {
        Vec3 from = Vec3.atCenterOf(pos).add(0, 0.4, 0);
        Mob best = null;
        double bestDist = 16.0 * 16.0;
        for (Mob m : enemies(level, new AABB(pos).inflate(16.0))) {
            double d = m.distanceToSqr(from);
            if (d >= bestDist) continue;
            var hit = level.clip(new ClipContext(from, m.getEyePosition(), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, CollisionContext.empty()));
            if (hit.getType() != HitResult.Type.MISS) continue;
            best = m;
            bestDist = d;
        }
        if (best == null) return false;
        Vec3 to = best.getEyePosition();
        Vec3 d = to.subtract(from);
        turn(level.getServer(), pos, Math.toDegrees(Math.atan2(-d.x, d.z)),
                -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
        for (int i = 1; i <= 8; i++) {
            Vec3 at = from.lerp(to, i / 8.0);
            level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 1, 0, 0, 0, 0);
        }
        best.hurtServer(level, level.damageSources().magic(), 4.0F);
        level.playSound(null, pos, SoundEvents.ARROW_SHOOT, SoundSource.BLOCKS, 0.7F, 1.0F);
        return true;
    }
}
