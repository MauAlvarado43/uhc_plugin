package vch.uhc.managers.ui;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/**
 * Marks an inventory as a UHC menu and remembers which menu it is.
 * Identifying menus by holder (instead of by title) avoids catching other
 * inventories whose title happens to contain "UHC", and keeps the context
 * attached to the open inventory instead of a separate per-player map.
 */
public class UHCMenuHolder implements InventoryHolder {

    private final String context;
    private Inventory inventory;

    public UHCMenuHolder(String context) {
        this.context = context;
    }

    /**
     * @return the menu identifier, e.g. "MAIN", "TIME:Game", "TEAMS".
     */
    public String getContext() {
        return context;
    }

    void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
