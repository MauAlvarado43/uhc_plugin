package vch.uhc.misc;

import java.io.File;
import java.io.FileWriter;
import java.util.logging.Level;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import vch.uhc.UHC;
import vch.uhc.misc.constants.GameConstants;
import vch.uhc.misc.enums.BorderType;
import vch.uhc.misc.enums.EliminationMode;
import vch.uhc.misc.enums.GameMode;
import vch.uhc.misc.enums.GameState;
import vch.uhc.misc.enums.TeamMode;

/**
 * Game configuration settings manager. Handles persistence and access to game
 * parameters.
 */
public class Settings {

    private transient final Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private transient final File settingsFile = new File(UHC.getPlugin().getDataFolder(), GameConstants.SETTINGS_FILE_NAME);

    private int maxWorldSize = GameConstants.DEFAULT_MAX_WORLD_SIZE;
    private int minWorldSize = GameConstants.DEFAULT_MIN_WORLD_SIZE;

    private int gameHours = 0;
    private int gameMinutes = 0;
    private int gameSeconds = 0;

    private int agreementHours = 0;
    private int agreementMinutes = 0;
    private int agreementSeconds = 0;

    private int minWorldBorderHours = 0;
    private int minWorldBorderMinutes = 0;
    private int minWorldBorderSeconds = 0;

    private int maxTeamInGameHours = 0;
    private int maxTeamInGameMinutes = 0;
    private int maxTeamInGameSeconds = 0;

    private int endPortalHours = 0;
    private int endPortalMinutes = GameConstants.DEFAULT_END_PORTAL_TIME_MINUTES;
    private int endPortalSeconds = 0;

    private boolean shulkerEnabled = false;
    private int shulkerHours = 0;
    private int shulkerMinutes = GameConstants.DEFAULT_SHULKER_TIME_MINUTES;
    private int shulkerSeconds = 0;

    private boolean locatorBarEnabled = false;
    private int locatorBarHours = 0;
    private int locatorBarMinutes = GameConstants.DEFAULT_LOCATOR_BAR_TIME_MINUTES;
    private int locatorBarSeconds = 0;

    private boolean buffsEnabled = false;
    private int buffsHours = 0;
    private int buffsMinutes = GameConstants.DEFAULT_BUFFS_TIME_MINUTES;
    private int buffsSeconds = 0;
    private double extraHearts = GameConstants.DEFAULT_EXTRA_HEARTS;

    private double maxHealth = GameConstants.DEFAULT_CONFIGURABLE_MAX_HEALTH;

    private boolean skinShuffleEnabled = true;
    private int skinShuffleHours = 0;
    private int skinShuffleMinutes = GameConstants.DEFAULT_SKIN_SHUFFLE_TIME_MINUTES;
    private int skinShuffleSeconds = 0;

    private boolean gradualBorderEnabled = true;
    private BorderType borderType = BorderType.GRADUAL;

    // Threshold border settings (only used when borderType == THRESHOLD)
    private int thresholdStartHours = 0;
    private int thresholdStartMinutes = 0;
    private int thresholdStartSeconds = 0;
    private int thresholdEndHours = 0;
    private int thresholdEndMinutes = 0;
    private int thresholdEndSeconds = 0;

    // Runtime state, not configuration: never written to settings.json
    private transient GameState gameStatus = GameState.NONE;
    private GameMode gameMode = GameMode.PVP;

    private TeamMode teamMode = TeamMode.MANUAL;
    private int teamSize = GameConstants.DEFAULT_TEAM_SIZE;

    private int playerLives = GameConstants.DEFAULT_PLAYER_LIVES;

    private EliminationMode eliminationMode = EliminationMode.SPECTATOR;

    private String brandName = "UHC";
    private String language = "en";

    /** Keys of custom items whose recipe is disabled (persisted). */
    private java.util.List<String> disabledItems = new java.util.ArrayList<>();

    private final transient java.util.ArrayList<BaseItem> items = new java.util.ArrayList<>(java.util.Arrays.asList(
            new vch.uhc.items.DragonBreath(),
            new vch.uhc.items.GlisteringMelonSlice(),
            new vch.uhc.items.SuperGoldenApple(),
            new vch.uhc.items.HyperGoldenApple(),
            new vch.uhc.items.PlayerGoldenApple()
    ));

    public void setMaxWorldSize(int maxWorldSize) {
        this.maxWorldSize = maxWorldSize;
    }

