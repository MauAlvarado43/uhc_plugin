package vch.uhc.listeners.player;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Chest;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.title.Title;
import vch.uhc.UHC;
import vch.uhc.misc.BaseListener;
import vch.uhc.misc.Messages;
import vch.uhc.misc.constants.GameConstants;
import vch.uhc.misc.enums.EliminationMode;
import vch.uhc.misc.enums.GameState;
import vch.uhc.models.UHCPlayer;

public class PlayerDeathListener extends BaseListener {

    private static final int CHEST_SIZE = 27;
    private static final BlockFace[] ADJACENT_FACES = {BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST, BlockFace.NORTH};

    /**
     * Players waiting to respawn with protection. The value is the respawn
     * location, or null to keep the default respawn location.
     */
    private final Map<UUID, Location> pendingRespawns = new ConcurrentHashMap<>();
    private final Map<UUID, Boolean> pendingRespawnHasLocation = new ConcurrentHashMap<>();

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent e) {

        if (UHC.getPlugin().getSettings().getGameState() != GameState.IN_PROGRESS) {
            return;
        }

        Player victim = e.getEntity();
        Player killer = victim.getKiller();

        // Check combat tracker if no direct killer
        if (killer == null) {
            UUID lastAttackerUUID = UHC.getPlugin().getCombatTracker().getLastAttacker(victim.getUniqueId());
            if (lastAttackerUUID != null) {
                killer = Bukkit.getPlayer(lastAttackerUUID);
            }
        }
        if (killer != null && killer.getUniqueId().equals(victim.getUniqueId())) {
            killer = null;
        }

        // Clear combat tag after death
        UHC.getPlugin().getCombatTracker().clearTag(victim.getUniqueId());

        UHCPlayer uhcVictim = UHC.getPlugin().getPlayerManager().getPlayerByUUID(victim.getUniqueId());

        if (uhcVictim == null || !uhcVictim.isPlaying() || !uhcVictim.isAlive()) {
            return;
        }

        Location deathLoc = victim.getLocation();

        // Add player head if killed by another player
        if (killer != null) {
            ItemStack playerHead = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta skullMeta = (SkullMeta) playerHead.getItemMeta();
            if (skullMeta != null) {
                skullMeta.setOwningPlayer(victim);
                playerHead.setItemMeta(skullMeta);
                e.getDrops().add(playerHead);
            }
        }

        storeDropsInChests(e, deathLoc);

        uhcVictim.removeLife();
        int livesAfterDeath = uhcVictim.getLives();

        // PvP deaths always eliminate; lives only protect against PvE deaths
        boolean wasEliminated = livesAfterDeath <= 0 || killer != null;

        if (wasEliminated) {

            // Lives = 0 marks the player as eliminated. They keep "playing"
            // status so they are included in the next game automatically.
            uhcVictim.setLives(0);

            // Handle elimination based on configured mode
            if (UHC.getPlugin().getSettings().getEliminationMode() == EliminationMode.KICK) {
                Bukkit.getScheduler().runTaskLater(UHC.getPlugin(), () -> {
                    victim.sendMessage(Messages.ELIMINATED());
                    victim.kick(net.kyori.adventure.text.Component.text(Messages.BAN_ELIMINATED()));
                }, 20L);
            } else {
                // Default: SPECTATOR mode
                Bukkit.getScheduler().runTaskLater(UHC.getPlugin(), () -> {
                    if (victim.isDead()) {
                        victim.spigot().respawn();
                    }
                    victim.setGameMode(GameMode.SPECTATOR);
                    victim.sendMessage(Messages.ELIMINATED());
                }, 20L);
            }

        } else {

            // Send death coordinates to player
            victim.sendMessage(Messages.DEATH_CHEST_COORDS(deathLoc.getBlockX(), deathLoc.getBlockY(), deathLoc.getBlockZ()));

            Location safeSpawn = null;
            if (uhcVictim.getSpawn() != null) {
                safeSpawn = UHC.getPlugin().getWorldManager().getSafeRespawnLocation(uhcVictim.getSpawn());
                if (safeSpawn != null && !safeSpawn.equals(uhcVictim.getSpawn())) {
                    uhcVictim.setSpawn(safeSpawn);
                }
            }

            pendingRespawnHasLocation.put(victim.getUniqueId(), safeSpawn != null);
            if (safeSpawn != null) {
                pendingRespawns.put(victim.getUniqueId(), safeSpawn);
            }

            // Auto-respawn; the protection is applied in onPlayerRespawn
            Bukkit.getScheduler().runTaskLater(UHC.getPlugin(), () -> {
                if (victim.isOnline() && victim.isDead()) {
                    victim.spigot().respawn();
                }
            }, 1L);
        }

        UHCPlayer uhcKiller = killer != null
                ? UHC.getPlugin().getPlayerManager().getPlayerByUUID(killer.getUniqueId())
                : null;
        UHC.getPlugin().getStatsManager().recordKill(uhcKiller, uhcVictim);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerRespawn(PlayerRespawnEvent e) {
        Player player = e.getPlayer();
        Boolean hasLocation = pendingRespawnHasLocation.remove(player.getUniqueId());
        if (hasLocation == null) {
            return;
        }

        Location target = pendingRespawns.remove(player.getUniqueId());
        if (hasLocation && target != null) {
            e.setRespawnLocation(target);
        }

        // Apply on the next tick: effects set during the respawn event are lost
        Bukkit.getScheduler().runTaskLater(UHC.getPlugin(), () -> applyRespawnProtection(player), 1L);
    }

    /**
     * Gives the respawn protection so dying at night is not a death sentence.
     * Icons are shown so the player knows how long the protection lasts.
     */
    private void applyRespawnProtection(Player player) {
        if (!player.isOnline()) {
            return;
        }

        UHCPlayer uhcPlayer = UHC.getPlugin().getPlayerManager().getPlayerByUUID(player.getUniqueId());

        // Reset max health to base value (20.0) to balance PvE deaths
        AttributeInstance maxHealthAttr = player.getAttribute(Attribute.MAX_HEALTH);
        if (maxHealthAttr != null) {
            maxHealthAttr.setBaseValue(GameConstants.DEFAULT_MAX_HEALTH);
            player.setHealth(maxHealthAttr.getValue());
        }
        player.setFoodLevel(20);
        player.setFireTicks(0);

        player.addPotionEffect(new PotionEffect(PotionEffectType.SATURATION, 20 * 30, 0, false, false, true));
        player.addPotionEffect(new PotionEffect(PotionEffectType.WATER_BREATHING, 20 * 30, 0, false, false, true));
        player.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, 20 * 60, 0, false, false, true));
        player.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, 20 * 60, 0, false, false, true));
        player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 20 * 15, 0, false, false, true));

        int lives = uhcPlayer != null ? uhcPlayer.getLives() : 0;
        player.sendMessage(Messages.RESPAWN_MESSAGE(lives));
        player.showTitle(Title.title(
                LegacyComponentSerializer.legacySection().deserialize(Messages.RESPAWN_TITLE()),
                LegacyComponentSerializer.legacySection().deserialize(Messages.RESPAWN_SUBTITLE(lives)),
                Title.Times.times(Duration.ofMillis(300), Duration.ofMillis(2500), Duration.ofMillis(700))));
    }

    /**
     * Moves the death drops into one or two chests at the death location.
     * Anything that does not fit is dropped on the ground, so no item is lost.
     */
    private void storeDropsInChests(PlayerDeathEvent e, Location deathLoc) {
        World world = deathLoc.getWorld();
        if (e.getDrops().isEmpty() || world == null) {
            return;
        }

        // Died in the void or above the build limit: keep vanilla drops
        int y = deathLoc.getBlockY();
        if (y < world.getMinHeight() || y >= world.getMaxHeight() - 1) {
            return;
        }

        List<ItemStack> items = new ArrayList<>();
        for (ItemStack item : e.getDrops()) {
            if (item != null && !item.getType().isAir()) {
                items.add(item);
            }
        }
        e.getDrops().clear();

        List<Block> chestBlocks = new ArrayList<>();
        Block first = deathLoc.getBlock();
        if (!canReplace(first)) {
            first = first.getRelative(BlockFace.UP);
        }
        if (canReplace(first)) {
            chestBlocks.add(first);
            if (items.size() > CHEST_SIZE) {
                for (BlockFace face : ADJACENT_FACES) {
                    Block adjacent = first.getRelative(face);
                    if (canReplace(adjacent)) {
                        chestBlocks.add(adjacent);
                        break;
                    }
                }
            }
        }

        List<ItemStack> remaining = items;
        for (Block block : chestBlocks) {
            block.setType(Material.CHEST);
            if (block.getState() instanceof Chest chest) {
                // Block inventory = this chest only, even if it merged with a neighbour
                Inventory inventory = chest.getBlockInventory();
                List<ItemStack> leftover = new ArrayList<>();
                for (ItemStack item : remaining) {
                    leftover.addAll(inventory.addItem(item).values());
                }
                remaining = leftover;
            }
        }

        Location dropLoc = deathLoc.clone().add(0, 0.5, 0);
        for (ItemStack item : remaining) {
            world.dropItemNaturally(dropLoc, item);
        }
    }

    private boolean canReplace(Block block) {
        Material type = block.getType();
        return type.isAir() || block.isLiquid() || block.isReplaceable();
    }

}
