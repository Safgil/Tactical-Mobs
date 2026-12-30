package dev.tacticalmobs.content;

import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

import java.util.ArrayList;
import java.util.List;

/** Рюкзак путешественника: 18 слотов, содержимое хранится в самом предмете. */
final class Backpack extends ChestMenu {
    private static final int SIZE = 18;
    private static final String ID = "traveler_backpack";

    private final SimpleContainer box;
    private final ItemStack bag;

    private Backpack(int id, Inventory inventory, SimpleContainer box, ItemStack bag) {
        super(MenuType.GENERIC_9x2, id, inventory, box, 2);
        this.box = box;
        this.bag = bag;
    }

    static void open(ServerPlayer p, ItemStack bag) {
        SimpleContainer box = new SimpleContainer(SIZE);
        NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        ItemContainerContents saved = bag.get(DataComponents.CONTAINER);
        if (saved != null) saved.copyInto(items);
        for (int i = 0; i < SIZE; i++) box.setItem(i, items.get(i));
        p.openMenu(new SimpleMenuProvider(
                (id, inventory, player) -> new Backpack(id, inventory, box, bag),
                Component.translatable("Рюкзак")));
    }

    private void save() {
        List<ItemStack> items = new ArrayList<>(SIZE);
        for (int i = 0; i < SIZE; i++) items.add(box.getItem(i).copy());
        bag.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
    }

    @Override
    public void clicked(int slotId, int button, ContainerInput input, Player player) {
        // рюкзаки нельзя ни двигать, пока окно открыто, ни класть друг в друга
        if (slotId >= 0 && slotId < slots.size() && Artifacts.id(slots.get(slotId).getItem()).equals(ID)) return;
        if (input == ContainerInput.SWAP && Artifacts.id(player.getInventory().getItem(button)).equals(ID)) return;
        super.clicked(slotId, button, input, player);
        save();
    }

    @Override
    public void removed(Player player) {
        save();
        super.removed(player);
    }

    @Override
    public boolean stillValid(Player player) {
        return player.isAlive() && (player.getMainHandItem() == bag || player.getOffhandItem() == bag);
    }
}
