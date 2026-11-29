package vch.uhc.managers.player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.entity.AreaEffectCloud;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;

/**
 * Tracks player combat to determine if a death should be considered PvP.
 * Records the last attacker and time of attack for each player.
 */
public class CombatTracker {
    
    private static final long COMBAT_TAG_DURATION = 10000; // 10 seconds
    
    private final Map<UUID, CombatTag> combatTags = new ConcurrentHashMap<>();
    
    /**
     * Records that a player was attacked by another player.
     * 
     * @param victimUUID UUID of the player that was attacked
     * @param attackerUUID UUID of the attacking player
     */
    public void tagPlayer(UUID victimUUID, UUID attackerUUID) {
        combatTags.put(victimUUID, new CombatTag(attackerUUID, System.currentTimeMillis()));
    }
    
    /**
     * Gets the last player who attacked the victim if still in combat.
     * 
     * @param victimUUID UUID of the potential victim
     * @return UUID of the last attacker if in combat, null otherwise
     */
    public UUID getLastAttacker(UUID victimUUID) {
        CombatTag tag = combatTags.get(victimUUID);
        if (tag == null) {
            return null;
        }
        
        long timeSinceAttack = System.currentTimeMillis() - tag.timestamp;
        if (timeSinceAttack > COMBAT_TAG_DURATION) {
            combatTags.remove(victimUUID);
            return null;
        }
        
        return tag.attackerUUID;
    }
    
    /**
     * Removes combat tag from a player.
     * 
     * @param playerUUID UUID of the player
     */
    public void clearTag(UUID playerUUID) {
        combatTags.remove(playerUUID);
    }
    
    /**
     * Clears all combat tags.
     */
    public void clearAll() {
        combatTags.clear();
    }
    
    /**
     * Checks if a player is currently in combat.
     * 
     * @param playerUUID UUID of the player
     * @return true if player is in combat
     */
    public boolean isInCombat(UUID playerUUID) {
        return getLastAttacker(playerUUID) != null;
    }
    
    /**
     * Resolves the player responsible for damage, following projectiles
     * (arrows, tridents, thrown potions, snowballs...) and lingering potion
     * clouds back to the player who shot or threw them.
     *
     * @param damager The direct damager entity of the event
     * @return The responsible player, or null if it was not a player
     */
    public static Player resolveAttacker(Entity damager) {
        if (damager instanceof Player player) {
            return player;
        }
        if (damager instanceof Projectile projectile && projectile.getShooter() instanceof Player shooter) {
            return shooter;
        }
        if (damager instanceof AreaEffectCloud cloud && cloud.getSource() instanceof Player source) {
            return source;
        }
        return null;
    }

    private static class CombatTag {
        final UUID attackerUUID;
        final long timestamp;
        
        CombatTag(UUID attackerUUID, long timestamp) {
            this.attackerUUID = attackerUUID;
            this.timestamp = timestamp;
        }
    }
}
