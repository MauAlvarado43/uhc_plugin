package vch.uhc.managers.game;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;

import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.title.Title;
import vch.uhc.UHC;
import vch.uhc.managers.player.PlayerManager;
import vch.uhc.managers.player.TeamManager;
import vch.uhc.misc.Messages;
import vch.uhc.misc.Settings;
import vch.uhc.misc.constants.GameConstants;
import vch.uhc.misc.enums.GameState;
import vch.uhc.misc.enums.TeamMode;
import vch.uhc.models.GameStats;
import vch.uhc.models.UHCPlayer;
import vch.uhc.models.UHCTeam;

/**
 * Orchestrates UHC game sessions. Coordinates between various sub-managers
 * (World, Timer, Scoreboard).
 */
public class UHCManager {

    private final UHC plugin;
    private final Settings settings;
    private final PlayerManager playerManager;
    private final TeamManager teamManager;

    private int currentWorldSize;
    private boolean teamsFormed = false;
    private GameStats gameStats;

    /**
     * Cumulative seconds each pair of players has spent close to each other
     * (IN_GAME team mode). Keyed by both UUIDs in sorted order.
     */
    private final Map<String, Integer> proximitySeconds = new HashMap<>();

    public UHCManager() {
        this.plugin = UHC.getPlugin();
        this.settings = plugin.getSettings();
        this.playerManager = plugin.getPlayerManager();
        this.teamManager = plugin.getTeamManager();
    }

    /**
     * Starts the UHC game, initializing all systems, rules and players.
     *
     * @return false if a game is already running or paused.
     */
    public boolean start() {
        GameState state = settings.getGameState();
        if (state == GameState.IN_PROGRESS || state == GameState.PAUSED) {
            return false;
        }

        // Clean up anything left from a previous game
        plugin.getGameModeManager().cleanup();
        plugin.getGameTimerManager().reset();
        plugin.getCombatTracker().clearAll();
        plugin.getSkinManager().clearAssignments();
        plugin.getBackupManager().clearBackup();
        proximitySeconds.clear();
        if (settings.getTeamMode() != TeamMode.MANUAL) {
            teamManager.clearTeams();
        }

        settings.setGameState(GameState.IN_PROGRESS);
        currentWorldSize = settings.getMaxWorldSize();
        teamsFormed = false;
        gameStats = new GameStats();

        registerItems();
        plugin.getGameModeManager().initializeGameMode();

        prepareGame();
        prepareTeams();
        preparePlayers();

        plugin.getGameTimerManager().start();
        plugin.getScoreboardManager().updateAllScoreboards();
        return true;
    }

    /**
     * Registers the recipes of every enabled custom item.
     */
    public void registerItems() {
        settings.getItems().forEach(item -> {
            if (Bukkit.getRecipe(item.getKey()) == null && item.isEnabled()) {
                item.register();
            }
        });
    }

    /**
     * Pauses the game by changing state and stopping timers.
     *
     * @return true if the game was paused.
     */
    public boolean pause() {
        if (settings.getGameState() == GameState.IN_PROGRESS) {
            settings.setGameState(GameState.PAUSED);
            plugin.getGameTimerManager().stop();
            // Save a backup so a crash while paused does not lose the game
            plugin.getBackupManager().saveGameState();
            broadcast(Messages.MAIN_GAME_PAUSED());
            return true;
        }
        return false;
    }

    /**
     * Resumes a paused game.
     *
     * @return true if the game was resumed.
     */
    public boolean resume() {
        if (settings.getGameState() == GameState.PAUSED) {
            settings.setGameState(GameState.IN_PROGRESS);
            plugin.getGameTimerManager().start();
            broadcast(Messages.MAIN_GAME_RESUMED());
            return true;
        }
        return false;
    }

    /**
     * Cancels the current game and resets state.
     */
    public void cancel() {
        settings.setGameState(GameState.NONE);
        cleanupAfterGame();
        broadcast(Messages.MAIN_GAME_CANCELLED());
    }

