package vch.uhc.managers.game;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import org.bukkit.Bukkit;
import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.EnderDragon;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import vch.uhc.UHC;
import vch.uhc.misc.Settings;
import vch.uhc.misc.enums.GameMode;
import vch.uhc.misc.enums.GameState;
import vch.uhc.models.UHCPlayer;
import vch.uhc.models.UHCTeam;
import vch.uhc.managers.player.TeamManager;

public class GameModeManager {

    private final Settings settings;
    private final TeamManager teamManager;
    private BossBar dragonHealthBar;
    private List<Material> resourceRushItems;
    private UHCTeam winningTeam;
    private Location endPortalLocation;
    private boolean endPortalActivated;
    private boolean shulkersGiven;
    private boolean locatorBarActivated;

    public GameModeManager() {
        this.settings = UHC.getPlugin().getSettings();
        this.teamManager = UHC.getPlugin().getTeamManager();
    }

    public void initializeGameMode() {
        GameMode mode = settings.getGameMode();
        switch (mode) {
            case PVD ->
                initializePvD();
            case PVP ->
                initializePvP();
            case RESOURCE_RUSH ->
                initializeResourceRush();
        }
    }

    private void initializePvD() {
        dragonHealthBar = Bukkit.createBossBar(
                vch.uhc.misc.Messages.GAMEMODE_ENDER_DRAGON(),
                BarColor.PURPLE,
                BarStyle.SEGMENTED_10
        );

        Bukkit.getOnlinePlayers().forEach(dragonHealthBar::addPlayer);

        createEndPortalStructure();

        broadcast(vch.uhc.misc.Messages.GAMEMODE_PVD_HEADER());
        broadcast(vch.uhc.misc.Messages.GAMEMODE_PVD_OBJECTIVE());
        broadcast(vch.uhc.misc.Messages.GAMEMODE_PVD_PVP_ENABLED());

        int totalSeconds = settings.getEndPortalHours() * 3600
                + settings.getEndPortalMinutes() * 60
                + settings.getEndPortalSeconds();
        int minutes = totalSeconds / 60;
        broadcast(vch.uhc.misc.Messages.GAMEMODE_PVD_END_PORTAL(minutes));

        if (settings.isShulkerEnabled()) {
            int shulkerTotalSeconds = settings.getShulkerHours() * 3600
                    + settings.getShulkerMinutes() * 60
                    + settings.getShulkerSeconds();
            int shulkerMinutes = shulkerTotalSeconds / 60;
            broadcast(vch.uhc.misc.Messages.SHULKER_WILL_SPAWN(shulkerMinutes));
        }

        if (settings.isLocatorBarEnabled()) {
            int locatorTotalSeconds = settings.getLocatorBarHours() * 3600
                    + settings.getLocatorBarMinutes() * 60
                    + settings.getLocatorBarSeconds();
            int locatorMinutes = locatorTotalSeconds / 60;
            broadcast(vch.uhc.misc.Messages.LOCATOR_BAR_WILL_ACTIVATE(locatorMinutes));
        }
    }

    private void initializePvP() {
        broadcast(vch.uhc.misc.Messages.GAMEMODE_PVP_HEADER());
        broadcast(vch.uhc.misc.Messages.GAMEMODE_PVP_OBJECTIVE());
        broadcast(vch.uhc.misc.Messages.GAMEMODE_PVP_PREPARE());
        if (settings.isLocatorBarEnabled()) {
            int locatorTotalSeconds = settings.getLocatorBarHours() * 3600
                    + settings.getLocatorBarMinutes() * 60
                    + settings.getLocatorBarSeconds();
            int locatorMinutes = locatorTotalSeconds / 60;
            broadcast(vch.uhc.misc.Messages.LOCATOR_BAR_WILL_ACTIVATE(locatorMinutes));
        }
    }

    private void initializeResourceRush() {
        generateResourceRushList();

        broadcast(vch.uhc.misc.Messages.GAMEMODE_RESOURCE_RUSH_HEADER());
        broadcast(vch.uhc.misc.Messages.GAMEMODE_RESOURCE_RUSH_OBJECTIVE());
        broadcast(vch.uhc.misc.Messages.GAMEMODE_RESOURCE_RUSH_ITEMS_LIST());

        for (Material material : resourceRushItems) {
            broadcast(vch.uhc.misc.Messages.GAMEMODE_RESOURCE_RUSH_ITEM(material.name()));
        }
    }