    public int getMaxWorldSize() {
        return maxWorldSize;
    }

    public void setMinWorldSize(int minWorldSize) {
        this.minWorldSize = minWorldSize;
    }

    public int getMinWorldSize() {
        return minWorldSize;
    }

    public void setGameHours(int gameHours) {
        this.gameHours = gameHours;
    }

    public int getGameHours() {
        return gameHours;
    }

    public void setGameMinutes(int gameMinutes) {
        this.gameMinutes = gameMinutes;
    }

    public int getGameMinutes() {
        return gameMinutes;
    }

    public void setGameSeconds(int gameSeconds) {
        this.gameSeconds = gameSeconds;
    }

    public int getGameSeconds() {
        return gameSeconds;
    }

    public void setAgreementHours(int agreementHours) {
        this.agreementHours = agreementHours;
    }

    public int getAgreementHours() {
        return agreementHours;
    }

    public void setAgreementMinutes(int agreementMinutes) {
        this.agreementMinutes = agreementMinutes;
    }

    public int getAgreementMinutes() {
        return agreementMinutes;
    }

    public void setAgreementSeconds(int agreementSeconds) {
        this.agreementSeconds = agreementSeconds;
    }

    public int getAgreementSeconds() {
        return agreementSeconds;
    }

    public void setMinWorldBorderHours(int minWorldBorderHours) {
        this.minWorldBorderHours = minWorldBorderHours;
    }

    public int getMinWorldBorderHours() {
        return minWorldBorderHours;
    }

    public void setMinWorldBorderMinutes(int minWorldBorderMinutes) {
        this.minWorldBorderMinutes = minWorldBorderMinutes;
    }

    public int getMinWorldBorderMinutes() {
        return minWorldBorderMinutes;
    }

    public void setMinWorldBorderSeconds(int minWorldBorderSeconds) {
        this.minWorldBorderSeconds = minWorldBorderSeconds;
    }

    public int getMinWorldBorderSeconds() {
        return minWorldBorderSeconds;
    }

    public void setMaxTeamInGameHours(int maxTeamInGameHours) {
        this.maxTeamInGameHours = maxTeamInGameHours;
    }

    public int getMaxTeamInGameHours() {
        return maxTeamInGameHours;
    }

    public void setMaxTeamInGameMinutes(int maxTeamInGameMinutes) {
        this.maxTeamInGameMinutes = maxTeamInGameMinutes;
    }

    public int getMaxTeamInGameMinutes() {
        return maxTeamInGameMinutes;
    }

    public void setMaxTeamInGameSeconds(int maxTeamInGameSeconds) {
        this.maxTeamInGameSeconds = maxTeamInGameSeconds;
    }

    public int getMaxTeamInGameSeconds() {
        return maxTeamInGameSeconds;
    }

    public void setGameState(GameState gameStatus) {
        this.gameStatus = gameStatus;
    }

    public GameState getGameState() {
        return gameStatus;
    }

    public void setGameMode(GameMode gameMode) {
        this.gameMode = gameMode;
    }

    public GameMode getGameMode() {
        return gameMode;
    }

    public void setTeamMode(TeamMode teamMode) {
        this.teamMode = teamMode;
    }

    public TeamMode getTeamMode() {
        return teamMode;
    }

    public void setTeamSize(int teamSize) {
        this.teamSize = teamSize;
    }

    public int getTeamSize() {
        return teamSize;
    }

    public void setPlayerLives(int playerLives) {
        this.playerLives = playerLives;
    }

    public int getPlayerLives() {
        return playerLives;
    }

    public void setEliminationMode(EliminationMode eliminationMode) {
        this.eliminationMode = eliminationMode;
    }

    public EliminationMode getEliminationMode() {
        return eliminationMode;
    }

    public String getBrandName() {
        return brandName != null && !brandName.isEmpty() ? brandName : "UHC";
    }

    public void setBrandName(String brandName) {
        this.brandName = brandName;
    }

    public String getLanguage() {
        return language != null ? language : "en";
    }

    public void setLanguage(String language) {
        this.language = language;
    }

    public java.util.ArrayList<BaseItem> getItems() {
        return items;
    }

    /**
     * Enables or disables a custom item, persisting the choice. While a game
     * is running the recipe is added/removed immediately.
     */
    public void setItemEnabled(BaseItem item, boolean enabled) {
        String key = item.getKey().getKey();
        disabledItems.remove(key);
        if (enabled) {
            item.enable();
            if (gameStatus.isActive() && org.bukkit.Bukkit.getRecipe(item.getKey()) == null) {
                item.register();
            }
        } else {
            disabledItems.add(key);
            item.disable();
            item.unregister();
        }
    }

