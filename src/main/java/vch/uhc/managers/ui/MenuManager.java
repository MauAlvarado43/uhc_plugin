package vch.uhc.managers.ui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import vch.uhc.UHC;
import vch.uhc.managers.player.TeamManager;
import vch.uhc.misc.BaseItem;
import vch.uhc.misc.Messages;
import vch.uhc.misc.Settings;
import vch.uhc.misc.enums.BorderType;
import vch.uhc.misc.enums.EliminationMode;
import vch.uhc.misc.enums.GameMode;
import vch.uhc.misc.enums.GameState;
import vch.uhc.misc.enums.TeamMode;
import vch.uhc.models.UHCPlayer;
import vch.uhc.models.UHCTeam;

/**
 * Builds and handles the UHC configuration menus.
 *
 * <p>
 * Menus are identified by a {@link UHCMenuHolder} context string:
 * MAIN, TIME:&lt;type&gt;, BUFFS, RECIPES, TEAMS, TEAM_MANAGE:&lt;team&gt;,
 * PLAYER_SELECT:&lt;team&gt;.</p>
 */
public class MenuManager {

    private static final int MENU_SIZE = 54;
    private static final long CONFIRM_WINDOW_MS = 5000;

    /** Main-menu actions that would break a running game if changed. */
    private static final Set<String> LOCKED_IN_GAME = Set.of(
            "gameMode", "teamMode", "teamSize", "playerLives",
            "maxWorldSize", "minWorldSize", "borderType");

    /** Slots used for paged lists (teams, players, members): 4 rows x 7. */
    private static final int[] LIST_SLOTS = {
        10, 11, 12, 13, 14, 15, 16,
        19, 20, 21, 22, 23, 24, 25,
        28, 29, 30, 31, 32, 33, 34,
        37, 38, 39, 40, 41, 42, 43
    };

    /** Slots for team members in the team management menu: 2 rows x 7. */
    private static final int[] MEMBER_SLOTS = {
        28, 29, 30, 31, 32, 33, 34,
        37, 38, 39, 40, 41, 42, 43
    };

    private final Map<UUID, Map<Integer, String>> slotMapping = new HashMap<>();
    private final Map<UUID, String> pendingConfirm = new HashMap<>();
    private final Map<UUID, Long> pendingConfirmTime = new HashMap<>();

    // =====================================================================
    // Helpers
    // =====================================================================
    private Inventory createMenu(int size, String title, String context) {
        UHCMenuHolder holder = new UHCMenuHolder(context);
        Inventory inventory = Bukkit.createInventory(holder, size,
                LegacyComponentSerializer.legacySection().deserialize(title));
        holder.setInventory(inventory);
        return inventory;
    }

    private ItemStack createMenuItem(Material material, String name, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();

        if (meta != null) {
            meta.displayName(noItalic(name));
            List<Component> lines = new ArrayList<>();
            for (String line : lore) {
                // Lore entries may contain "\n" from the language files
                for (String part : line.split("\n", -1)) {
                    lines.add(noItalic(part));
                }
            }
            meta.lore(lines);
            meta.addItemFlags(ItemFlag.values());
            item.setItemMeta(meta);
        }

        return item;
    }

    private Component noItalic(String legacy) {
        return LegacyComponentSerializer.legacySection().deserialize(legacy)
                .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    private void fillEmpty(Inventory menu) {
        ItemStack filler = createMenuItem(Material.GRAY_STAINED_GLASS_PANE, " ", List.of());
        for (int i = 0; i < menu.getSize(); i++) {
            if (menu.getItem(i) == null) {
                menu.setItem(i, filler);
            }
        }
    }

    private boolean isGameActive() {
        return UHC.getPlugin().getSettings().getGameState().isActive();
    }

    /** Adds the "locked" line to a lore if the setting is locked right now. */
    private List<String> lockable(String action, List<String> lore) {
        if (isGameActive() && LOCKED_IN_GAME.contains(action)) {
            List<String> copy = new ArrayList<>(lore);
            copy.add("");
            copy.add(Messages.MENU_LOCKED());
            return copy;
        }
        return lore;
    }

    /**
     * Two-step confirmation for destructive actions. Returns true on the
     * second click within {@link #CONFIRM_WINDOW_MS}.
     */
    private boolean confirm(Player player, String action) {
        UUID uuid = player.getUniqueId();
        long now = System.currentTimeMillis();
        if (action.equals(pendingConfirm.get(uuid)) && now - pendingConfirmTime.getOrDefault(uuid, 0L) <= CONFIRM_WINDOW_MS) {
            pendingConfirm.remove(uuid);
            pendingConfirmTime.remove(uuid);
            return true;
        }
        pendingConfirm.put(uuid, action);
        pendingConfirmTime.put(uuid, now);
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.8f);
        return false;
    }

    private boolean isPendingConfirm(Player player, String action) {
        UUID uuid = player.getUniqueId();
        return action.equals(pendingConfirm.get(uuid))
                && System.currentTimeMillis() - pendingConfirmTime.getOrDefault(uuid, 0L) <= CONFIRM_WINDOW_MS;
    }

    /** Shows a destructive button, switching to "confirm?" after the first click. */
    private ItemStack confirmableItem(Player player, String action, Material material, String name, List<String> lore) {
        if (isPendingConfirm(player, action)) {
            return createMenuItem(Material.TNT, Messages.MENU_CONFIRM(), List.of(name, "", Messages.MENU_CONFIRM_LORE()));
        }
        return createMenuItem(material, name, lore);
    }

