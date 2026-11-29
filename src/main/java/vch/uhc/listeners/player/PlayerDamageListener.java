package vch.uhc.listeners.player;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageEvent;

import vch.uhc.UHC;
import vch.uhc.misc.BaseListener;
import vch.uhc.misc.enums.GameState;

public class PlayerDamageListener extends BaseListener {

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerDamage(EntityDamageEvent e) {
        if (UHC.getPlugin().getSettings().getGameState() != GameState.IN_PROGRESS) {
            return;
        }

        if (!(e.getEntity() instanceof Player bukkitPlayer) || e.getFinalDamage() <= 0) {
            return;
        }

        vch.uhc.models.UHCPlayer uhcPlayer = UHC.getPlugin().getPlayerManager().getPlayerByUUID(bukkitPlayer.getUniqueId());

        if (uhcPlayer != null && uhcPlayer.isPlaying()) {
            UHC.getPlugin().getStatsManager().markAsDamaged(uhcPlayer);
        }
    }
}