    private void generateResourceRushList() {
        List<Material> possibleItems = Arrays.asList(
                Material.DIAMOND,
                Material.EMERALD,
                Material.NETHER_STAR,
                Material.GOLDEN_APPLE,
                Material.ENCHANTED_GOLDEN_APPLE,
                Material.ENDER_PEARL,
                Material.BLAZE_ROD,
                Material.GHAST_TEAR,
                Material.DRAGON_BREATH,
                Material.ELYTRA,
                Material.TOTEM_OF_UNDYING,
                Material.TRIDENT,
                Material.HEART_OF_THE_SEA,
                Material.NETHERITE_INGOT,
                Material.ANCIENT_DEBRIS,
                Material.CRYING_OBSIDIAN,
                Material.RESPAWN_ANCHOR,
                Material.LODESTONE,
                Material.NETHER_WART,
                Material.END_CRYSTAL
        );

        Random random = new Random();
        int itemCount = 8 + random.nextInt(5);

        resourceRushItems = new ArrayList<>();
        List<Material> availableItems = new ArrayList<>(possibleItems);

        for (int i = 0; i < itemCount && !availableItems.isEmpty(); i++) {
            int index = random.nextInt(availableItems.size());
            resourceRushItems.add(availableItems.remove(index));
        }
    }

    /**
     * Checks game-mode specific win conditions. The "last team standing"
     * condition is handled by UHCManager for every mode.
     */
    public void checkWinCondition() {
        if (settings.getGameMode() == GameMode.RESOURCE_RUSH) {
            checkResourceRushWinCondition();
        }
    }

    /**
     * Called every game second (only while the game is running, so pauses
     * delay these events). Triggers timed game-mode events.
     */
    public void onTick(int elapsedSeconds) {
        GameMode mode = settings.getGameMode();

        if (mode == GameMode.PVD && !endPortalActivated
                && elapsedSeconds >= toSeconds(settings.getEndPortalHours(), settings.getEndPortalMinutes(), settings.getEndPortalSeconds())) {
            endPortalActivated = true;
            activateEndPortal();
        }

        if (mode == GameMode.PVD && settings.isShulkerEnabled() && !shulkersGiven
                && elapsedSeconds >= toSeconds(settings.getShulkerHours(), settings.getShulkerMinutes(), settings.getShulkerSeconds())) {
            shulkersGiven = true;
            giveShulkerBoxes();
        }

        if ((mode == GameMode.PVD || mode == GameMode.PVP) && settings.isLocatorBarEnabled() && !locatorBarActivated
                && elapsedSeconds >= toSeconds(settings.getLocatorBarHours(), settings.getLocatorBarMinutes(), settings.getLocatorBarSeconds())) {
            locatorBarActivated = true;
            activateLocatorBar();
        }
    }

    /**
     * Restores game-mode state after loading a backup. Events whose time has
     * already passed are marked as done so they do not trigger again.
     */
    public void restore(int elapsedSeconds, List<Material> savedResourceRushItems) {
        cleanup();
        GameMode mode = settings.getGameMode();

        endPortalActivated = elapsedSeconds >= toSeconds(settings.getEndPortalHours(), settings.getEndPortalMinutes(), settings.getEndPortalSeconds());
        shulkersGiven = elapsedSeconds >= toSeconds(settings.getShulkerHours(), settings.getShulkerMinutes(), settings.getShulkerSeconds());
        locatorBarActivated = elapsedSeconds >= toSeconds(settings.getLocatorBarHours(), settings.getLocatorBarMinutes(), settings.getLocatorBarSeconds());

        if (mode == GameMode.PVD) {
            dragonHealthBar = Bukkit.createBossBar(
                    vch.uhc.misc.Messages.GAMEMODE_ENDER_DRAGON(),
                    BarColor.PURPLE,
                    BarStyle.SEGMENTED_10
            );
            Bukkit.getOnlinePlayers().forEach(dragonHealthBar::addPlayer);
            World world = Bukkit.getWorld("world");
            if (world != null) {
                // The obsidian base of the structure sits one block below the portal
                endPortalLocation = new Location(world, 0, world.getHighestBlockYAt(0, 0) + 1, 0);
            }
        }

        if (mode == GameMode.RESOURCE_RUSH) {
            if (savedResourceRushItems != null && !savedResourceRushItems.isEmpty()) {
                resourceRushItems = new ArrayList<>(savedResourceRushItems);
            } else {
                generateResourceRushList();
            }
        }
    }

    /**
     * Shows the dragon health bar to a player (e.g. when they join).
     */
    public void addPlayerToBossBar(Player player) {
        if (dragonHealthBar != null) {
            dragonHealthBar.addPlayer(player);
        }
    }

    private int toSeconds(int hours, int minutes, int seconds) {
        return hours * 3600 + minutes * 60 + seconds;
    }