    private void cleanupAfterGame() {
        plugin.getGameTimerManager().stop();
        plugin.getGameModeManager().cleanup();
        plugin.getSkinManager().restoreAllSkins();
        plugin.getCombatTracker().clearAll();
        plugin.getBackupManager().clearBackup();
        proximitySeconds.clear();
    }

    /**
     * Re-loads many game components and forces a language refresh.
     */
    public void reload() {
        settings.load();
        // Apply the language from the reloaded settings (it may have changed)
        plugin.getLanguageManager().loadLanguage(settings.getLanguage());
    }

    private void prepareGame() {
        World world = Bukkit.getWorld("world");
        if (world != null) {
            world.setStorm(false);
            world.setThundering(false);
            world.setWeatherDuration(GameConstants.MAX_WEATHER_DURATION);
            world.setTime(GameConstants.DAY_TIME);
            world.setGameRule(GameRules.ADVANCE_TIME, true);
            world.setGameRule(GameRules.ADVANCE_WEATHER, true);
            world.setGameRule(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0);
            world.setGameRule(GameRules.NATURAL_HEALTH_REGENERATION, false);
            world.setGameRule(GameRules.SPAWN_MOBS, true);
            world.setDifficulty(Difficulty.HARD);
            plugin.getWorldManager().setBorderCenter(0, 0);
            plugin.getWorldManager().setBorderSize(settings.getMaxWorldSize() * 2.0);
        }
    }

    /**
     * Periodically called to check win conditions.
     */
    public void checkGameState() {
        if (settings.getGameState() != GameState.IN_PROGRESS) {
            return;
        }

        // Skip check if game just started
        if (plugin.getGameTimerManager().getTotalElapsedSeconds() < 5) {
            return;
        }

        plugin.getGameModeManager().checkWinCondition();
        if (settings.getGameState() != GameState.IN_PROGRESS) {
            return;
        }

        checkWinCondition();
    }

    /**
     * Handles in-game teaming logic based on proximity: two players that stay
     * within {@link GameConstants#IN_GAME_TEAM_DISTANCE} blocks for a
     * cumulative {@link GameConstants#IN_GAME_TEAM_SECONDS} seconds are teamed
     * up.
     */
    public void checkInGameTeamsState() {
        if (settings.getTeamMode() != TeamMode.IN_GAME || !plugin.getGameTimerManager().isCheckingProximity() || settings.getTeamSize() <= 1) {
            return;
        }

        List<UHCPlayer> players = plugin.getPlayerManager().getPlayers();
        for (int i = 0; i < players.size(); i++) {
            UHCPlayer p1 = players.get(i);
            Player b1 = Bukkit.getPlayer(p1.getUuid());
            if (b1 == null || !p1.isAlive()) {
                continue;
            }

            for (int j = i + 1; j < players.size(); j++) {
                UHCPlayer p2 = players.get(j);
                Player b2 = Bukkit.getPlayer(p2.getUuid());
                if (b2 == null || !p2.isAlive()) {
                    continue;
                }

                if (!teamManager.canPlayersJoinTeam(p1, p2)) {
                    continue;
                }

                Location l1 = b1.getLocation();
                Location l2 = b2.getLocation();
                if (l1.getWorld() == null || !l1.getWorld().equals(l2.getWorld())) {
                    continue;
                }

                if (l1.distanceSquared(l2) <= GameConstants.IN_GAME_TEAM_DISTANCE * GameConstants.IN_GAME_TEAM_DISTANCE) {
                    String key = pairKey(p1, p2);
                    int seconds = proximitySeconds.merge(key, 1, Integer::sum);
                    if (seconds >= GameConstants.IN_GAME_TEAM_SECONDS) {
                        proximitySeconds.remove(key);
                        handleProximityTeam(p1, p2, b1, b2);
                    }
                }
            }
        }
    }

    private String pairKey(UHCPlayer a, UHCPlayer b) {
        String ua = a.getUuid().toString();
        String ub = b.getUuid().toString();
        return ua.compareTo(ub) < 0 ? ua + ":" + ub : ub + ":" + ua;
    }

