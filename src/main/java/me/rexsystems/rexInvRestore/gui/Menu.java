package me.rexsystems.rexInvRestore.gui;

import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;

/**
 * A read-only menu. Every click in it is cancelled and handed to {@link #click}.
 */
public abstract class Menu implements InventoryHolder {

    protected Inventory inventory;
    protected final Map<Integer, String> actions = new HashMap<>();

    /**
     * Puts a button in its slot and remembers which action the slot runs.
     */
    protected void place(String action, int slot, ItemStack item) {
        if (inventory == null || slot < 0 || slot >= inventory.getSize()) {
            return;
        }
        inventory.setItem(slot, item);
        actions.put(slot, action);
    }

    protected void fill(int from, int to, ItemStack filler) {
        for (int slot = from; slot <= to && slot < inventory.getSize(); slot++) {
            inventory.setItem(slot, filler.clone());
        }
    }

    protected String action(int slot) {
        return actions.get(slot);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    public abstract void click(Player viewer, int slot, ClickType click);

    public void open(Player viewer) {
        viewer.openInventory(inventory);
    }
}