    private void checkResourceRushWinCondition() {
        if (resourceRushItems == null || resourceRushItems.isEmpty()) {
            return;
        }

        for (UHCTeam team : teamManager.getTeams()) {
            if (hasAllItems(team.getMembers())) {
                endGame(team);
                return;
            }
        }

        // Solo players (no team) can also win
        for (UHCPlayer player : UHC.getPlugin().getPlayerManager().getPlayers()) {
            if (player.getTeam() == null && hasAllItems(List.of(player))) {
                broadcastModeUsed();
                UHC.getPlugin().getUHCManager().declarePlayerWinner(player);
                return;
            }
        }
    }

    private boolean hasAllItems(List<UHCPlayer> members) {
        List<Material> foundItems = new ArrayList<>();

        for (UHCPlayer uhcPlayer : members) {
            Player bukkitPlayer = uhcPlayer.getBukkitPlayer();
            if (bukkitPlayer == null || !bukkitPlayer.isOnline() || !uhcPlayer.isPlaying() || !uhcPlayer.isAlive()) {
                continue;
            }

            ItemStack[] inventoryContents = bukkitPlayer.getInventory().getContents();
            if (inventoryContents != null) {
                for (ItemStack item : inventoryContents) {
                    if (item != null && resourceRushItems.contains(item.getType()) && !foundItems.contains(item.getType())) {
                        foundItems.add(item.getType());
                    }
                }
            }

            ItemStack[] enderChestContents = bukkitPlayer.getEnderChest().getContents();
            if (enderChestContents != null) {
                for (ItemStack item : enderChestContents) {
                    if (item != null && resourceRushItems.contains(item.getType()) && !foundItems.contains(item.getType())) {
                        foundItems.add(item.getType());
                    }
                }
            }
        }

        return foundItems.containsAll(resourceRushItems);
    }

    public void onDragonKilled(EnderDragon dragon, Player killer) {
        if (settings.getGameMode() != GameMode.PVD) {
            return;
        }

        UHCPlayer uhcPlayer = UHC.getPlugin().getPlayerManager().getPlayerByUUID(killer.getUniqueId());
        if (uhcPlayer == null) {
            return;
        }
        if (dragonHealthBar != null) {
            dragonHealthBar.setProgress(0.0);
        }
        if (uhcPlayer.getTeam() != null) {
            endGame(uhcPlayer.getTeam());
        } else {
            broadcastModeUsed();
            UHC.getPlugin().getUHCManager().declarePlayerWinner(uhcPlayer);
        }
    }

    public void updateDragonHealthBar(EnderDragon dragon) {
        if (dragonHealthBar != null && dragon != null) {
            var maxHealthAttr = dragon.getAttribute(Attribute.MAX_HEALTH);
            if (maxHealthAttr != null) {
                double maxHealth = maxHealthAttr.getValue();
                double healthPercentage = dragon.getHealth() / maxHealth;
                dragonHealthBar.setProgress(Math.max(0.0, Math.min(1.0, healthPercentage)));
            }
        }
    }

    private void endGame(UHCTeam winningTeam) {
        this.winningTeam = winningTeam;
        broadcastModeUsed();
        // UHCManager stops timers, restores skins and announces the winner
        UHC.getPlugin().getUHCManager().declareTeamWinner(winningTeam);
    }

    private void broadcastModeUsed() {
        broadcast(vch.uhc.misc.Messages.GAMEMODE_MODE_USED(settings.getGameMode().name()));
        broadcast(UHC.getPlugin().getStatsManager().getStatsReport());
    }

    public void setResourceRushItems(List<Material> items) {
        this.resourceRushItems = items == null ? null : new ArrayList<>(items);
    }

    public List<Material> getResourceRushItems() {
        return resourceRushItems;
    }

    public void cleanup() {
        if (dragonHealthBar != null) {
            dragonHealthBar.removeAll();
            dragonHealthBar = null;
        }
        resourceRushItems = null;
        winningTeam = null;
        endPortalLocation = null;
        endPortalActivated = false;
        shulkersGiven = false;
        locatorBarActivated = false;
    }

