package vch.uhc.listeners.player;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.potion.PotionEffectType;

import vch.uhc.UHC;
import vch.uhc.misc.BaseListener;

public class AFKListener extends BaseListener {

    @EventHandler
    public void onPlayerMove(PlayerMoveEvent e) {
        Player player = e.getPlayer();

        if (UHC.getPlugin().getAFKManager().isAFK(player.getUniqueId())) {
            if (e.getFrom().getX() != e.getTo().getX() ||
                e.getFrom().getY() != e.getTo().getY() ||
                e.getFrom().getZ() != e.getTo().getZ()) {
                e.setCancelled(true);
            }
        }
    }

    /**
     * Leaving while AFK clears the AFK state. Walk speed is stored in the
     * player data, so otherwise the player would stay frozen after a restart.
     */
    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent e) {
        Player player = e.getPlayer();
        if (UHC.getPlugin().getAFKManager().isAFK(player.getUniqueId())) {
            UHC.getPlugin().getAFKManager().toggleAFK(player);
        }
        UHC.getPlugin().getMenuManager().cleanupPlayer(player.getUniqueId());
    }

    /**
     * Repairs players left frozen by an AFK state that was lost (crash,
     * reload) before they could leave AFK.
     */
    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent e) {
        Player player = e.getPlayer();
        if (!UHC.getPlugin().getAFKManager().isAFK(player.getUniqueId()) && player.getWalkSpeed() == 0.0f) {
            player.setWalkSpeed(0.2f);
            player.setFlySpeed(0.1f);
            player.removePotionEffect(PotionEffectType.BLINDNESS);
        }
    }
}
