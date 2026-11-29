package vch.uhc.managers.game;

import java.io.File;
import java.io.FileWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import org.bukkit.Material;

import vch.uhc.UHC;
import vch.uhc.misc.enums.GameState;
import vch.uhc.models.GameStateBackup;
import vch.uhc.models.GameStateBackup.PlayerStateData;
import vch.uhc.models.GameStateBackup.PlayerStatsData;
import vch.uhc.models.GameStateBackup.TeamStateData;
import vch.uhc.models.UHCPlayer;
import vch.uhc.models.UHCTeam;

/**
 * Manages game state backups for pausing and server restarts. Separates game
 * state (runtime) from settings (configuration).
 */
public class BackupManager {

    private final UHC plugin;
    private final Gson gson;
    private final File backupFile;

    public BackupManager() {
        this.plugin = UHC.getPlugin();
        this.gson = new GsonBuilder().setPrettyPrinting().create();
        this.backupFile = new File(plugin.getDataFolder(), "gamestate.json");
    }

    /**
     * Saves the current game state to backup file. Should be called when
     * pausing or before server shutdown.
     */
    public void saveGameState() {
        try {
            if (!plugin.getDataFolder().exists()) {
                plugin.getDataFolder().mkdirs();
            }

            GameStateBackup backup = createBackup();
            String json = gson.toJson(backup);

            try (FileWriter writer = new FileWriter(backupFile, StandardCharsets.UTF_8)) {
                writer.write(json);
                writer.flush();
            }

            plugin.getLogger().info("Game state saved successfully to " + backupFile.getAbsolutePath());
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to save game state", e);
        }
    }

    /**
     * Loads game state from backup file. Should be called when resuming after
     * pause or server restart.
     *
     * @return true if state was loaded successfully, false otherwise
     */
    public boolean loadGameState() {
        try {
            if (!backupFile.exists()) {
                plugin.getLogger().info("No game state backup found");
                return false;
            }

            String json = new String(java.nio.file.Files.readAllBytes(backupFile.toPath()), StandardCharsets.UTF_8);
            GameStateBackup backup = gson.fromJson(json, GameStateBackup.class);
            if (backup == null) {
                plugin.getLogger().warning("Game state backup is empty");
                return false;
            }

            restoreBackup(backup);

            plugin.getLogger().info("Game state loaded successfully from " + backupFile.getAbsolutePath());
            return true;
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to load game state", e);
            return false;
        }
    }

    /**
     * Deletes the backup file. Should be called when game ends normally.
     */
    public void clearBackup() {
        if (backupFile.exists()) {
            backupFile.delete();
            plugin.getLogger().info("Game state backup cleared");
        }
    }

    /**
     * Checks if a backup file exists.
     */
    public boolean hasBackup() {
        return backupFile.exists();
    }

    /**
     * Creates a backup object from current game state.
     */
    private GameStateBackup createBackup() {
        GameStateBackup backup = new GameStateBackup();
        UHCManager uhcManager = plugin.getUHCManager();
        GameTimerManager timerManager = plugin.getGameTimerManager();

        // Save timing state
        backup.setElapsedHours(timerManager.getElapsedHours());
        backup.setElapsedMinutes(timerManager.getElapsedMinutes());
        backup.setElapsedSeconds(timerManager.getElapsedSeconds());

        // Save agreement state
        backup.setAgreementElapsedSeconds(timerManager.getAgreementElapsedSeconds());
        backup.setAgreementActive(timerManager.isAgreementActive());

        // Save buffs state
        backup.setBuffsElapsedSeconds(timerManager.getBuffsElapsedSeconds());
        backup.setBuffsApplied(timerManager.isBuffsApplied());

        // Save skin shuffle state
        backup.setSkinShuffleElapsedSeconds(timerManager.getSkinShuffleElapsedSeconds());

        // Save game state
        backup.setGameState(plugin.getSettings().getGameState());
        backup.setCurrentWorldSize(uhcManager.getCurrentWorldSize());
        backup.setCheckingProximity(timerManager.isCheckingProximity());
        backup.setTeamsFormed(uhcManager.isTeamsFormed());

        // Save game mode / buffs state
        List<String> rushItems = new ArrayList<>();
        List<org.bukkit.Material> currentRushItems = plugin.getGameModeManager().getResourceRushItems();
        if (currentRushItems != null) {
            currentRushItems.forEach(m -> rushItems.add(m.name()));
        }
        backup.setResourceRushItems(rushItems);
        List<String> buffed = new ArrayList<>();
        timerManager.getBuffedPlayers().forEach(uuid -> buffed.add(uuid.toString()));
        backup.setBuffedPlayers(buffed);

        // Save players (all of them, including eliminated ones)
        List<PlayerStateData> playersData = new ArrayList<>();
        for (UHCPlayer player : plugin.getPlayerManager().getAllPlayers()) {
            PlayerStateData data = new PlayerStateData(
                    player.getUuid(),
                    player.getName(),
                    player.getLives(),
                    player.getSpawn(),
                    player.isPlaying(),
                    player.getKills(),
                    player.getDeaths(),
                    player.isIronman(),
                    player.getTeam() != null ? player.getTeam().getName() : null
            );
            playersData.add(data);
        }
        backup.setPlayers(playersData);

        // Save teams
        List<TeamStateData> teamsData = new ArrayList<>();
        for (UHCTeam team : plugin.getTeamManager().getTeams()) {
            List<UUID> memberUUIDs = new ArrayList<>();
            for (UHCPlayer member : team.getMembers()) {
                memberUUIDs.add(member.getUuid());
            }
            TeamStateData teamData = new TeamStateData(team.getName(), memberUUIDs);
            if (team.getLeader() != null) {
                teamData.setLeaderUUID(team.getLeader().getUuid().toString());
            }
            teamsData.add(teamData);
        }
        backup.setTeams(teamsData);

        // Save game stats if exists
        if (uhcManager.getGameStats() != null) {
            backup.setGameStartTime(uhcManager.getGameStats().getGameStartTime());

            java.util.Map<String, PlayerStatsData> statsMap = new java.util.HashMap<>();
            uhcManager.getGameStats().getPlayerStats().forEach((uuid, stats) -> {
                PlayerStatsData data = new PlayerStatsData(
                        stats.getPlayerName(),
                        stats.getKills(),
                        stats.getDeaths(),
                        stats.getSurvivalTime()
                );
                statsMap.put(uuid.toString(), data);
            });
            backup.setPlayerStats(statsMap);
        }

        return backup;
    }

