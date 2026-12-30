package dev.tacticalmobs.content;

import net.minecraft.ChatFormatting;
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
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Окно на основе сундука: работает без клиентского кода. Предметы в нём служат кнопками и не вынимаются. */
final class Gui extends ChestMenu {
    private static final int SIZE = 54;

    private final SimpleContainer box;
    private final Consumer<Gui> layout;
    private final Map<Integer, Runnable> actions = new HashMap<>();

    private Gui(int id, Inventory inventory, SimpleContainer box, Consumer<Gui> layout) {
        super(MenuType.GENERIC_9x6, id, inventory, box, 6);
        this.box = box;
        this.layout = layout;
        redraw();
    }

    static void open(ServerPlayer p, Object title, Consumer<Gui> layout) {
        p.openMenu(new SimpleMenuProvider(
                (id, inventory, player) -> new Gui(id, inventory, new SimpleContainer(SIZE), layout),
                text(title)));
    }

    private void redraw() {
        box.clearContent();
        actions.clear();
        layout.accept(this);
    }

    void put(int slot, ItemStack icon) {
        box.setItem(slot, icon);
    }

    void button(int slot, ItemStack icon, Runnable action) {
        put(slot, icon);
        actions.put(slot, action);
    }

    static ItemStack icon(String item, Object name, Object... lore) {
        var found = Loot.item("minecraft:" + item);
        ItemStack stack = new ItemStack(found != null ? found : Loot.item("minecraft:paper"));
        return decorate(stack, name, lore);
    }

    static ItemStack decorate(ItemStack stack, Object name, Object... lore) {
        stack.set(DataComponents.CUSTOM_NAME, text(name));
        List<Component> lines = new ArrayList<>();
        for (Object line : lore) lines.add(text(line));
        stack.set(DataComponents.LORE, new ItemLore(lines));
        return stack;
    }

    /** Строка как есть, готовый компонент (перевод) без изменений. */
    private static Component text(Object value) {
        return value instanceof Component c ? c : Component.literal(String.valueOf(value));
    }

    /** Перевод по языку клиента. Цвет задаётся стилем, чтобы действовал и на подставленные части. */
    static Component tr(ChatFormatting color, String key, Object... args) {
        return Component.translatable(key, args).withStyle(color);
    }

    @Override
    public void clicked(int slotId, int button, ContainerInput input, Player player) {
        // super не вызываем: ничего нельзя ни взять, ни положить; сервер сам вернёт клиенту своё состояние
        if (input != ContainerInput.PICKUP) return;
        Runnable action = actions.get(slotId);
        if (action != null) {
            action.run();
            redraw();
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }
}
