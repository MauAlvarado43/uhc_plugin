package vch.uhc.listeners.ui;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;

import vch.uhc.UHC;
import vch.uhc.managers.ui.UHCMenuHolder;
import vch.uhc.misc.BaseListener;

public class MenuListener extends BaseListener {

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof UHCMenuHolder holder)) {
            return;
        }

        // Nothing can be moved while a UHC menu is open (also blocks shift-click
        // and number-key swaps from the player's own inventory)
        e.setCancelled(true);

        if (!(e.getWhoClicked() instanceof Player player)) {
            return;
        }

        // Only clicks on the menu itself trigger actions. Raw slots beyond the
        // top inventory belong to the player's own inventory.
        int rawSlot = e.getRawSlot();
        if (rawSlot < 0 || rawSlot >= e.getView().getTopInventory().getSize()) {
            return;
        }

        UHC.getPlugin().getMenuManager().handleMenuClick(
                player, rawSlot, e.isLeftClick(), e.isShiftClick(), holder.getContext());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof UHCMenuHolder) {
            e.setCancelled(true);
        }
    }
}
