package vch.uhc.managers.game;

import java.time.Duration;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.title.Title;
import vch.uhc.UHC;
import vch.uhc.misc.Messages;
import vch.uhc.misc.Settings;
import vch.uhc.misc.enums.GameState;
import vch.uhc.misc.enums.TeamMode;
import vch.uhc.models.UHCPlayer;

/**
 * Manages game timers and timed events (agreement, buffs, border, etc.).
 * Handles the main game loop ticker.
 */
public class GameTimerManager {

    private final UHC plugin;
    private final Settings settings;
    private BukkitTask mainTask;

    private int elapsedHours = 0;
    private int elapsedMinutes = 0;
    private int elapsedSeconds = 0;

    private int agreementElapsedSeconds = 0;
    private boolean agreementActive = false;

    private int buffsElapsedSeconds = 0;
    private boolean buffsApplied = false;
    private final Set<UUID> buffedPlayers = new HashSet<>();

    private int skinShuffleElapsedSeconds = 0;
    private boolean isCheckingProximity = false;

    public GameTimerManager() {
        this.plugin = UHC.getPlugin();
        this.settings = plugin.getSettings();
    }

    /**
     * Resets every counter so a new game starts from zero.
     */
    public void reset() {
        stop();
        elapsedHours = 0;
        elapsedMinutes = 0;
        elapsedSeconds = 0;
        agreementElapsedSeconds = 0;
        agreementActive = getTotalAgreementSeconds() > 0;
        buffsElapsedSeconds = 0;
        buffsApplied = false;
        buffedPlayers.clear();
        skinShuffleElapsedSeconds = 0;
        isCheckingProximity = settings.getTeamMode() == TeamMode.IN_GAME && settings.getTeamSize() > 1;
    }

    /**
     * Starts the main game loop task.
     */
    public void start() {
        if (mainTask != null) {
            mainTask.cancel();
        }

        mainTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    /**
     * Stops and cancels the main game loop task.
     */
    public void stop() {
        if (mainTask != null) {
            mainTask.cancel();
            mainTask = null;
        }
    }

    /**
     * The main tick method called every second. Manages time progression, event
     * checks, and scoreboard updates.
     */
    private void tick() {
        if (settings.getGameState() != GameState.IN_PROGRESS) {
            return;
        }

        // 1. Advance Game Time
        elapsedSeconds++;
        if (elapsedSeconds >= 60) {
            elapsedSeconds = 0;
            elapsedMinutes++;
            if (elapsedMinutes >= 60) {
                elapsedMinutes = 0;
                elapsedHours++;
            }
        }

        // 2. Timed events. Each step is isolated so one failure does not
        // stop the rest of the game loop.
        runSafely("in-game teams", this::checkInGameTeamWindow);
        runSafely("in-game teams", () -> plugin.getUHCManager().checkInGameTeamsState());
        runSafely("skin shuffle", this::checkSkinShuffleState);
        runSafely("agreement", this::checkAgreementState);
        runSafely("buffs", this::checkBuffsState);
        runSafely("world border", this::checkWorldBorderState);
        runSafely("game mode", () -> plugin.getGameModeManager().onTick(getTotalElapsedSeconds()));

        // 3. Win conditions (may end the game)
        runSafely("win condition", () -> plugin.getUHCManager().checkGameState());

        // 4. Update Scoreboards
        runSafely("scoreboard", () -> plugin.getScoreboardManager().updateAllScoreboards());
    }

    private void runSafely(String step, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException e) {
            plugin.getLogger().log(java.util.logging.Level.WARNING, "Error in game tick (" + step + ")", e);
        }
    }

    /**
     * Closes the in-game teaming window once the configured time is reached.
     * A window of 0 means teams can be formed during the whole game.
     */
    private void checkInGameTeamWindow() {
        if (settings.getTeamMode() != TeamMode.IN_GAME || !isCheckingProximity) {
            return;
        }

        int window = settings.getMaxTeamInGameHours() * 3600
                + settings.getMaxTeamInGameMinutes() * 60
                + settings.getMaxTeamInGameSeconds();

        if (window > 0 && getTotalElapsedSeconds() >= window) {
            isCheckingProximity = false;
            plugin.getUHCManager().setTeamsFormed(true);
        }
    }

    /**
     * Checks if it's time to shuffle player skins based on current settings.
     */
    private void checkSkinShuffleState() {
        if (!settings.isSkinShuffleEnabled()) {
            return;
        }

        int shuffleInterval = settings.getSkinShuffleHours() * 3600
                + settings.getSkinShuffleMinutes() * 60
                + settings.getSkinShuffleSeconds();

        if (shuffleInterval <= 0) {
            return;
        }

        skinShuffleElapsedSeconds++;
        if (skinShuffleElapsedSeconds >= shuffleInterval) {
            skinShuffleElapsedSeconds = 0;
            plugin.getSkinManager().shuffleAndAssignSkins();
        }
    }