    private void click(Player player) {
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.4f, 1.2f);
    }

    private void deny(Player player, String message) {
        player.sendMessage(message);
        player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.6f, 1.0f);
    }

    private static String formatTime(int totalSeconds) {
        return String.format("%02d:%02d:%02d", totalSeconds / 3600, (totalSeconds % 3600) / 60, totalSeconds % 60);
    }

    private static String formatHms(int h, int m, int s) {
        return h + "h " + m + "m " + s + "s";
    }

    private int slotIndex(int[] slots, int slot) {
        for (int i = 0; i < slots.length; i++) {
            if (slots[i] == slot) {
                return i;
            }
        }
        return -1;
    }

    private UHCTeam findTeam(String name) {
        return UHC.getPlugin().getTeamManager().getTeams().stream()
                .filter(t -> t.getName().equals(name))
                .findFirst()
                .orElse(null);
    }

    // =====================================================================
    // Main menu
    // =====================================================================
    public void openMainMenu(Player player) {
        Inventory menu = createMenu(MENU_SIZE, Messages.MENU_MAIN_TITLE(), "MAIN");

        Settings settings = UHC.getPlugin().getSettings();
        Map<Integer, String> mapping = new HashMap<>();

        // === Row 1: Game rules ===
        put(menu, mapping, 0, "gameMode", Material.NETHERITE_SWORD, Messages.MENU_GAME_MODE(), Arrays.asList(
                Messages.MENU_GAME_MODE_CURRENT(settings.getGameMode().name()),
                "",
                Messages.MENU_GAME_MODE_CLICK(),
                Messages.MENU_GAME_MODE_PVD(),
                Messages.MENU_GAME_MODE_PVP(),
                Messages.MENU_GAME_MODE_RESOURCE_RUSH()));

        put(menu, mapping, 1, "teamMode", Material.WHITE_BANNER, Messages.MENU_TEAM_MODE(), Arrays.asList(
                Messages.MENU_TEAM_MODE_CURRENT(settings.getTeamMode().name()),
                "",
                Messages.MENU_TEAM_MODE_CLICK(),
                Messages.MENU_TEAM_MODE_AUTO(),
                Messages.MENU_TEAM_MODE_MANUAL(),
                Messages.MENU_TEAM_MODE_IN_GAME()));

        put(menu, mapping, 2, "teamSize", Material.IRON_HELMET, Messages.MENU_TEAM_SIZE(), Arrays.asList(
                Messages.MENU_TEAM_SIZE_CURRENT(settings.getTeamSize()),
                "",
                Messages.MENU_TEAM_SIZE_LEFT(),
                Messages.MENU_TEAM_SIZE_RIGHT()));

        put(menu, mapping, 3, "playerLives", Material.TOTEM_OF_UNDYING, Messages.MENU_PLAYER_LIVES(), Arrays.asList(
                Messages.MENU_PLAYER_LIVES_CURRENT(settings.getPlayerLives()),
                "",
                Messages.MENU_PLAYER_LIVES_LEFT(),
                Messages.MENU_PLAYER_LIVES_RIGHT()));

        put(menu, mapping, 4, "eliminationMode", Material.SKELETON_SKULL, Messages.MENU_ELIMINATION_MODE(), Arrays.asList(
                Messages.MENU_ELIMINATION_MODE_DESC(),
                settings.getEliminationMode() == EliminationMode.SPECTATOR
                ? Messages.MENU_ELIMINATION_MODE_SPECTATOR()
                : Messages.MENU_ELIMINATION_MODE_KICK(),
                "",
                Messages.MENU_ELIMINATION_MODE_CLICK()));

        put(menu, mapping, 5, "skinShuffle", Material.ARMOR_STAND, Messages.MENU_SKIN_SHUFFLE(), Arrays.asList(
                Messages.MENU_STATUS(settings.isSkinShuffleEnabled() ? Messages.MENU_ENABLED() : Messages.MENU_DISABLED()),
                Messages.MENU_SKIN_SHUFFLE_INTERVAL(settings.getSkinShuffleHours(), settings.getSkinShuffleMinutes(), settings.getSkinShuffleSeconds()),
                "",
                Messages.MENU_CLICK_TO_CONFIGURE()));

        if (settings.getTeamMode() == TeamMode.MANUAL) {
            put(menu, mapping, 6, "teams", Material.CYAN_BANNER, Messages.MENU_TEAMS(), Arrays.asList(
                    Messages.MENU_TEAMS_DESC(),
                    Messages.INFO_TEAMS_COUNT(UHC.getPlugin().getTeamManager().getTeams().size()),
                    "",
                    Messages.MENU_TEAMS_CLICK_TO_MANAGE()));
        }

        put(menu, mapping, 8, "language", Material.WRITABLE_BOOK, Messages.MENU_LANGUAGE(), Arrays.asList(
                Messages.MENU_LANGUAGE_CURRENT(settings.getLanguage()),
                "",
                Messages.MENU_LANGUAGE_CLICK()));

        // === Row 2: World ===
        put(menu, mapping, 9, "maxWorldSize", Material.GRASS_BLOCK, Messages.MENU_MAX_WORLD_SIZE(), Arrays.asList(
                Messages.MENU_MAX_WORLD_SIZE_CURRENT(settings.getMaxWorldSize()),
                "",
                Messages.MENU_MAX_WORLD_SIZE_LEFT(),
                Messages.MENU_MAX_WORLD_SIZE_RIGHT(),
                Messages.MENU_SHIFT_HINT(500)));

        put(menu, mapping, 10, "minWorldSize", Material.BEDROCK, Messages.MENU_MIN_WORLD_SIZE(), Arrays.asList(
                Messages.MENU_MIN_WORLD_SIZE_CURRENT(settings.getMinWorldSize()),
                "",
                Messages.MENU_MIN_WORLD_SIZE_LEFT(),
                Messages.MENU_MIN_WORLD_SIZE_RIGHT(),
                Messages.MENU_SHIFT_HINT(500)));

        put(menu, mapping, 11, "borderType", Material.RED_STAINED_GLASS, Messages.MENU_GRADUAL_BORDER(), Arrays.asList(
                Messages.MENU_GRADUAL_BORDER_DESC(),
                switch (settings.getBorderType()) {
            case NONE ->
                Messages.MENU_GRADUAL_BORDER_NONE();
            case GRADUAL ->
                Messages.MENU_GRADUAL_BORDER_GRADUAL();
            case INSTANT ->
                Messages.MENU_GRADUAL_BORDER_INSTANT();
            case THRESHOLD ->
                Messages.MENU_GRADUAL_BORDER_THRESHOLD();
        },
                "",
                Messages.MENU_CLICK_TO_CHANGE()));

        // === Row 3: Timers ===
        int slot = 18;
        put(menu, mapping, slot++, "gameTime", Material.CLOCK, Messages.MENU_GAME_TIME(), Arrays.asList(
                Messages.MENU_GAME_TIME_CURRENT(settings.getGameHours(), settings.getGameMinutes(), settings.getGameSeconds()),
                "",
                Messages.MENU_GAME_TIME_CLICK()));

        put(menu, mapping, slot++, "agreementTime", Material.PAPER, Messages.MENU_AGREEMENT_TIME(), Arrays.asList(
                Messages.MENU_AGREEMENT_TIME_CURRENT(settings.getAgreementHours(), settings.getAgreementMinutes(), settings.getAgreementSeconds()),
                "",
                Messages.MENU_AGREEMENT_TIME_CLICK()));

        if (settings.getBorderType() == BorderType.THRESHOLD) {
            put(menu, mapping, slot++, "thresholdStart", Material.LIME_DYE, Messages.MENU_THRESHOLD_START_TIME(), Arrays.asList(
                    Messages.MENU_THRESHOLD_START_TIME_CURRENT(settings.getThresholdStartHours(), settings.getThresholdStartMinutes(), settings.getThresholdStartSeconds()),
                    "",
                    Messages.MENU_THRESHOLD_START_TIME_CLICK()));
            put(menu, mapping, slot++, "thresholdEnd", Material.RED_DYE, Messages.MENU_THRESHOLD_END_TIME(), Arrays.asList(
                    Messages.MENU_THRESHOLD_END_TIME_CURRENT(settings.getThresholdEndHours(), settings.getThresholdEndMinutes(), settings.getThresholdEndSeconds()),
                    "",
                    Messages.MENU_THRESHOLD_END_TIME_CLICK()));
        } else if (settings.getBorderType() == BorderType.GRADUAL || settings.getBorderType() == BorderType.INSTANT) {
            put(menu, mapping, slot++, "minBorderTime", Material.LAVA_BUCKET, Messages.MENU_MIN_BORDER_TIME(), Arrays.asList(
                    Messages.MENU_MIN_BORDER_TIME_CURRENT(settings.getMinWorldBorderHours(), settings.getMinWorldBorderMinutes(), settings.getMinWorldBorderSeconds()),
                    Messages.MENU_MIN_BORDER_TIME_HINT(),
                    "",
                    Messages.MENU_MIN_BORDER_TIME_CLICK()));
        }

        if (settings.getTeamMode() == TeamMode.IN_GAME) {
            put(menu, mapping, slot++, "maxTeamTime", Material.NAME_TAG, Messages.MENU_MAX_TEAM_TIME(), Arrays.asList(
                    Messages.MENU_MAX_TEAM_TIME_CURRENT(settings.getMaxTeamInGameHours(), settings.getMaxTeamInGameMinutes(), settings.getMaxTeamInGameSeconds()),
                    "",
                    Messages.MENU_CLICK_TO_CONFIGURE()));
        }

        if (settings.getGameMode() == GameMode.PVD) {
            put(menu, mapping, slot++, "endPortalTime", Material.END_PORTAL_FRAME, Messages.MENU_END_PORTAL_TIME(), Arrays.asList(
                    Messages.MENU_CURRENT_SIMPLE() + formatHms(settings.getEndPortalHours(), settings.getEndPortalMinutes(), settings.getEndPortalSeconds()),
                    "",
                    Messages.MENU_CLICK_TO_CONFIGURE()));
        }

        // === Row 4: Features ===
        slot = 27;
        if (settings.getGameMode() == GameMode.PVD) {
            put(menu, mapping, slot++, "shulker", Material.SHULKER_BOX, Messages.MENU_SHULKER_SPAWN(), Arrays.asList(
                    Messages.MENU_STATUS(settings.isShulkerEnabled() ? Messages.MENU_ENABLED() : Messages.MENU_DISABLED()),
                    Messages.MENU_TIME_SIMPLE() + formatHms(settings.getShulkerHours(), settings.getShulkerMinutes(), settings.getShulkerSeconds()),
                    "",
                    Messages.MENU_CLICK_TO_CONFIGURE()));
        }

        if (settings.getGameMode() != GameMode.RESOURCE_RUSH) {
            put(menu, mapping, slot++, "locatorBar", Material.RECOVERY_COMPASS, Messages.MENU_LOCATOR_BAR_TIME(), Arrays.asList(
                    Messages.MENU_LOCATOR_BAR_DESC(),
                    Messages.MENU_CURRENT_SIMPLE() + formatHms(settings.getLocatorBarHours(), settings.getLocatorBarMinutes(), settings.getLocatorBarSeconds()),
                    Messages.MENU_STATUS(settings.isLocatorBarEnabled() ? Messages.MENU_ENABLED() : Messages.MENU_DISABLED()),
                    "",
                    Messages.MENU_CLICK_TO_CONFIGURE()));
        }

        put(menu, mapping, slot++, "playerBuffs", Material.ENCHANTED_GOLDEN_APPLE, Messages.MENU_PLAYER_BUFFS(), Arrays.asList(
                Messages.MENU_STATUS(settings.isBuffsEnabled() ? Messages.MENU_ENABLED() : Messages.MENU_DISABLED()),
                Messages.MENU_TIME(settings.getBuffsHours(), settings.getBuffsMinutes(), settings.getBuffsSeconds()),
                Messages.MENU_PLAYER_BUFFS_EXTRA_HEARTS((int) settings.getExtraHearts()),
                Messages.MENU_PLAYER_BUFFS_MAX_HEALTH((int) settings.getMaxHealth()),
                Messages.MENU_PLAYER_BUFFS_RESISTANCE(),
                "",
                Messages.MENU_CLICK_TO_CONFIGURE()));

        put(menu, mapping, slot++, "recipes", Material.CRAFTING_TABLE, Messages.MENU_CUSTOM_RECIPES(), Arrays.asList(
                Messages.MENU_CLICK_TO_VIEW(),
                Messages.MENU_CUSTOM_RECIPES_DESC()));

        put(menu, mapping, slot++, "stats", Material.BOOK, Messages.MENU_VIEW_STATS(), Arrays.asList(
                Messages.MENU_VIEW_STATS_DESC(),
                Messages.MENU_CURRENT_GAME_STATS()));

        // === Row 5: Configuration file ===
        put(menu, mapping, 36, "loadConfig", Material.KNOWLEDGE_BOOK, Messages.MENU_RELOAD_CONFIG(),
                List.of(Messages.MENU_RELOAD_CONFIG_DESC()));
        put(menu, mapping, 44, "closeMenu", Material.BARRIER, Messages.MENU_CLOSE(), List.of(Messages.MENU_CLOSE_MENU()));

        // === Row 6: Game controls ===
        GameState state = settings.getGameState();
        boolean active = state.isActive();

        if (active) {
            put(menu, mapping, 45, "startGame", Material.GRAY_WOOL, Messages.MENU_START_GAME(), List.of(Messages.GAME_ALREADY_RUNNING()));
        } else {
            put(menu, mapping, 45, "startGame", Material.LIME_WOOL, Messages.MENU_START_GAME(), List.of(Messages.MENU_START_GAME_DESC()));
        }

        if (state == GameState.PAUSED) {
            put(menu, mapping, 46, "resumeGame", Material.LIME_CONCRETE, Messages.MENU_RESUME_GAME(), List.of(Messages.MENU_RESUME_GAME_DESC()));
        } else if (state == GameState.IN_PROGRESS) {
            put(menu, mapping, 46, "pauseGame", Material.YELLOW_WOOL, Messages.MENU_PAUSE_GAME(), List.of(Messages.MENU_PAUSE_GAME_DESC()));
        } else {
            put(menu, mapping, 46, "pauseGame", Material.GRAY_WOOL, Messages.MENU_PAUSE_GAME(), List.of(Messages.MENU_GAME_NOT_RUNNING()));
        }

        mapping.put(47, "cancelGame");
        menu.setItem(47, confirmableItem(player, "cancelGame", active ? Material.RED_WOOL : Material.GRAY_WOOL,
                Messages.MENU_CANCEL_GAME(), List.of(Messages.MENU_CANCEL_GAME_DESC())));

        menu.setItem(49, createStatusItem(state));

        put(menu, mapping, 51, "saveBackup", Material.WRITABLE_BOOK, Messages.MENU_BACKUP_SAVE(), List.of(Messages.MENU_BACKUP_SAVE_DESC()));

        mapping.put(52, "loadBackup");
        menu.setItem(52, confirmableItem(player, "loadBackup", Material.ENCHANTED_BOOK,
                Messages.MENU_BACKUP_LOAD(), List.of(Messages.MENU_BACKUP_LOAD_DESC())));

        mapping.put(53, "clearBackup");
        menu.setItem(53, confirmableItem(player, "clearBackup", Material.LAVA_BUCKET,
                Messages.MENU_BACKUP_CLEAR(), List.of(Messages.MENU_BACKUP_CLEAR_DESC())));

        fillEmpty(menu);
        slotMapping.put(player.getUniqueId(), mapping);
        player.openInventory(menu);
    }

    private void put(Inventory menu, Map<Integer, String> mapping, int slot, String action,
            Material material, String name, List<String> lore) {
        mapping.put(slot, action);
        menu.setItem(slot, createMenuItem(material, name, lockable(action, lore)));
    }

    private ItemStack createStatusItem(GameState state) {
        UHC plugin = UHC.getPlugin();
        List<String> lore = new ArrayList<>();
        lore.add(Messages.MENU_STATUS_STATE(state));

        if (state.isActive()) {
            lore.add(Messages.MENU_STATUS_TIME(formatTime(plugin.getGameTimerManager().getTotalElapsedSeconds())));
            List<UHCPlayer> alive = plugin.getPlayerManager().getPlayers().stream().filter(UHCPlayer::isAlive).toList();
            lore.add(Messages.MENU_STATUS_ALIVE(alive.size()));
            long aliveTeams = plugin.getTeamManager().getTeams().stream()
                    .filter(t -> t.getMembers().stream().anyMatch(p -> p.isPlaying() && p.isAlive()))
                    .count();
            if (aliveTeams > 0) {
                lore.add(Messages.MENU_STATUS_TEAMS((int) aliveTeams));
            }
            World world = Bukkit.getWorld("world");
            if (world != null) {
                lore.add(Messages.MENU_STATUS_BORDER((int) world.getWorldBorder().getSize()));
            }
        }

        Material material = switch (state) {
            case IN_PROGRESS ->
                Material.LIME_STAINED_GLASS;
            case PAUSED ->
                Material.YELLOW_STAINED_GLASS;
            case ENDED ->
                Material.RED_STAINED_GLASS;
            default ->
                Material.WHITE_STAINED_GLASS;
        };
        return createMenuItem(material, Messages.MENU_STATUS_TITLE(), lore);
    }

    // =====================================================================
    // Time menus
    // =====================================================================
    public void openTimeMenu(Player player, String timeType) {
        Inventory menu = createMenu(27, Messages.MENU_TIME_TITLE().replace("\n", " ") + Messages.MENU_TIME_TYPE(timeType),
                "TIME:" + timeType);

        int[] hms = getTime(timeType);
        Boolean enabled = getEnabled(timeType);

        menu.setItem(4, createMenuItem(Material.CLOCK, "§6" + Messages.MENU_TIME_TYPE(timeType),
                List.of(Messages.MENU_TIME_TOTAL(formatHms(hms[0], hms[1], hms[2])))));

        List<String> adjustLore = List.of(Messages.MENU_TEAM_SIZE_LEFT(), Messages.MENU_TEAM_SIZE_RIGHT(), Messages.MENU_SHIFT_HINT(10));
        menu.setItem(11, createMenuItem(Material.REDSTONE, Messages.MENU_TIME_HOURS(hms[0]), adjustLore));
        menu.setItem(13, createMenuItem(Material.GLOWSTONE_DUST, Messages.MENU_TIME_MINUTES(hms[1]), adjustLore));
        menu.setItem(15, createMenuItem(Material.GUNPOWDER, Messages.MENU_TIME_SECONDS(hms[2]), adjustLore));

        if (enabled != null) {
            menu.setItem(22, createMenuItem(
                    enabled ? Material.LIME_DYE : Material.GRAY_DYE,
                    enabled ? Messages.MENU_ENABLED() : Messages.MENU_DISABLED(),
                    List.of(Messages.MENU_CLICK_TO_TOGGLE(enabled ? Messages.MENU_DISABLE() : Messages.MENU_ENABLE()))));
        }

        menu.setItem(18, createMenuItem(Material.ARROW, Messages.MENU_BACK(), List.of(Messages.MENU_BACK_TO_MAIN())));

        fillEmpty(menu);
        player.openInventory(menu);
    }

    private void handleTimeMenuClick(Player player, int slot, boolean leftClick, boolean shift, String timeType) {
        Settings settings = UHC.getPlugin().getSettings();
        int step = shift ? 10 : 1;
        int sign = leftClick ? 1 : -1;

        switch (slot) {
            case 11 ->
                adjustTime(timeType, sign * step * 3600);
            case 13 ->
                adjustTime(timeType, sign * step * 60);
            case 15 ->
                adjustTime(timeType, sign * step);
            case 22 ->
                toggleEnabled(timeType);
            case 18 -> {
                openMainMenu(player);
                return;
            }
            default -> {
                return;
            }
        }

        click(player);
        settings.save();
        openTimeMenu(player, timeType);
    }

    /**
     * Adds (or subtracts) seconds to a time setting, normalizing the result
     * so minutes and seconds stay within 0-59 (e.g. 0h 59m + 1m = 1h 0m).
     */
    private void adjustTime(String timeType, int deltaSeconds) {
        int[] hms = getTime(timeType);
        int total = Math.max(0, hms[0] * 3600 + hms[1] * 60 + hms[2] + deltaSeconds);
        setTime(timeType, total / 3600, (total % 3600) / 60, total % 60);
    }

    private int[] getTime(String timeType) {
        Settings s = UHC.getPlugin().getSettings();
        return switch (timeType) {
            case "Game" ->
                new int[]{s.getGameHours(), s.getGameMinutes(), s.getGameSeconds()};
            case "Agreement" ->
                new int[]{s.getAgreementHours(), s.getAgreementMinutes(), s.getAgreementSeconds()};
            case "Min Border" ->
                new int[]{s.getMinWorldBorderHours(), s.getMinWorldBorderMinutes(), s.getMinWorldBorderSeconds()};
            case "Threshold Start" ->
                new int[]{s.getThresholdStartHours(), s.getThresholdStartMinutes(), s.getThresholdStartSeconds()};
            case "Threshold End" ->
                new int[]{s.getThresholdEndHours(), s.getThresholdEndMinutes(), s.getThresholdEndSeconds()};
            case "Max Teams" ->
                new int[]{s.getMaxTeamInGameHours(), s.getMaxTeamInGameMinutes(), s.getMaxTeamInGameSeconds()};
            case "End Portal" ->
                new int[]{s.getEndPortalHours(), s.getEndPortalMinutes(), s.getEndPortalSeconds()};
            case "Locator Bar" ->
                new int[]{s.getLocatorBarHours(), s.getLocatorBarMinutes(), s.getLocatorBarSeconds()};
            case "Buffs" ->
                new int[]{s.getBuffsHours(), s.getBuffsMinutes(), s.getBuffsSeconds()};
            case "Shulker" ->
                new int[]{s.getShulkerHours(), s.getShulkerMinutes(), s.getShulkerSeconds()};
            case "Skin Shuffle" ->
                new int[]{s.getSkinShuffleHours(), s.getSkinShuffleMinutes(), s.getSkinShuffleSeconds()};
            default ->
                new int[]{0, 0, 0};
        };
    }

    private void setTime(String timeType, int h, int m, int sec) {
        Settings s = UHC.getPlugin().getSettings();
        switch (timeType) {
            case "Game" -> {
                s.setGameHours(h);
                s.setGameMinutes(m);
                s.setGameSeconds(sec);
            }
            case "Agreement" -> {
                s.setAgreementHours(h);
                s.setAgreementMinutes(m);
                s.setAgreementSeconds(sec);
            }
            case "Min Border" -> {
                s.setMinWorldBorderHours(h);
                s.setMinWorldBorderMinutes(m);
                s.setMinWorldBorderSeconds(sec);
            }
            case "Threshold Start" -> {
                s.setThresholdStartHours(h);
                s.setThresholdStartMinutes(m);
                s.setThresholdStartSeconds(sec);
            }
            case "Threshold End" -> {
                s.setThresholdEndHours(h);
                s.setThresholdEndMinutes(m);
                s.setThresholdEndSeconds(sec);
            }
            case "Max Teams" -> {
                s.setMaxTeamInGameHours(h);
                s.setMaxTeamInGameMinutes(m);
                s.setMaxTeamInGameSeconds(sec);
            }
            case "End Portal" -> {
                s.setEndPortalHours(h);
                s.setEndPortalMinutes(m);
                s.setEndPortalSeconds(sec);
            }
            case "Locator Bar" -> {
                s.setLocatorBarHours(h);
                s.setLocatorBarMinutes(m);
                s.setLocatorBarSeconds(sec);
            }
            case "Buffs" -> {
                s.setBuffsHours(h);
                s.setBuffsMinutes(m);
                s.setBuffsSeconds(sec);
            }
            case "Shulker" -> {
                s.setShulkerHours(h);
                s.setShulkerMinutes(m);
                s.setShulkerSeconds(sec);
            }
            case "Skin Shuffle" -> {
                s.setSkinShuffleHours(h);
                s.setSkinShuffleMinutes(m);
                s.setSkinShuffleSeconds(sec);
            }
            default -> {
            }
        }
    }

    /** @return the enabled flag of a time setting, or null if it has none. */
    private Boolean getEnabled(String timeType) {
        Settings s = UHC.getPlugin().getSettings();
        return switch (timeType) {
            case "Locator Bar" ->
                s.isLocatorBarEnabled();
            case "Buffs" ->
                s.isBuffsEnabled();
            case "Shulker" ->
                s.isShulkerEnabled();
            case "Skin Shuffle" ->
                s.isSkinShuffleEnabled();
            default ->
                null;
        };
    }

    private void toggleEnabled(String timeType) {
        Settings s = UHC.getPlugin().getSettings();
        switch (timeType) {
            case "Locator Bar" ->
                s.setLocatorBarEnabled(!s.isLocatorBarEnabled());
            case "Shulker" ->
                s.setShulkerEnabled(!s.isShulkerEnabled());
            case "Buffs" ->
                s.setBuffsEnabled(!s.isBuffsEnabled());
            case "Skin Shuffle" ->
                s.setSkinShuffleEnabled(!s.isSkinShuffleEnabled());
            default -> {
            }
        }
    }

    // =====================================================================
    // Buffs menu
    // =====================================================================
    public void openBuffsMenu(Player player) {
        Inventory menu = createMenu(MENU_SIZE, Messages.MENU_PLAYER_BUFFS(), "BUFFS");
        Settings settings = UHC.getPlugin().getSettings();

        List<String> adjustLore = List.of(Messages.MENU_TEAM_SIZE_LEFT(), Messages.MENU_TEAM_SIZE_RIGHT(), Messages.MENU_SHIFT_HINT(10));
        menu.setItem(4, createMenuItem(Material.CLOCK, "§6" + Messages.MENU_TIME_TYPE("Buffs"),
                List.of(Messages.MENU_TIME_TOTAL(formatHms(settings.getBuffsHours(), settings.getBuffsMinutes(), settings.getBuffsSeconds())))));
        menu.setItem(10, createMenuItem(Material.REDSTONE, Messages.MENU_TIME_HOURS(settings.getBuffsHours()), adjustLore));
        menu.setItem(12, createMenuItem(Material.GLOWSTONE_DUST, Messages.MENU_TIME_MINUTES(settings.getBuffsMinutes()), adjustLore));
        menu.setItem(14, createMenuItem(Material.GUNPOWDER, Messages.MENU_TIME_SECONDS(settings.getBuffsSeconds()), adjustLore));

        menu.setItem(16, createMenuItem(
                settings.isBuffsEnabled() ? Material.LIME_DYE : Material.GRAY_DYE,
                settings.isBuffsEnabled() ? Messages.MENU_ENABLED() : Messages.MENU_DISABLED(),
                List.of(Messages.MENU_CLICK_TO_TOGGLE(settings.isBuffsEnabled() ? Messages.MENU_DISABLE() : Messages.MENU_ENABLE()))));

        menu.setItem(30, createMenuItem(Material.GOLDEN_APPLE, Messages.MENU_PLAYER_BUFFS_EXTRA_HEARTS_CONFIG(), Arrays.asList(
                Messages.MENU_PLAYER_BUFFS_EXTRA_HEARTS_DESC((int) settings.getExtraHearts()),
                "",
                Messages.MENU_TEAM_SIZE_LEFT(),
                Messages.MENU_TEAM_SIZE_RIGHT())));

        menu.setItem(32, createMenuItem(Material.ENCHANTED_GOLDEN_APPLE, Messages.MENU_PLAYER_BUFFS_MAX_HEALTH_CONFIG(), Arrays.asList(
                Messages.MENU_PLAYER_BUFFS_MAX_HEALTH_DESC((int) settings.getMaxHealth()),
                "",
                Messages.MENU_TEAM_SIZE_LEFT(),
                Messages.MENU_TEAM_SIZE_RIGHT())));

        menu.setItem(49, createMenuItem(Material.ARROW, Messages.MENU_BACK(), List.of(Messages.MENU_BACK_TO_MAIN())));

        fillEmpty(menu);
        player.openInventory(menu);
    }

    private void handleBuffsMenuClick(Player player, int slot, boolean leftClick, boolean shift) {
        Settings settings = UHC.getPlugin().getSettings();
        int sign = leftClick ? 1 : -1;
        int step = shift ? 10 : 1;

        switch (slot) {
            case 10 ->
                adjustTime("Buffs", sign * step * 3600);
            case 12 ->
                adjustTime("Buffs", sign * step * 60);
            case 14 ->
                adjustTime("Buffs", sign * step);
            case 16 ->
                settings.setBuffsEnabled(!settings.isBuffsEnabled());
            case 30 ->
                settings.setExtraHearts(Math.max(1, settings.getExtraHearts() + sign));
            case 32 ->
                settings.setMaxHealth(Math.max(20, settings.getMaxHealth() + sign * 2));
            case 49 -> {
                openMainMenu(player);
                return;
            }
            default -> {
                return;
            }
        }

        click(player);
        settings.save();
        openBuffsMenu(player);
    }

    // =====================================================================
    // Recipes menu
    // =====================================================================
    public void openRecipesMenu(Player player) {
        Inventory menu = createMenu(MENU_SIZE, Messages.MENU_RECIPES_TITLE(), "RECIPES");
        List<BaseItem> items = UHC.getPlugin().getSettings().getItems();

        for (int i = 0; i < items.size() && i < LIST_SLOTS.length; i++) {
            BaseItem item = items.get(i);
            ItemStack display = item.getItemStack().clone();
            ItemMeta meta = display.getItemMeta();
            if (meta != null) {
                List<Component> lore = new ArrayList<>();
                lore.add(noItalic(Messages.INFO_STATUS() + (item.isEnabled() ? Messages.INFO_ENABLED() : Messages.INFO_DISABLED())));
                lore.add(Component.empty());
                lore.add(noItalic(Messages.INFO_CLICK_TO_TOGGLE(item.isEnabled() ? Messages.MENU_DISABLE() : Messages.MENU_ENABLE())));
                meta.lore(lore);
                meta.addItemFlags(ItemFlag.values());
                display.setItemMeta(meta);
            }
            if (!item.isEnabled()) {
                display = createMenuItem(Material.GRAY_DYE, "§7" + item.getName(), List.of(
                        Messages.INFO_STATUS() + Messages.INFO_DISABLED(),
                        "",
                        Messages.INFO_CLICK_TO_TOGGLE(Messages.MENU_ENABLE())));
            }
            menu.setItem(LIST_SLOTS[i], display);
        }

        menu.setItem(49, createMenuItem(Material.ARROW, Messages.INFO_BACK(), List.of(Messages.INFO_BACK_DESC())));

        fillEmpty(menu);
        player.openInventory(menu);
    }

    private void handleRecipesMenuClick(Player player, int slot) {
        if (slot == 49) {
            openMainMenu(player);
            return;
        }

        Settings settings = UHC.getPlugin().getSettings();
        List<BaseItem> items = settings.getItems();
        int index = slotIndex(LIST_SLOTS, slot);
        if (index >= 0 && index < items.size()) {
            BaseItem item = items.get(index);
            settings.setItemEnabled(item, !item.isEnabled());
            settings.save();
            click(player);
            openRecipesMenu(player);
        }
    }

    // =====================================================================
    // Teams menus
    // =====================================================================
    public void openTeamsMenu(Player player) {
        Inventory menu = createMenu(MENU_SIZE, Messages.MENU_TEAMS_TITLE(), "TEAMS");
        List<UHCTeam> teams = UHC.getPlugin().getTeamManager().getTeams();

        menu.setItem(49, createMenuItem(Material.LIME_DYE, Messages.MENU_TEAMS_CREATE_TEAM(),
                List.of(Messages.MENU_TEAMS_CREATE_TEAM_DESC())));
        menu.setItem(45, createMenuItem(Material.ARROW, Messages.MENU_BACK(), List.of(Messages.MENU_BACK_TO_MAIN())));

        if (teams.isEmpty()) {
            menu.setItem(22, createMenuItem(Material.BARRIER, Messages.MENU_TEAMS_NO_TEAMS(), List.of()));
        } else {
            int maxSize = UHC.getPlugin().getSettings().getTeamSize();
            for (int i = 0; i < teams.size() && i < LIST_SLOTS.length; i++) {
                UHCTeam team = teams.get(i);
                List<String> lore = new ArrayList<>();
                lore.add(Messages.MENU_TEAMS_MEMBERS(team.getMembers().size()) + " §8/ " + maxSize);
                lore.add("");
                for (UHCPlayer member : team.getMembers()) {
                    boolean leader = team.getLeader() != null && team.getLeader().getUuid().equals(member.getUuid());
                    lore.add((leader ? "§6★ " : "§f  • ") + member.getName());
                }
                lore.add("");
                lore.add(Messages.MENU_TEAMS_CLICK_TO_MANAGE());

                menu.setItem(LIST_SLOTS[i], createMenuItem(Material.PLAYER_HEAD, "§b" + team.getName(), lore));
            }
        }

        fillEmpty(menu);
        player.openInventory(menu);
    }

    private void handleTeamsMenuClick(Player player, int slot) {
        TeamManager teamManager = UHC.getPlugin().getTeamManager();

        if (slot == 45) {
            openMainMenu(player);
        } else if (slot == 49) {
            List<UHCPlayer> playersWithoutTeam = UHC.getPlugin().getPlayerManager().getPlayers().stream()
                    .filter(p -> p.getTeam() == null)
                    .toList();

            if (playersWithoutTeam.isEmpty()) {
                deny(player, Messages.TEAM_NO_PLAYERS_AVAILABLE());
                return;
            }

            String teamName = teamManager.nextTeamName();
            UHCPlayer randomLeader = playersWithoutTeam.get(new java.util.Random().nextInt(playersWithoutTeam.size()));
            teamManager.createTeam(randomLeader, teamName);
            player.sendMessage(Messages.TEAM_CREATED_WITH_LEADER(teamName, randomLeader.getName()));
            click(player);
            openTeamsMenu(player);
        } else {
            int index = slotIndex(LIST_SLOTS, slot);
            List<UHCTeam> teams = teamManager.getTeams();
            if (index >= 0 && index < teams.size()) {
                click(player);
                openTeamManagementMenu(player, teams.get(index));
            }
        }
    }

    public void openTeamManagementMenu(Player player, UHCTeam team) {
        Inventory menu = createMenu(MENU_SIZE, "§6UHC - " + team.getName(), "TEAM_MANAGE:" + team.getName());

        String leaderLine = team.getLeader() != null
                ? Messages.MENU_TEAM_LEADER(team.getLeader().getName())
                : Messages.MENU_TEAM_NO_LEADER();
        menu.setItem(4, createMenuItem(Material.PLAYER_HEAD, "§b" + team.getName(), List.of(
                Messages.MENU_TEAMS_MEMBERS(team.getMembers().size()) + " §8/ " + UHC.getPlugin().getSettings().getTeamSize(),
                leaderLine)));

        menu.setItem(20, createMenuItem(Material.LIME_DYE, Messages.MENU_TEAMS_ADD_PLAYER(),
                List.of(Messages.MENU_TEAMS_ADD_PLAYER_DESC())));

        menu.setItem(24, confirmableItem(player, "deleteTeam:" + team.getName(), Material.RED_DYE,
                Messages.MENU_TEAMS_DELETE_TEAM(), List.of(Messages.MENU_TEAMS_DELETE_TEAM_DESC())));

        List<UHCPlayer> members = team.getMembers();
        for (int i = 0; i < members.size() && i < MEMBER_SLOTS.length; i++) {
            UHCPlayer member = members.get(i);
            boolean leader = team.getLeader() != null && team.getLeader().getUuid().equals(member.getUuid());
            List<String> lore = new ArrayList<>();
            if (leader) {
                lore.add(Messages.MENU_TEAM_LEADER_LORE());
            } else {
                lore.add(Messages.MENU_TEAM_MAKE_LEADER_LORE());
            }
            lore.add(Messages.MENU_TEAM_MEMBER_LORE());
            menu.setItem(MEMBER_SLOTS[i], createMenuItem(Material.PLAYER_HEAD,
                    (leader ? "§6★ " : "§f") + member.getName(), lore));
        }

        menu.setItem(45, createMenuItem(Material.ARROW, Messages.MENU_BACK(), List.of(Messages.MENU_TEAM_BACK_TO_TEAMS())));

        fillEmpty(menu);
        player.openInventory(menu);
    }

    private void handleTeamManagementClick(Player player, int slot, boolean leftClick, String teamName) {
        UHCTeam team = findTeam(teamName);
        TeamManager teamManager = UHC.getPlugin().getTeamManager();

        if (team == null) {
            openTeamsMenu(player);
            return;
        }

        if (slot == 45) {
            openTeamsMenu(player);
        } else if (slot == 20) {
            openPlayerSelectionMenu(player, team);
        } else if (slot == 24) {
            if (!confirm(player, "deleteTeam:" + teamName)) {
                openTeamManagementMenu(player, team);
                return;
            }
            teamManager.deleteTeam(team);
            player.sendMessage(Messages.MENU_TEAM_DELETED(teamName));
            click(player);
            openTeamsMenu(player);
        } else {
            int index = slotIndex(MEMBER_SLOTS, slot);
            List<UHCPlayer> members = team.getMembers();
            if (index < 0 || index >= members.size()) {
                return;
            }
            UHCPlayer member = members.get(index);
            if (leftClick) {
                teamManager.removePlayer(team, member);
                player.sendMessage(Messages.MENU_TEAM_REMOVED(member.getName()));
            } else {
                team.setLeader(member);
                player.sendMessage(Messages.MENU_TEAM_NEW_LEADER(member.getName()));
            }
            click(player);
            if (teamManager.getTeams().contains(team)) {
                openTeamManagementMenu(player, team);
            } else {
                openTeamsMenu(player);
            }
        }
    }

    public void openPlayerSelectionMenu(Player player, UHCTeam team) {
        Inventory menu = createMenu(MENU_SIZE, Messages.MENU_TEAM_SELECT_TITLE(), "PLAYER_SELECT:" + team.getName());

        List<UHCPlayer> availablePlayers = getPlayersWithoutTeam();
        if (availablePlayers.isEmpty()) {
            menu.setItem(22, createMenuItem(Material.BARRIER, Messages.MENU_TEAM_NO_PLAYERS(), List.of()));
        }
        for (int i = 0; i < availablePlayers.size() && i < LIST_SLOTS.length; i++) {
            UHCPlayer uhcPlayer = availablePlayers.get(i);
            String status = uhcPlayer.getBukkitPlayer() != null ? "§a● " : "§7● ";
            menu.setItem(LIST_SLOTS[i], createMenuItem(Material.PLAYER_HEAD, status + "§f" + uhcPlayer.getName(),
                    List.of(Messages.MENU_TEAM_CLICK_TO_ADD())));
        }

        menu.setItem(45, createMenuItem(Material.ARROW, Messages.MENU_BACK(), List.of(Messages.MENU_TEAM_BACK_TO_MANAGE())));

        fillEmpty(menu);
        player.openInventory(menu);
    }

    private List<UHCPlayer> getPlayersWithoutTeam() {
        return UHC.getPlugin().getPlayerManager().getPlayers().stream()
                .filter(p -> p.getTeam() == null)
                .toList();
    }

    private void handlePlayerSelectionClick(Player player, int slot, String teamName) {
        UHCTeam team = findTeam(teamName);

        if (team == null) {
            openTeamsMenu(player);
            return;
        }

        if (slot == 45) {
            openTeamManagementMenu(player, team);
            return;
        }

        int index = slotIndex(LIST_SLOTS, slot);
        List<UHCPlayer> availablePlayers = getPlayersWithoutTeam();
        if (index < 0 || index >= availablePlayers.size()) {
            return;
        }

        int maxSize = UHC.getPlugin().getSettings().getTeamSize();
        if (team.getMembers().size() >= maxSize) {
            deny(player, Messages.TEAM_FULL(maxSize));
            return;
        }

        UHCPlayer selectedPlayer = availablePlayers.get(index);
        UHC.getPlugin().getTeamManager().addPlayer(team, selectedPlayer);
        player.sendMessage(Messages.MENU_TEAM_ADDED(selectedPlayer.getName()));
        click(player);
        openTeamManagementMenu(player, team);
    }

    // =====================================================================
    // Click dispatch
    // =====================================================================
    public void handleMenuClick(Player player, int slot, boolean leftClick, boolean shift, String context) {
        if (context == null) {
            return;
        }

        if (context.equals("MAIN")) {
            handleMainMenuClick(player, slot, leftClick, shift);
        } else if (context.startsWith("TIME:")) {
            handleTimeMenuClick(player, slot, leftClick, shift, context.substring("TIME:".length()));
        } else if (context.equals("BUFFS")) {
            handleBuffsMenuClick(player, slot, leftClick, shift);
        } else if (context.equals("RECIPES")) {
            handleRecipesMenuClick(player, slot);
        } else if (context.equals("TEAMS")) {
            handleTeamsMenuClick(player, slot);
        } else if (context.startsWith("TEAM_MANAGE:")) {
            handleTeamManagementClick(player, slot, leftClick, context.substring("TEAM_MANAGE:".length()));
        } else if (context.startsWith("PLAYER_SELECT:")) {
            handlePlayerSelectionClick(player, slot, context.substring("PLAYER_SELECT:".length()));
        }
    }

    private void handleMainMenuClick(Player player, int slot, boolean leftClick, boolean shift) {
        Settings settings = UHC.getPlugin().getSettings();
        Map<Integer, String> mapping = slotMapping.get(player.getUniqueId());
        if (mapping == null || !mapping.containsKey(slot)) {
            return;
        }

        String action = mapping.get(slot);

        if (isGameActive() && LOCKED_IN_GAME.contains(action)) {
            deny(player, Messages.MENU_LOCKED_MSG());
            return;
        }

        switch (action) {
            case "gameMode" ->
                cycleGameMode(settings);
            case "teamMode" ->
                cycleTeamMode(settings);
            case "teamSize" ->
                settings.setTeamSize(Math.max(1, settings.getTeamSize() + (leftClick ? 1 : -1)));
            case "playerLives" ->
                settings.setPlayerLives(Math.max(1, settings.getPlayerLives() + (leftClick ? 1 : -1)));
            case "eliminationMode" ->
                settings.setEliminationMode(settings.getEliminationMode() == EliminationMode.SPECTATOR
                        ? EliminationMode.KICK : EliminationMode.SPECTATOR);
            case "language" -> {
                String[] langs = UHC.getPlugin().getLanguageManager().getAvailableLanguages();
                int index = Arrays.asList(langs).indexOf(settings.getLanguage());
                String next = langs[(index + 1) % langs.length];
                settings.setLanguage(next);
                UHC.getPlugin().getLanguageManager().setLanguage(next);
            }
            case "maxWorldSize" -> {
                int step = shift ? 500 : 100;
                int value = settings.getMaxWorldSize() + (leftClick ? step : -step);
                // The max size can never go below the min size
                settings.setMaxWorldSize(Math.max(Math.max(100, settings.getMinWorldSize()), value));
            }
            case "minWorldSize" -> {
                int step = shift ? 500 : 100;
                int value = settings.getMinWorldSize() + (leftClick ? step : -step);
                // The min size can never exceed the max size
                settings.setMinWorldSize(Math.max(100, Math.min(settings.getMaxWorldSize(), value)));
            }
            case "borderType" -> {
                BorderType[] types = BorderType.values();
                BorderType next = types[(settings.getBorderType().ordinal() + 1) % types.length];
                settings.setBorderType(next);
                settings.setGradualBorderEnabled(next == BorderType.GRADUAL);
            }
            case "skinShuffle" -> {
                openTimeMenu(player, "Skin Shuffle");
                return;
            }
            case "teams" -> {
                openTeamsMenu(player);
                return;
            }
            case "gameTime" -> {
                openTimeMenu(player, "Game");
                return;
            }
            case "agreementTime" -> {
                openTimeMenu(player, "Agreement");
                return;
            }
            case "minBorderTime" -> {
                openTimeMenu(player, "Min Border");
                return;
            }
            case "thresholdStart" -> {
                openTimeMenu(player, "Threshold Start");
                return;
            }
            case "thresholdEnd" -> {
                openTimeMenu(player, "Threshold End");
                return;
            }
            case "maxTeamTime" -> {
                openTimeMenu(player, "Max Teams");
                return;
            }
            case "endPortalTime" -> {
                openTimeMenu(player, "End Portal");
                return;
            }
            case "shulker" -> {
                openTimeMenu(player, "Shulker");
                return;
            }
            case "locatorBar" -> {
                openTimeMenu(player, "Locator Bar");
                return;
            }
            case "playerBuffs" -> {
                openBuffsMenu(player);
                return;
            }
            case "recipes" -> {
                openRecipesMenu(player);
                return;
            }
            case "stats" -> {
                player.closeInventory();
                player.sendMessage(UHC.getPlugin().getStatsManager().getStatsReport());
                return;
            }
            case "startGame" -> {
                if (UHC.getPlugin().getUHCManager().start()) {
                    player.sendMessage(Messages.MENU_GAME_STARTED_MSG());
                    player.closeInventory();
                } else {
                    deny(player, Messages.GAME_ALREADY_RUNNING());
                }
                return;
            }
            case "pauseGame" -> {
                if (UHC.getPlugin().getUHCManager().pause()) {
                    player.sendMessage(Messages.MENU_GAME_PAUSED());
                    openMainMenu(player);
                } else {
                    deny(player, Messages.MENU_GAME_NOT_RUNNING());
                }
                return;
            }
            case "resumeGame" -> {
                if (UHC.getPlugin().getUHCManager().resume()) {
                    player.sendMessage(Messages.MENU_GAME_RESUMED());
                    player.closeInventory();
                } else {
                    deny(player, Messages.MENU_GAME_NOT_PAUSED());
                }
                return;
            }
            case "cancelGame" -> {
                if (!isGameActive()) {
                    deny(player, Messages.MENU_GAME_NOT_RUNNING());
                    return;
                }
                if (!confirm(player, "cancelGame")) {
                    openMainMenu(player);
                    return;
                }
                UHC.getPlugin().getUHCManager().cancel();
                player.closeInventory();
                player.sendMessage(Messages.MENU_GAME_CANCELLED_MSG());
                return;
            }
            case "loadConfig" -> {
                settings.load();
                UHC.getPlugin().getLanguageManager().setLanguage(settings.getLanguage());
                player.sendMessage(Messages.MENU_LOAD_CONFIG_SUCCESS());
                click(player);
                openMainMenu(player);
                return;
            }
            case "saveBackup" -> {
                UHC.getPlugin().getBackupManager().saveGameState();
                player.sendMessage(Messages.BACKUP_SAVED());
                click(player);
                return;
            }
            case "loadBackup" -> {
                if (!confirm(player, "loadBackup")) {
                    openMainMenu(player);
                    return;
                }
                if (UHC.getPlugin().getBackupManager().loadGameState()) {
                    player.sendMessage(Messages.BACKUP_LOADED());
                } else {
                    deny(player, Messages.BACKUP_NOT_FOUND());
                }
                openMainMenu(player);
                return;
            }
            case "clearBackup" -> {
                if (!confirm(player, "clearBackup")) {
                    openMainMenu(player);
                    return;
                }
                UHC.getPlugin().getBackupManager().clearBackup();
                player.sendMessage(Messages.BACKUP_CLEARED());
                openMainMenu(player);
                return;
            }
            case "closeMenu" -> {
                player.closeInventory();
                return;
            }
            default -> {
                return;
            }
        }

        // A setting changed: persist it and refresh the menu
        click(player);
        settings.save();
        openMainMenu(player);
    }

    private void cycleGameMode(Settings settings) {
        GameMode[] modes = GameMode.values();
        settings.setGameMode(modes[(settings.getGameMode().ordinal() + 1) % modes.length]);
    }

    private void cycleTeamMode(Settings settings) {
        TeamMode[] modes = TeamMode.values();
        settings.setTeamMode(modes[(settings.getTeamMode().ordinal() + 1) % modes.length]);
    }

    /**
     * Forgets per-player menu state (call when the player leaves).
     */
    public void cleanupPlayer(UUID playerId) {
        slotMapping.remove(playerId);
        pendingConfirm.remove(playerId);
        pendingConfirmTime.remove(playerId);
    }
}