    private void createEndPortalStructure() {
        World world = Bukkit.getWorld("world");
        if (world == null) {
            return;
        }

        int y = world.getHighestBlockYAt(0, 0);
        endPortalLocation = new Location(world, 0, y, 0);

        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                Block block = world.getBlockAt(endPortalLocation.getBlockX() + x, y - 1, endPortalLocation.getBlockZ() + z);
                block.setType(Material.OBSIDIAN);
            }
        }

        world.getBlockAt(endPortalLocation.getBlockX() - 1, y, endPortalLocation.getBlockZ() - 2).setType(Material.END_PORTAL_FRAME);
        world.getBlockAt(endPortalLocation.getBlockX(), y, endPortalLocation.getBlockZ() - 2).setType(Material.END_PORTAL_FRAME);
        world.getBlockAt(endPortalLocation.getBlockX() + 1, y, endPortalLocation.getBlockZ() - 2).setType(Material.END_PORTAL_FRAME);

        world.getBlockAt(endPortalLocation.getBlockX() - 1, y, endPortalLocation.getBlockZ() + 2).setType(Material.END_PORTAL_FRAME);
        world.getBlockAt(endPortalLocation.getBlockX(), y, endPortalLocation.getBlockZ() + 2).setType(Material.END_PORTAL_FRAME);
        world.getBlockAt(endPortalLocation.getBlockX() + 1, y, endPortalLocation.getBlockZ() + 2).setType(Material.END_PORTAL_FRAME);

        world.getBlockAt(endPortalLocation.getBlockX() - 2, y, endPortalLocation.getBlockZ() - 1).setType(Material.END_PORTAL_FRAME);
        world.getBlockAt(endPortalLocation.getBlockX() - 2, y, endPortalLocation.getBlockZ()).setType(Material.END_PORTAL_FRAME);
        world.getBlockAt(endPortalLocation.getBlockX() - 2, y, endPortalLocation.getBlockZ() + 1).setType(Material.END_PORTAL_FRAME);

        world.getBlockAt(endPortalLocation.getBlockX() + 2, y, endPortalLocation.getBlockZ() - 1).setType(Material.END_PORTAL_FRAME);
        world.getBlockAt(endPortalLocation.getBlockX() + 2, y, endPortalLocation.getBlockZ()).setType(Material.END_PORTAL_FRAME);
        world.getBlockAt(endPortalLocation.getBlockX() + 2, y, endPortalLocation.getBlockZ() + 1).setType(Material.END_PORTAL_FRAME);
    }

    private void activateEndPortal() {
        if (endPortalLocation == null) {
            World fallback = Bukkit.getWorld("world");
            if (fallback == null) {
                return;
            }
            endPortalLocation = new Location(fallback, 0, fallback.getHighestBlockYAt(0, 0) + 1, 0);
        }

        World world = endPortalLocation.getWorld();
        int y = endPortalLocation.getBlockY();

        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                Block block = world.getBlockAt(endPortalLocation.getBlockX() + x, y, endPortalLocation.getBlockZ() + z);
                block.setType(Material.END_PORTAL);
            }
        }

        broadcast("");
        broadcast(vch.uhc.misc.Messages.GAMEMODE_GAME_ENDED());
        broadcast(vch.uhc.misc.Messages.GAMEMODE_END_PORTAL_ACTIVATED());
        broadcast(vch.uhc.misc.Messages.GAMEMODE_END_PORTAL_LOCATION(y));
        broadcast(vch.uhc.misc.Messages.GAMEMODE_END_PORTAL_GO());
        broadcast(vch.uhc.misc.Messages.GAMEMODE_GAME_ENDED());
        broadcast("");
    }

    private void giveShulkerBoxes() {
        broadcast("");
        broadcast(vch.uhc.misc.Messages.SHULKER_BORDER());
        broadcast(vch.uhc.misc.Messages.SHULKER_SPAWNED_TITLE());
        broadcast(vch.uhc.misc.Messages.SHULKER_HUNT_INFO());
        broadcast(vch.uhc.misc.Messages.SHULKER_BORDER());
        broadcast("");

        for (UHCPlayer uhcPlayer : UHC.getPlugin().getPlayerManager().getPlayers()) {
            Player player = uhcPlayer.getBukkitPlayer();
            if (player == null || !uhcPlayer.isAlive()) {
                continue;
            }
            ItemStack shulkerBox = new ItemStack(Material.SHULKER_BOX, 1);
            player.getInventory().addItem(shulkerBox).values()
                    .forEach(left -> player.getWorld().dropItemNaturally(player.getLocation(), left));
            player.sendMessage(vch.uhc.misc.Messages.SHULKER_LOCATION());
        }
    }

    private void activateLocatorBar() {
        World world = Bukkit.getWorld("world");
        if (world != null) {
            world.setGameRule(GameRules.LOCATOR_BAR, true);
        }

        broadcast("");
        broadcast(vch.uhc.misc.Messages.LOCATOR_BAR_BORDER());
        broadcast(vch.uhc.misc.Messages.LOCATOR_BAR_ACTIVATED_TITLE());
        broadcast(vch.uhc.misc.Messages.LOCATOR_BAR_ACTIVATED_DESC());
        broadcast(vch.uhc.misc.Messages.LOCATOR_BAR_HIDDEN_INFO());
        broadcast(vch.uhc.misc.Messages.LOCATOR_BAR_BORDER());
        broadcast("");
    }

    public UHCTeam getWinningTeam() {
        return winningTeam;
    }

    private void broadcast(String message) {
        Component component = LegacyComponentSerializer.legacySection().deserialize(message);
        Bukkit.broadcast(component);
    }
}