    private void applyItemStates() {
        for (BaseItem item : items) {
            if (disabledItems.contains(item.getKey().getKey())) {
                item.disable();
            } else {
                item.enable();
            }
        }
    }

    public void setEndPortalHours(int endPortalHours) {
        this.endPortalHours = endPortalHours;
    }

    public int getEndPortalHours() {
        return endPortalHours;
    }

    public void setEndPortalMinutes(int endPortalMinutes) {
        this.endPortalMinutes = endPortalMinutes;
    }

    public int getEndPortalMinutes() {
        return endPortalMinutes;
    }

    public void setEndPortalSeconds(int endPortalSeconds) {
        this.endPortalSeconds = endPortalSeconds;
    }

    public int getEndPortalSeconds() {
        return endPortalSeconds;
    }

    public void setShulkerEnabled(boolean shulkerEnabled) {
        this.shulkerEnabled = shulkerEnabled;
    }

    public boolean isShulkerEnabled() {
        return shulkerEnabled;
    }

    public void setShulkerHours(int shulkerHours) {
        this.shulkerHours = shulkerHours;
    }

    public int getShulkerHours() {
        return shulkerHours;
    }

    public void setShulkerMinutes(int shulkerMinutes) {
        this.shulkerMinutes = shulkerMinutes;
    }

    public int getShulkerMinutes() {
        return shulkerMinutes;
    }

    public void setShulkerSeconds(int shulkerSeconds) {
        this.shulkerSeconds = shulkerSeconds;
    }

    public int getShulkerSeconds() {
        return shulkerSeconds;
    }

    public void setLocatorBarEnabled(boolean locatorBarEnabled) {
        this.locatorBarEnabled = locatorBarEnabled;
    }

    public boolean isLocatorBarEnabled() {
        return locatorBarEnabled;
    }

    public void setLocatorBarHours(int locatorBarHours) {
        this.locatorBarHours = locatorBarHours;
    }

    public int getLocatorBarHours() {
        return locatorBarHours;
    }

    public void setLocatorBarMinutes(int locatorBarMinutes) {
        this.locatorBarMinutes = locatorBarMinutes;
    }

    public int getLocatorBarMinutes() {
        return locatorBarMinutes;
    }

    public void setLocatorBarSeconds(int locatorBarSeconds) {
        this.locatorBarSeconds = locatorBarSeconds;
    }

    public int getLocatorBarSeconds() {
        return locatorBarSeconds;
    }

    public void setSkinShuffleEnabled(boolean skinShuffleEnabled) {
        this.skinShuffleEnabled = skinShuffleEnabled;
    }

    public boolean isSkinShuffleEnabled() {
        return skinShuffleEnabled;
    }

    public void setSkinShuffleHours(int skinShuffleHours) {
        this.skinShuffleHours = skinShuffleHours;
    }

    public int getSkinShuffleHours() {
        return skinShuffleHours;
    }

    public void setSkinShuffleMinutes(int skinShuffleMinutes) {
        this.skinShuffleMinutes = skinShuffleMinutes;
    }

    public int getSkinShuffleMinutes() {
        return skinShuffleMinutes;
    }

    public void setSkinShuffleSeconds(int skinShuffleSeconds) {
        this.skinShuffleSeconds = skinShuffleSeconds;
    }

    public int getSkinShuffleSeconds() {
        return skinShuffleSeconds;
    }

    public void setGradualBorderEnabled(boolean gradualBorderEnabled) {
        this.gradualBorderEnabled = gradualBorderEnabled;
    }

    public boolean isGradualBorderEnabled() {
        return gradualBorderEnabled;
    }

    public void setBorderType(BorderType borderType) {
        this.borderType = borderType;
    }

    public BorderType getBorderType() {
        return borderType;
    }

    public void setThresholdStartHours(int thresholdStartHours) {
        this.thresholdStartHours = thresholdStartHours;
    }

    public int getThresholdStartHours() {
        return thresholdStartHours;
    }

    public void setThresholdStartMinutes(int thresholdStartMinutes) {
        this.thresholdStartMinutes = thresholdStartMinutes;
    }

    public int getThresholdStartMinutes() {
        return thresholdStartMinutes;
    }