    private int getTotalAgreementSeconds() {
        return settings.getAgreementHours() * 3600
                + settings.getAgreementMinutes() * 60
                + settings.getAgreementSeconds();
    }

    /**
     * Manages the PvP agreement period. Decides when PvP should be enabled.
     */
    private void checkAgreementState() {
        int totalAgreementSeconds = getTotalAgreementSeconds();

        if (totalAgreementSeconds <= 0) {
            agreementActive = false;
            return;
        }

        agreementElapsedSeconds++;
        int remainingSeconds = totalAgreementSeconds - agreementElapsedSeconds;

        if (remainingSeconds > 0) {
            agreementActive = true;
            if (remainingSeconds < 11) {
                Bukkit.broadcast(LegacyComponentSerializer.legacySection().deserialize(Messages.PVP_WARNING_SECONDS(remainingSeconds)));
                Bukkit.getOnlinePlayers().forEach(p -> p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.5f, 1.5f));
            }
        } else if (remainingSeconds == 0) {
            agreementActive = false;
            broadcastAgreementEnded();
        } else {
            agreementActive = false;
        }
    }

    /**
     * Broadcasts the end of the PvP agreement period with visual/audio cues.
     */
    private void broadcastAgreementEnded() {
        Bukkit.broadcast(LegacyComponentSerializer.legacySection().deserialize(""));
        Bukkit.broadcast(LegacyComponentSerializer.legacySection().deserialize(Messages.PVP_ACTIVATED_LINE()));
        Bukkit.broadcast(LegacyComponentSerializer.legacySection().deserialize(Messages.PVP_ACTIVATED()));
        Bukkit.broadcast(LegacyComponentSerializer.legacySection().deserialize(Messages.PVP_ACTIVATED_LINE()));
        Bukkit.broadcast(LegacyComponentSerializer.legacySection().deserialize(""));

        Bukkit.getOnlinePlayers().forEach(p -> {
            sendTitle(p, Messages.PVP_ACTIVATED_TITLE(), Messages.PVP_ACTIVATED_SUBTITLE());
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.6f, 1.2f);
        });
    }

    /**
     * Checks if the time for global buffs has been reached.
     */
    private void checkBuffsState() {
        if (!settings.isBuffsEnabled() || buffsApplied) {
            return;
        }

        int totalBuffsSeconds = settings.getBuffsHours() * 3600
                + settings.getBuffsMinutes() * 60
                + settings.getBuffsSeconds();

        if (totalBuffsSeconds <= 0) {
            return;
        }

        buffsElapsedSeconds++;
        if (buffsElapsedSeconds >= totalBuffsSeconds) {
            applyBuffs();
        }
    }

    /**
     * Applies global health and resistance buffs to all alive participants
     * that are online. Offline players receive them when they reconnect.
     */
    private void applyBuffs() {
        buffsApplied = true;
        Bukkit.broadcast(LegacyComponentSerializer.legacySection().deserialize(""));
        Bukkit.broadcast(LegacyComponentSerializer.legacySection().deserialize(Messages.BUFFS_ACTIVATED_BORDER()));
        Bukkit.broadcast(LegacyComponentSerializer.legacySection().deserialize(Messages.BUFFS_ACTIVATED_TITLE()));
        Bukkit.broadcast(LegacyComponentSerializer.legacySection().deserialize(Messages.BUFFS_ACTIVATED_HEARTS((int) settings.getExtraHearts())));
        Bukkit.broadcast(LegacyComponentSerializer.legacySection().deserialize(Messages.BUFFS_ACTIVATED_RESISTANCE()));
        Bukkit.broadcast(LegacyComponentSerializer.legacySection().deserialize(Messages.BUFFS_ACTIVATED_BORDER()));
        Bukkit.broadcast(LegacyComponentSerializer.legacySection().deserialize(""));

        Bukkit.getOnlinePlayers().forEach(this::applyBuffsIfPending);
    }

    /**
     * Gives the buffs to a player if they were already announced and the
     * player has not received them yet (e.g. they were offline).
     */
    public void applyBuffsIfPending(Player p) {
        if (!buffsApplied || buffedPlayers.contains(p.getUniqueId())) {
            return;
        }

        UHCPlayer uhcPlayer = plugin.getPlayerManager().getPlayerByUUID(p.getUniqueId());
        if (uhcPlayer == null || !uhcPlayer.isPlaying() || !uhcPlayer.isAlive()) {
            return;
        }

        buffedPlayers.add(p.getUniqueId());

        AttributeInstance maxHealthAttr = p.getAttribute(Attribute.MAX_HEALTH);
        if (maxHealthAttr != null) {
            double newBase = maxHealthAttr.getBaseValue() + (settings.getExtraHearts() * 2.0);
            maxHealthAttr.setBaseValue(newBase);
            p.setHealth(maxHealthAttr.getValue());
        }

        p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, PotionEffect.INFINITE_DURATION, 1, false, true, true));
        sendTitle(p, Messages.BUFFS_ACTIVATED_TITLE_SCREEN(), Messages.BUFFS_ACTIVATED_SUBTITLE((int) settings.getExtraHearts()));
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.0f);
    }

    /**
     * Sets the world border size based on the elapsed time and selected
     * BorderType. The size is derived from the elapsed time (instead of
     * shrinking incrementally) so it never goes below the minimum and stays
     * correct after a backup restore.
     */
    private void checkWorldBorderState() {
        double maxSize = settings.getMaxWorldSize() * 2.0;
        double minSize = settings.getMinWorldSize() * 2.0;
        int gameSeconds = settings.getGameHours() * 3600 + settings.getGameMinutes() * 60 + settings.getGameSeconds();
        int minBorderSeconds = settings.getMinWorldBorderHours() * 3600 + settings.getMinWorldBorderMinutes() * 60 + settings.getMinWorldBorderSeconds();
        // Time at which the border reaches its minimum size. "Min border time"
        // overrides the game time when set.
        int totalGameSeconds = minBorderSeconds > 0 ? minBorderSeconds : gameSeconds;
        int elapsed = getTotalElapsedSeconds();

        Double target = switch (settings.getBorderType()) {
            case GRADUAL -> {
                if (totalGameSeconds <= 0) {
                    yield null;
                }
                double progress = Math.min(1.0, elapsed / (double) totalGameSeconds);
                yield maxSize - (maxSize - minSize) * progress;
            }
            case INSTANT ->
                elapsed >= totalGameSeconds ? minSize : null;
            case THRESHOLD -> {
                int start = settings.getThresholdStartHours() * 3600 + settings.getThresholdStartMinutes() * 60 + settings.getThresholdStartSeconds();
                int end = settings.getThresholdEndHours() * 3600 + settings.getThresholdEndMinutes() * 60 + settings.getThresholdEndSeconds();
                if (elapsed < start) {
                    yield null;
                }
                if (elapsed >= end || end <= start) {
                    yield minSize;
                }
                double progress = (elapsed - start) / (double) (end - start);
                yield maxSize - (maxSize - minSize) * progress;
            }
            default ->
                null;
        };

        if (target != null) {
            plugin.getWorldManager().setBorderSize(Math.max(minSize, target));
        }
    }

    private void sendTitle(Player player, String title, String subtitle) {
        Title t = Title.title(
                LegacyComponentSerializer.legacySection().deserialize(title),
                LegacyComponentSerializer.legacySection().deserialize(subtitle),
                Title.Times.times(Duration.ofMillis(500), Duration.ofMillis(3500), Duration.ofMillis(1000)));
        player.showTitle(t);
    }

    // Getters and Setters
    public int getElapsedHours() {
        return elapsedHours;
    }

    public void setElapsedHours(int h) {
        this.elapsedHours = h;
    }

    public int getElapsedMinutes() {
        return elapsedMinutes;
    }

    public void setElapsedMinutes(int m) {
        this.elapsedMinutes = m;
    }

    public int getElapsedSeconds() {
        return elapsedSeconds;
    }

    public void setElapsedSeconds(int s) {
        this.elapsedSeconds = s;
    }

    public int getTotalElapsedSeconds() {
        return elapsedHours * 3600 + elapsedMinutes * 60 + elapsedSeconds;
    }

    public int getAgreementElapsedSeconds() {
        return agreementElapsedSeconds;
    }

    public void setAgreementElapsedSeconds(int s) {
        this.agreementElapsedSeconds = s;
    }

    public int getAgreementRemainingSeconds() {
        return Math.max(0, getTotalAgreementSeconds() - agreementElapsedSeconds);
    }

    public boolean isAgreementActive() {
        return agreementActive;
    }

    public void setAgreementActive(boolean a) {
        this.agreementActive = a;
    }

    public int getBuffsElapsedSeconds() {
        return buffsElapsedSeconds;
    }

    public void setBuffsElapsedSeconds(int s) {
        this.buffsElapsedSeconds = s;
    }

    public boolean isBuffsApplied() {
        return buffsApplied;
    }

    public void setBuffsApplied(boolean b) {
        this.buffsApplied = b;
    }

    public Set<UUID> getBuffedPlayers() {
        return buffedPlayers;
    }

    public void setBuffedPlayers(Set<UUID> players) {
        buffedPlayers.clear();
        if (players != null) {
            buffedPlayers.addAll(players);
        }
    }

    public int getSkinShuffleElapsedSeconds() {
        return skinShuffleElapsedSeconds;
    }

    public void setSkinShuffleElapsedSeconds(int s) {
        this.skinShuffleElapsedSeconds = s;
    }

    public boolean isCheckingProximity() {
        return isCheckingProximity;
    }

    public void setCheckingProximity(boolean c) {
        this.isCheckingProximity = c;
    }
}
