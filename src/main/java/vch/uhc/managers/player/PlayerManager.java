package vch.uhc.managers.player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import vch.uhc.UHC;
import vch.uhc.misc.enums.GameState;
import vch.uhc.models.UHCPlayer;

/**
 * Manages UHC player instances and provides player lookup functionality.
 * Backed by a copy-on-write list because it is also read from the async chat
 * thread.
 */
public class PlayerManager {

    private final List<UHCPlayer> players = new CopyOnWriteArrayList<>();

    /**
     * Adds a new player to the manager.
     *
     * @param player The UHCPlayer instance to add.
     */
    public void addPlayer(UHCPlayer player) {
        players.add(player);
    }

    /**
     * Removes a player from the manager.
     *
     * @param player The UHCPlayer instance to remove.
     */
    public void removePlayer(UHCPlayer player) {
        players.remove(player);
    }

    /**
     * Removes every tracked player.
     */
    public void clear() {
        players.clear();
    }

    /**
     * Retrieves all players who are participating in the UHC (not opted out
     * via /uhc leave). Eliminated players are still returned, with 0 lives.
     *
     * @return A list of participating UHCPlayers.
     */
    public ArrayList<UHCPlayer> getPlayers() {
        return players.stream().filter(UHCPlayer::isPlaying).collect(Collectors.toCollection(ArrayList::new));
    }

    /**
     * Retrieves every tracked player, including those who opted out.
     *
     * @return A list of all UHCPlayers.
     */
    public ArrayList<UHCPlayer> getAllPlayers() {
        return new ArrayList<>(players);
    }

    /**
     * Finds a UHCPlayer by their UUID. If not found and the player is online,
     * it creates a new UHCPlayer instance. Players created while a game is
     * running start with 0 lives so they do not count as alive participants.
     *
     * @param uuid The UUID of the player.
     * @return The UHCPlayer instance, or null if not found and offline.
     */
    public UHCPlayer getPlayerByUUID(UUID uuid) {

        for (UHCPlayer player : players) {
            if (player.getUuid().equals(uuid)) {
                return player;
            }
        }

        Player bukkitPlayer = Bukkit.getPlayer(uuid);
        if (bukkitPlayer != null) {
            UHCPlayer newPlayer = new UHCPlayer(bukkitPlayer.getUniqueId(), bukkitPlayer.getName());
            if (isGameRunning()) {
                newPlayer.setLives(0);
            }
            players.add(newPlayer);
            return newPlayer;
        }
        return null;

    }

    private boolean isGameRunning() {
        UHC plugin = UHC.getPlugin();
        if (plugin == null || plugin.getSettings() == null) {
            return false;
        }
        GameState state = plugin.getSettings().getGameState();
        return state == GameState.IN_PROGRESS || state == GameState.PAUSED;
    }

}
