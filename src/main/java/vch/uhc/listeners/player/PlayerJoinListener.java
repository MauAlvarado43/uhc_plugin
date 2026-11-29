package vch.uhc.listeners.player;

import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerJoinEvent;

import vch.uhc.UHC;
import vch.uhc.misc.BaseListener;
import vch.uhc.misc.enums.GameState;
import vch.uhc.models.UHCPlayer;

/**
 * Handles player join events.
 * Creates UHC player instances for new players and puts players that are not
 * alive in the current game into spectator mode.
 */
public class PlayerJoinListener extends BaseListener {

    @org.bukkit.event.EventHandler
    public void onPlayerJoin(PlayerJoinEvent e) {

        Player p = e.getPlayer();
        // Creates the UHCPlayer if missing. While a game is running, new
        // players are created with 0 lives so they don't count as alive.
        UHCPlayer uhcPlayer = UHC.getPlugin().getPlayerManager().getPlayerByUUID(p.getUniqueId());
        if (uhcPlayer == null) {
            return;
        }

        GameState state = UHC.getPlugin().getSettings().getGameState();
        if (state != GameState.IN_PROGRESS && state != GameState.PAUSED) {
            return;
        }

        if (!uhcPlayer.isPlaying() || !uhcPlayer.isAlive()) {
            p.setGameMode(GameMode.SPECTATOR);
            return;
        }

        UHC.getPlugin().getGameModeManager().addPlayerToBossBar(p);
        UHC.getPlugin().getGameTimerManager().applyBuffsIfPending(p);
    }

}