    public void setThresholdStartSeconds(int thresholdStartSeconds) {
        this.thresholdStartSeconds = thresholdStartSeconds;
    }

    public int getThresholdStartSeconds() {
        return thresholdStartSeconds;
    }

    public void setThresholdEndHours(int thresholdEndHours) {
        this.thresholdEndHours = thresholdEndHours;
    }

    public int getThresholdEndHours() {
        return thresholdEndHours;
    }

    public void setThresholdEndMinutes(int thresholdEndMinutes) {
        this.thresholdEndMinutes = thresholdEndMinutes;
    }

    public int getThresholdEndMinutes() {
        return thresholdEndMinutes;
    }

    public void setThresholdEndSeconds(int thresholdEndSeconds) {
        this.thresholdEndSeconds = thresholdEndSeconds;
    }

    public int getThresholdEndSeconds() {
        return thresholdEndSeconds;
    }

    public void setBuffsEnabled(boolean buffsEnabled) {
        this.buffsEnabled = buffsEnabled;
    }

    public boolean isBuffsEnabled() {
        return buffsEnabled;
    }

    public void setBuffsHours(int buffsHours) {
        this.buffsHours = buffsHours;
    }

    public int getBuffsHours() {
        return buffsHours;
    }

    public void setBuffsMinutes(int buffsMinutes) {
        this.buffsMinutes = buffsMinutes;
    }

    public int getBuffsMinutes() {
        return buffsMinutes;
    }

    public void setBuffsSeconds(int buffsSeconds) {
        this.buffsSeconds = buffsSeconds;
    }

    public int getBuffsSeconds() {
        return buffsSeconds;
    }

    public void setExtraHearts(double extraHearts) {
        this.extraHearts = extraHearts;
    }

    public double getExtraHearts() {
        return extraHearts;
    }

    public void setMaxHealth(double maxHealth) {
        this.maxHealth = maxHealth;
    }

    public double getMaxHealth() {
        return maxHealth;
    }

