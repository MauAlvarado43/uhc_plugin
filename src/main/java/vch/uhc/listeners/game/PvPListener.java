package vch.uhc.listeners.game;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;

import vch.uhc.UHC;
import vch.uhc.managers.player.CombatTracker;
import vch.uhc.misc.BaseListener;
import vch.uhc.misc.Messages;
import vch.uhc.misc.enums.GameState;

public class PvPListener extends BaseListener {

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityDamageByEntity(EntityDamageByEntityEvent e) {

        if (UHC.getPlugin().getSettings().getGameState() != GameState.IN_PROGRESS) {
            return;
        }

        if (!(e.getEntity() instanceof Player victim)) {
            return;
        }

        // Covers melee hits and projectiles/potions thrown by a player
        Player attacker = CombatTracker.resolveAttacker(e.getDamager());
        if (attacker == null || attacker.getUniqueId().equals(victim.getUniqueId())) {
            return;
        }

        if (UHC.getPlugin().getGameTimerManager().isAgreementActive()) {
            e.setCancelled(true);

            attacker.sendMessage(Messages.PVP_DISABLED_AGREEMENT());

            int remainingSeconds = UHC.getPlugin().getGameTimerManager().getAgreementRemainingSeconds();
            int minutes = remainingSeconds / 60;
            int seconds = remainingSeconds % 60;

            attacker.sendMessage(Messages.PVP_TIME_REMAINING(minutes, seconds));
        } else {
            UHC.getPlugin().getCombatTracker().tagPlayer(victim.getUniqueId(), attacker.getUniqueId());
        }
    }

}
