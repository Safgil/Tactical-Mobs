package dev.tacticalmobs.content;

import dev.tacticalmobs.TacticalMobs;
import dev.tacticalmobs.util.Ids;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** Оберег от прокопа: заправленный зарядами, замедляет мобов, ломающих блоки рядом. */
public final class Ward {
    private static final int RADIUS = 16;
    public static final int SLOWDOWN = 3;
    private static final long CHARGE = 12000L;            // 10 минут
    private static final long MAX = CHARGE * 6;           // 1 час

    private static Block block;

    private Ward() {}

    public static void register() {
        var id = Ids.of(TacticalMobs.MOD_ID, "ward");
        ResourceKey<Block> blockKey = ResourceKey.create(Registries.BLOCK, id);
        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, id);
        block = Registry.register(BuiltInRegistries.BLOCK, blockKey, new Block(BlockBehaviour.Properties.of()
                .setId(blockKey).strength(5.0F, 6.0F).sound(SoundType.STONE).lightLevel(s -> 7)));
        Registry.register(BuiltInRegistries.ITEM, itemKey,
                new BlockItem(block, new Item.Properties().setId(itemKey).useBlockDescriptionPrefix()));

        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (hand != InteractionHand.MAIN_HAND || !(level instanceof ServerLevel sl)
                    || !(player instanceof ServerPlayer p) || p.isSpectator()) return InteractionResult.PASS;
            BlockPos pos = hit.getBlockPos();
            if (sl.getBlockState(pos).getBlock() != block) return InteractionResult.PASS;
            ItemStack held = p.getMainHandItem();
            long add = Artifacts.id(held).equals("ward_charge") ? CHARGE : 0;
            if (add == 0 && !held.isEmpty()) return InteractionResult.PASS;
            if (sl != sl.getServer().overworld()) {
                p.sendSystemMessage(Component.translatable("§cОберег работает только в обычном мире."));
                return InteractionResult.SUCCESS;
            }
            long now = sl.getGameTime();
            long left = Math.max(0, until(pos) - now);
            if (add > 0 && left <= MAX - add) { // неполный заряд не тратим впустую
                left += add;
                Store.set("ward." + Store.pos(pos), now + left);
                if (!p.isCreative()) held.shrink(1);
                sl.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5,
                        20, 0.3, 0.3, 0.3, 0.02);
            }
            p.sendSystemMessage(left > 0 ? Component.translatable("§bОберег горит ещё %s мин. Радиус %s блоков.", (left + 1199) / 1200, RADIUS) : Component.translatable("§7Оберег погас. Нужен заряд оберега (крафт в /crafts)."));
            return InteractionResult.SUCCESS;
        });
    }

    private static long until(BlockPos pos) {
        try {
            return Long.parseLong(Store.get("ward." + Store.pos(pos), "0"));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Накрывает ли блок горящий оберег. */
    public static boolean covers(ServerLevel level, BlockPos target) {
        if (level != level.getServer().overworld()) return false;
        for (String key : Store.keys("ward.")) {
            BlockPos at = Store.parsePos(key.substring(5));
            if (at == null || at.distSqr(target) > RADIUS * RADIUS || !level.hasChunkAt(at)) continue;
            if (level.getBlockState(at).getBlock() != block || until(at) <= level.getGameTime()) {
                Store.remove(key); // сломан или выгорел
                continue;
            }
            return true;
        }
        return false;
    }
}