    public void load() {
        try {
            if (!settingsFile.exists()) {
                UHC.getPlugin().getLogger().info("Settings file not found, using defaults");
                return;
            }

            String json = new String(java.nio.file.Files.readAllBytes(settingsFile.toPath()), java.nio.charset.StandardCharsets.UTF_8);
            Settings loadedSettings = gson.fromJson(json, Settings.class);
            if (loadedSettings == null) {
                UHC.getPlugin().getLogger().warning("Settings file is empty, using defaults");
                return;
            }

            // While a game is running, keep the settings it depends on
            if (gameStatus.isActive()) {
                loadedSettings.gameMode = this.gameMode;
                loadedSettings.teamMode = this.teamMode;
                loadedSettings.teamSize = this.teamSize;
                loadedSettings.playerLives = this.playerLives;
                loadedSettings.maxWorldSize = this.maxWorldSize;
                loadedSettings.minWorldSize = this.minWorldSize;
                loadedSettings.borderType = this.borderType;
                UHC.getPlugin().getLogger().info("Game in progress: game mode, teams, lives, world size and border type were not reloaded");
            }

            this.maxWorldSize = loadedSettings.maxWorldSize;
            this.minWorldSize = loadedSettings.minWorldSize;
            this.gameHours = loadedSettings.gameHours;
            this.gameMinutes = loadedSettings.gameMinutes;
            this.gameSeconds = loadedSettings.gameSeconds;
            this.agreementHours = loadedSettings.agreementHours;
            this.agreementMinutes = loadedSettings.agreementMinutes;
            this.agreementSeconds = loadedSettings.agreementSeconds;
            this.minWorldBorderHours = loadedSettings.minWorldBorderHours;
            this.minWorldBorderMinutes = loadedSettings.minWorldBorderMinutes;
            this.minWorldBorderSeconds = loadedSettings.minWorldBorderSeconds;
            this.maxTeamInGameHours = loadedSettings.maxTeamInGameHours;
            this.maxTeamInGameMinutes = loadedSettings.maxTeamInGameMinutes;
            this.maxTeamInGameSeconds = loadedSettings.maxTeamInGameSeconds;
            this.endPortalHours = loadedSettings.endPortalHours;
            this.endPortalMinutes = loadedSettings.endPortalMinutes;
            this.endPortalSeconds = loadedSettings.endPortalSeconds;
            this.shulkerEnabled = loadedSettings.shulkerEnabled;
            this.shulkerHours = loadedSettings.shulkerHours;
            this.shulkerMinutes = loadedSettings.shulkerMinutes;
            this.shulkerSeconds = loadedSettings.shulkerSeconds;
            this.locatorBarEnabled = loadedSettings.locatorBarEnabled;
            this.locatorBarHours = loadedSettings.locatorBarHours;
            this.locatorBarMinutes = loadedSettings.locatorBarMinutes;
            this.locatorBarSeconds = loadedSettings.locatorBarSeconds;
            this.buffsEnabled = loadedSettings.buffsEnabled;
            this.buffsHours = loadedSettings.buffsHours;
            this.buffsMinutes = loadedSettings.buffsMinutes;
            this.buffsSeconds = loadedSettings.buffsSeconds;
            this.extraHearts = loadedSettings.extraHearts;
            this.maxHealth = loadedSettings.maxHealth;
            this.skinShuffleEnabled = loadedSettings.skinShuffleEnabled;
            this.skinShuffleHours = loadedSettings.skinShuffleHours;
            this.skinShuffleMinutes = loadedSettings.skinShuffleMinutes;
            this.skinShuffleSeconds = loadedSettings.skinShuffleSeconds;
            this.gradualBorderEnabled = loadedSettings.gradualBorderEnabled;
            this.borderType = loadedSettings.borderType;
            this.thresholdStartHours = loadedSettings.thresholdStartHours;
            this.thresholdStartMinutes = loadedSettings.thresholdStartMinutes;
            this.thresholdStartSeconds = loadedSettings.thresholdStartSeconds;
            this.thresholdEndHours = loadedSettings.thresholdEndHours;
            this.thresholdEndMinutes = loadedSettings.thresholdEndMinutes;
            this.thresholdEndSeconds = loadedSettings.thresholdEndSeconds;
            this.gameMode = loadedSettings.gameMode;
            this.teamMode = loadedSettings.teamMode;
            this.teamSize = loadedSettings.teamSize;
            this.playerLives = loadedSettings.playerLives;
            this.eliminationMode = loadedSettings.eliminationMode;
            this.language = loadedSettings.language;
            this.brandName = loadedSettings.brandName;
            this.disabledItems = loadedSettings.disabledItems != null
                    ? new java.util.ArrayList<>(loadedSettings.disabledItems) : new java.util.ArrayList<>();

            sanitize();
            applyItemStates();

            UHC.getPlugin().getLogger().info(() -> "Settings loaded successfully from " + settingsFile.getAbsolutePath());
        } catch (java.io.IOException | RuntimeException e) {
            // A malformed settings.json must not prevent the plugin from enabling
            UHC.getPlugin().getLogger().log(Level.SEVERE, "Failed to load settings, using defaults", e);
        }
    }

    /**
     * Replaces invalid values (e.g. unknown enum names or negative sizes in a
     * hand-edited settings.json) with safe defaults.
     */
    private void sanitize() {
        if (borderType == null) {
            borderType = BorderType.GRADUAL;
        }
        if (gameMode == null) {
            gameMode = GameMode.PVP;
        }
        if (teamMode == null) {
            teamMode = TeamMode.MANUAL;
        }
        if (eliminationMode == null) {
            eliminationMode = EliminationMode.SPECTATOR;
        }
        if (language == null || language.isBlank()) {
            language = "en";
        }
        teamSize = Math.max(GameConstants.MIN_TEAM_SIZE, teamSize);
        playerLives = Math.max(1, playerLives);
        maxWorldSize = Math.max(10, maxWorldSize);
        minWorldSize = Math.max(1, Math.min(minWorldSize, maxWorldSize));
        extraHearts = Math.max(0, extraHearts);
        maxHealth = Math.max(GameConstants.DEFAULT_MAX_HEALTH, maxHealth);
    }

    public void save() {
        try {
            if (!UHC.getPlugin().getDataFolder().exists()) {
                UHC.getPlugin().getDataFolder().mkdirs();
            }

            String json = gson.toJson(this);

            try (FileWriter writer = new FileWriter(settingsFile, java.nio.charset.StandardCharsets.UTF_8)) {
                writer.write(json);
                writer.flush();
            }

            UHC.getPlugin().getLogger().info(() -> "Settings saved successfully to " + settingsFile.getAbsolutePath());
        } catch (java.io.IOException e) {
            UHC.getPlugin().getLogger().log(Level.SEVERE, "Failed to save settings", e);
        }
    }

}
