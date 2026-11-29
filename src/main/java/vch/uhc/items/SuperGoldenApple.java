package vch.uhc.items;

import java.util.Map;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import vch.uhc.misc.BaseItem;

public class SuperGoldenApple extends BaseItem {

    public SuperGoldenApple() {
        // The center must be a plain golden apple (exact match). Otherwise a
        // Super Golden Apple would also match this recipe and collide with the
        // Hyper Golden Apple recipe, which uses the same shape.
        super(new ItemStack(Material.GOLDEN_APPLE), new String[]{"GGG", "GAG", "GGG"}, Map.<Character, Object>of(
                'G', Material.GOLD_INGOT,
                'A', new ItemStack(Material.GOLDEN_APPLE)
        ), vch.uhc.misc.Messages.ITEM_SUPER_GOLDEN_APPLE(), true);
    }

    @Override
    public boolean onConsume(PlayerItemConsumeEvent e) {

        Player player = e.getPlayer();
        ItemStack item = e.getItem();

        if(item.getItemMeta() == null || !item.getItemMeta().getPersistentDataContainer().has(getKey(), PersistentDataType.STRING))
            return false;

        if (!isEnabled())
            return false;

        // 5 Hearts
        double currentHealth = player.getHealth();
        double maxHealth = player.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue();
        double newHealth = Math.min(currentHealth + 10.0, maxHealth);
        player.setHealth(newHealth);
        
        // Absorption II
        player.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 240, 1));
        consumeOne(e);
        
        return true;

    }

}