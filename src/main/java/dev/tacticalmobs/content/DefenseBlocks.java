package dev.tacticalmobs.content;

import dev.tacticalmobs.TacticalMobs;
import dev.tacticalmobs.util.Ids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Основание турели и шипы. Предметы выдаются через /defense и ставятся с руки. */
public final class DefenseBlocks {
    private DefenseBlocks() {}

    public static void register() {
        register("turret", Block.box(2, 0, 2, 14, 10, 14), true, Defense.Kind.TURRET);
        register("spikes", Block.box(1, 0, 1, 15, 9, 15), false, Defense.Kind.SPIKE); // сквозь шипы мобы проходят
    }

    private static void register(String name, VoxelShape shape, boolean solid, Defense.Kind kind) {
        ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, Ids.of(TacticalMobs.MOD_ID, name));
        Block block = Registry.register(BuiltInRegistries.BLOCK, key, new Shaped(BlockBehaviour.Properties.of()
                .setId(key).strength(2.0F, 6.0F).sound(SoundType.METAL).noOcclusion(), shape, solid));

        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, Ids.of(TacticalMobs.MOD_ID, name));
        Registry.register(BuiltInRegistries.ITEM, itemKey,
                new DeviceItem(block, new Item.Properties().setId(itemKey).useBlockDescriptionPrefix(), kind));
    }

    private static final class DeviceItem extends BlockItem {
        private final Defense.Kind kind;

        DeviceItem(Block block, Item.Properties properties, Defense.Kind kind) {
            super(block, properties);
            this.kind = kind;
        }

        @Override
        public InteractionResult place(BlockPlaceContext context) {
            return Defense.place(context, kind, () -> super.place(context));
        }
    }

    private static final class Shaped extends Block {
        private final VoxelShape shape;
        private final boolean solid;

        Shaped(BlockBehaviour.Properties properties, VoxelShape shape, boolean solid) {
            super(properties);
            this.shape = shape;
            this.solid = solid;
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return shape;
        }

        @Override
        protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return solid ? shape : Shapes.empty();
        }
    }
}