    private void handleProximityTeam(UHCPlayer p1, UHCPlayer p2, Player b1, Player b2) {
        if (p1.getTeam() == null && p2.getTeam() == null) {
            UHCTeam team = teamManager.createTeam(p1, teamManager.nextTeamName());
            teamManager.addPlayer(team, p2);
            notifyTeamFormation(team);
        } else if (p1.getTeam() != null && p2.getTeam() == null) {
            if (p1.getTeam().getMembers().size() < settings.getTeamSize()) {
                teamManager.addPlayer(p1.getTeam(), p2);
                b2.sendMessage(Messages.TEAM_JOINED(p1.getTeam().getName()));
            }
        } else if (p1.getTeam() == null && p2.getTeam() != null) {
            if (p2.getTeam().getMembers().size() < settings.getTeamSize()) {
                teamManager.addPlayer(p2.getTeam(), p1);
                b1.sendMessage(Messages.TEAM_JOINED(p2.getTeam().getName()));
            }
        }
    }

    private void notifyTeamFormation(UHCTeam team) {
        String msg = Messages.TEAM_FORMED(team.getName());
        team.getMembers().forEach(m -> {
            Player p = Bukkit.getPlayer(m.getUuid());
            if (p != null) {
                p.sendMessage(msg);
            }
        });
    }

    private void prepareTeams() {
        if (settings.getTeamMode() != TeamMode.AUTO) {
            return;
        }

        List<UHCPlayer> uhcPlayers = new ArrayList<>(playerManager.getPlayers());
        if (uhcPlayers.isEmpty()) {
            return;
        }
        Collections.shuffle(uhcPlayers);

        int teamSize = Math.max(1, settings.getTeamSize());
        int teamCount = (int) Math.ceil(uhcPlayers.size() / (double) teamSize);

        List<UHCTeam> created = new ArrayList<>();
        for (int i = 0; i < uhcPlayers.size(); i++) {
            UHCPlayer player = uhcPlayers.get(i);
            int teamIndex = i % teamCount;

            if (i < teamCount) {
                created.add(teamManager.createTeam(player, "Team " + (teamIndex + 1)));
            } else {
                UHCTeam team = created.get(teamIndex);
                if (team.getMembers().size() < teamSize) {
                    teamManager.addPlayer(team, player);
                }
            }
        }
    }

    private void preparePlayers() {
        List<Location> spawns = plugin.getWorldManager().getSpawns();
        List<UHCTeam> teams = teamManager.getTeams();

        for (int i = 0; i < teams.size(); i++) {
            UHCTeam team = teams.get(i);
            Location loc = spawns.isEmpty() ? null : spawns.get(i % spawns.size()).clone();
            for (UHCPlayer player : team.getMembers()) {
                if (player.isPlaying()) {
                    setupPlayer(player, loc);
                }
            }
        }

        // Handle players without team
        playerManager.getPlayers().stream()
                .filter(p -> p.getTeam() == null)
                .forEach(p -> setupPlayer(p, spawns.isEmpty() ? null
                : spawns.get((int) (Math.random() * spawns.size())).clone()));

        // In IN_GAME mode teams are formed while playing
        teamsFormed = settings.getTeamMode() != TeamMode.IN_GAME || settings.getTeamSize() <= 1;
    }

    private void setupPlayer(UHCPlayer player, Location loc) {
        player.setSpawn(loc);
        player.setLives(settings.getPlayerLives());
        player.setKills(0);
        player.setDeaths(0);
        player.setIronman(true);

        Player bp = Bukkit.getPlayer(player.getUuid());
        if (bp != null) {
            // Reset leftovers from a previous game (spectator mode, buffs, effects)
            bp.setGameMode(org.bukkit.GameMode.SURVIVAL);
            for (PotionEffect effect : bp.getActivePotionEffects()) {
                bp.removePotionEffect(effect.getType());
            }
            AttributeInstance maxHealth = bp.getAttribute(Attribute.MAX_HEALTH);
            if (maxHealth != null) {
                maxHealth.setBaseValue(GameConstants.DEFAULT_MAX_HEALTH);
                bp.setHealth(maxHealth.getValue());
            }
            bp.setFoodLevel(20);
            bp.setSaturation(5f);
            bp.setFireTicks(0);

            if (loc != null) {
                bp.teleport(loc);
            }
            bp.getInventory().addItem(new ItemStack(Material.OAK_BOAT));
        }
    }

