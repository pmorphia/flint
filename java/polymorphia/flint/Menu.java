package polymorphia.flint;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;

/** A chest-shaped window whose items are buttons. Nothing can be taken out of it. */
public final class Menu {
    private record Button(Handler handler, String data) {}

    private final String title;
    private final int rows;
    final SimpleContainer items;
    private final Button[] buttons;

    Menu(String title, int rows) {
        if (rows < 1 || rows > 6)
            throw new IllegalArgumentException("a menu has 1 to 6 rows, not " + rows);
        this.title = title;
        this.rows = rows;
        items = new SimpleContainer(rows * 9);
        buttons = new Button[rows * 9];
    }

    void put(int slot, ItemStack stack, Handler handler, String data) {
        if (slot < 0 || slot >= buttons.length)
            throw new IllegalArgumentException("slot " + slot + " is outside a menu of " + buttons.length);
        items.setItem(slot, stack);
        buttons[slot] = handler == null ? null : new Button(handler, data);
    }

    void open(ServerPlayer player) {
        MenuType<?>[] types = {
            MenuType.GENERIC_9x1, MenuType.GENERIC_9x2, MenuType.GENERIC_9x3,
            MenuType.GENERIC_9x4, MenuType.GENERIC_9x5, MenuType.GENERIC_9x6
        };
        player.openMenu(new SimpleMenuProvider(
                (id, inventory, p) -> new Window(types[rows - 1], id, inventory), Text.of(title)));
    }

    private final class Window extends ChestMenu {
        Window(MenuType<?> type, int id, Inventory inventory) {
            super(type, id, inventory, items, rows);
        }

        @Override
        public void clicked(int slot, int button, ContainerInput input, net.minecraft.world.entity.player.Player player) {
            // Every click is undone for the client, so items cannot be moved, only pressed.
            sendAllDataToRemote();
            if (slot >= 0 && slot < buttons.length && buttons[slot] != null && player instanceof ServerPlayer p)
                buttons[slot].handler.call(Player.of(p), buttons[slot].data);
        }

        @Override
        public ItemStack quickMoveStack(net.minecraft.world.entity.player.Player player, int slot) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean stillValid(net.minecraft.world.entity.player.Player player) {
            return true;
        }
    }
}
