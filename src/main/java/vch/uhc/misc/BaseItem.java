package vch.uhc.misc;

import java.util.Map;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import vch.uhc.UHC;

public class BaseItem {

    private ItemStack itemStack;
    private ShapedRecipe recipe;
    private boolean enabled = true;
    final private NamespacedKey key;
    final private String name;

    public BaseItem(ItemStack itemStack, String[] shape, Map<Character, Material> ingredients, String name) {

        this.itemStack = itemStack;
        this.key = new NamespacedKey(UHC.getPlugin(), this.getClass().getSimpleName());
        this.name = name;

        createItemMeta(name);
        createRecipe(shape, ingredients);

    }

    public BaseItem(ItemStack itemStack, String[] shape, Map<Character, Object> ingredientsWithItems, String name, boolean customRecipe) {

        this.itemStack = itemStack;
        this.key = new NamespacedKey(UHC.getPlugin(), this.getClass().getSimpleName());
        this.name = name;

        createItemMeta(name);
        createCustomRecipe(shape, ingredientsWithItems);

    }

    private void createItemMeta(String customName) {

        ItemMeta itemMeta = itemStack.getItemMeta();
        assert itemMeta != null;

        itemMeta.displayName(LegacyComponentSerializer.legacySection().deserialize(customName));
        itemMeta.getPersistentDataContainer().set(key, PersistentDataType.STRING, this.getClass().getSimpleName());
        itemStack.setItemMeta(itemMeta);

    }

    private void createRecipe(String[] shape, Map<Character, Material> ingredients) {

        recipe = new ShapedRecipe(key, itemStack);
        recipe.shape(shape);

        for (Map.Entry<Character, Material> entry : ingredients.entrySet()) {
            recipe.setIngredient(entry.getKey(), entry.getValue());
        }

    }

    private void createCustomRecipe(String[] shape, Map<Character, Object> ingredients) {

        recipe = new ShapedRecipe(key, itemStack);
        recipe.shape(shape);

        for (Map.Entry<Character, Object> entry : ingredients.entrySet()) {
            switch (entry.getValue()) {
                case Material material -> recipe.setIngredient(entry.getKey(), material);
                case ItemStack ingredientStack -> recipe.setIngredient(entry.getKey(), RecipeChoice.exactChoice(ingredientStack));
                default -> {
                }
            }
        }

    }

    public ItemStack getItemStack() {
        return itemStack;
    }

    public ShapedRecipe getRecipe() {
        return recipe;
    }

    public NamespacedKey getKey() {
        return key;
    }

    public void setItemStack(ItemStack itemStack) {
        this.itemStack = itemStack;
    }

    public void setRecipe(ShapedRecipe recipe) {
        this.recipe = recipe;
    }

    public void enable() {
        enabled = true;
    }

    public void disable() {
        enabled = false;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public String getName() {
        return name;
    }

    public void register() {
        if (Bukkit.getRecipe(key) != null) {
            Bukkit.removeRecipe(key);
        }
        // Minecraft resends recipes to online players automatically
        Bukkit.addRecipe(recipe);
    }

    public void unregister() {
        Bukkit.removeRecipe(key);
    }

    public boolean onConsume(PlayerItemConsumeEvent e) {
        return false;
    }

    /**
     * Removes one item from the hand the player is eating with. Needed when
     * the consume event is cancelled to replace the vanilla effects.
     */
    protected void consumeOne(PlayerItemConsumeEvent e) {
        PlayerInventory inventory = e.getPlayer().getInventory();
        EquipmentSlot hand = e.getHand();
        ItemStack inHand = inventory.getItem(hand);
        if (inHand.getAmount() <= 1) {
            inventory.setItem(hand, null);
        } else {
            inHand.setAmount(inHand.getAmount() - 1);
            inventory.setItem(hand, inHand);
        }
    }

}