    private void checkWinCondition() {
        List<UHCPlayer> alivePlayers = playerManager.getPlayers().stream()
                .filter(p -> p.isPlaying() && p.isAlive())
                .toList();

        if (alivePlayers.isEmpty()) {
            declareDraw();
            return;
        }

        List<UHCTeam> aliveTeams = teamManager.getTeams().stream()
                .filter(t -> t.getMembers().stream().anyMatch(p -> p.isPlaying() && p.isAlive()))
                .toList();

        if (aliveTeams.size() == 1 && alivePlayers.stream().allMatch(p -> p.getTeam() == aliveTeams.get(0))) {
            declareTeamWinner(aliveTeams.get(0));
        } else if (aliveTeams.isEmpty() && alivePlayers.size() == 1) {
            declarePlayerWinner(alivePlayers.get(0));
        }
    }

    public void declarePlayerWinner(UHCPlayer winner) {
        endGame(winner.getName(), Messages.VICTORY_WINNER_SOLO(winner.getName()),
                Messages.VICTORY_PLAYER_TITLE(winner.getName()));
    }

    public void declareTeamWinner(UHCTeam team) {
        endGame(team.getName(), Messages.VICTORY_WINNING_TEAM(team.getName()),
                Messages.VICTORY_TEAM_TITLE(team.getName()));
    }

    private void endGame(String winnerName, String broadcastMsg, String titleMsg) {
        if (settings.getGameState() == GameState.ENDED) {
            return;
        }
        settings.setGameState(GameState.ENDED);
        cleanupAfterGame();
        if (gameStats == null) {
            gameStats = new GameStats();
        }
        gameStats.setGameEndTime(System.currentTimeMillis());
        gameStats.setWinner(winnerName);

        broadcast("");
        broadcast(Messages.VICTORY_HEADER());
        broadcast(broadcastMsg);
        broadcast(Messages.VICTORY_GAME_DURATION(gameStats.getFormattedDuration()));
        broadcast("");

        Bukkit.getOnlinePlayers().forEach(p -> sendTitle(p, titleMsg, Messages.VICTORY_TITLE_WON()));
    }

    private void declareDraw() {
        if (settings.getGameState() == GameState.ENDED) {
            return;
        }
        settings.setGameState(GameState.ENDED);
        cleanupAfterGame();
        if (gameStats == null) {
            gameStats = new GameStats();
        }
        gameStats.setGameEndTime(System.currentTimeMillis());
        gameStats.setWinner("Draw");

        broadcast(Messages.DRAW_HEADER());
        Bukkit.getOnlinePlayers().forEach(p -> sendTitle(p, Messages.DRAW_TITLE_SCREEN(), Messages.DRAW_NO_WINNER()));
    }

    private void broadcast(String message) {
        if (message == null) {
            return;
        }
        Bukkit.broadcast(LegacyComponentSerializer.legacySection().deserialize(message));
    }

    private void sendTitle(Player player, String title, String subtitle) {
        Title t = Title.title(
                LegacyComponentSerializer.legacySection().deserialize(title),
                LegacyComponentSerializer.legacySection().deserialize(subtitle),
                Title.Times.times(Duration.ofMillis(500), Duration.ofMillis(3500), Duration.ofMillis(1000)));
        player.showTitle(t);
    }

    // Getters and Setters
    public GameStats getGameStats() {
        return gameStats;
    }

    public void setGameStats(GameStats s) {
        this.gameStats = s;
    }

    public int getCurrentWorldSize() {
        return currentWorldSize;
    }

    public void setCurrentWorldSize(int s) {
        this.currentWorldSize = s;
    }

    /**
     * Checks if teams have already been formed.
     *
     * @return true if teams are locked in.
     */
    public boolean isTeamsFormed() {
        return teamsFormed;
    }

    /**
     * Sets whether teams are considered formed.
     */
    public void setTeamsFormed(boolean f) {
        this.teamsFormed = f;
    }
}