    /**
     * Restores game state from backup object. A running game is restored as
     * PAUSED: players may still be offline after a restart, so an admin
     * resumes it with /uhc resume (or the menu) when everyone is back.
     */
    private void restoreBackup(GameStateBackup backup) {
        UHCManager uhcManager = plugin.getUHCManager();
        GameTimerManager timerManager = plugin.getGameTimerManager();

        timerManager.stop();

        // Restore timing state
        timerManager.setElapsedHours(backup.getElapsedHours());
        timerManager.setElapsedMinutes(backup.getElapsedMinutes());
        timerManager.setElapsedSeconds(backup.getElapsedSeconds());

        // Restore agreement state
        timerManager.setAgreementElapsedSeconds(backup.getAgreementElapsedSeconds());
        timerManager.setAgreementActive(backup.isAgreementActive());

        // Restore buffs state
        timerManager.setBuffsElapsedSeconds(backup.getBuffsElapsedSeconds());
        timerManager.setBuffsApplied(backup.isBuffsApplied());
        Set<UUID> buffed = new HashSet<>();
        if (backup.getBuffedPlayers() != null) {
            backup.getBuffedPlayers().forEach(s -> buffed.add(UUID.fromString(s)));
        }
        timerManager.setBuffedPlayers(buffed);

        // Restore skin shuffle state
        timerManager.setSkinShuffleElapsedSeconds(backup.getSkinShuffleElapsedSeconds());

        // Restore game state
        GameState state = backup.getGameState() != null ? backup.getGameState() : GameState.NONE;
        if (state == GameState.IN_PROGRESS) {
            state = GameState.PAUSED;
        }
        plugin.getSettings().setGameState(state);
        uhcManager.setCurrentWorldSize(backup.getCurrentWorldSize());
        timerManager.setCheckingProximity(backup.isCheckingProximity());
        uhcManager.setTeamsFormed(backup.isTeamsFormed());

        // Clear current players and teams (the real lists, not filtered copies)
        plugin.getTeamManager().clearTeams();
        plugin.getPlayerManager().clear();

        // Restore players
        Map<UUID, UHCPlayer> restored = new HashMap<>();
        for (PlayerStateData data : backup.getPlayers()) {
            UHCPlayer player = new UHCPlayer(UUID.fromString(data.getUuid()), data.getName());
            player.setLives(data.getLives());
            if (data.getSpawn() != null) {
                player.setSpawn(data.getSpawn().toLocation());
            }
            player.setPlaying(data.isPlaying());
            player.setKills(data.getKills());
            player.setDeaths(data.getDeaths());
            player.setIronman(data.isIronman());
            plugin.getPlayerManager().addPlayer(player);
            restored.put(player.getUuid(), player);
        }

        // Restore teams
        for (TeamStateData teamData : backup.getTeams()) {
            List<UHCPlayer> members = new ArrayList<>();
            for (String uuidStr : teamData.getMemberUUIDs()) {
                UHCPlayer player = restored.get(UUID.fromString(uuidStr));
                if (player != null) {
                    members.add(player);
                }
            }

            if (!members.isEmpty()) {
                UHCTeam team = plugin.getTeamManager().createTeam(members.get(0), teamData.getName());
                for (int i = 1; i < members.size(); i++) {
                    plugin.getTeamManager().addPlayer(team, members.get(i));
                }
                if (teamData.getLeaderUUID() != null) {
                    UHCPlayer leader = restored.get(UUID.fromString(teamData.getLeaderUUID()));
                    if (leader != null && leader.getTeam() == team) {
                        team.setLeader(leader);
                    }
                }
            }
        }

        // Restore game stats if exists
        if (backup.getGameStartTime() != null) {
            vch.uhc.models.GameStats gameStats = new vch.uhc.models.GameStats(backup.getGameStartTime());
            if (backup.getPlayerStats() != null) {
                backup.getPlayerStats().forEach((uuidStr, stats) -> {
                    gameStats.recordPlayerStat(
                            UUID.fromString(uuidStr),
                            stats.getPlayerName(),
                            stats.getKills(),
                            stats.getDeaths(),
                            stats.getSurvivalTime()
                    );
                });
            }
            uhcManager.setGameStats(gameStats);
        }

        if (state == GameState.PAUSED) {
            // Recipes and game-mode state live only in memory
            uhcManager.registerItems();
            List<Material> rushItems = new ArrayList<>();
            if (backup.getResourceRushItems() != null) {
                for (String name : backup.getResourceRushItems()) {
                    Material material = Material.matchMaterial(name);
                    if (material != null) {
                        rushItems.add(material);
                    }
                }
            }
            plugin.getGameModeManager().restore(timerManager.getTotalElapsedSeconds(), rushItems);
            plugin.getLogger().info("Game restored as PAUSED. Use /uhc resume to continue.");
        }
    }
}
