package com.betterpvp.soulenergy;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.key.Key;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;

public enum CustomEnchant {
    SLICK("slick", "Slick", 1, 2, "Boots: instantly breaks cobwebs you touch."),
    TRACKING("tracking", "Tracking", 1, 2, "Weapons/bows: hits make the target glow."),
    WITHERING("withering", "Withering", 2, 3, "Melee: hits apply Wither I."),
    RESPAWN("respawn", "Respawn", 1, 4, "Item is kept on death (loses 1/3 durability)."),
    PHANTOM("phantom", "Phantom", 1, 2, "Helmets: phantoms won't target you."),
    INVISIBLE("invisible", "Invisible", 1, 1, "Armor: this piece is not drawn while worn."),
    LIFESTEAL("lifesteal", "Lifesteal", 2, 3, "Melee: heal part of the damage you deal."),
    REPLANT("replant", "Replant", 1, 1, "Hoes: harvested crops replant themselves."),
    SPAWNER_TOUCH("spawner_touch", "Spawner Touch", 1, 4, "Pickaxes: mine spawners and place them again.");

    public final Key key;
    public final String id, display, description;
    public final int maxLevel, anvilCost;

    CustomEnchant(String id, String display, int maxLevel, int anvilCost, String description) {
        this.id = id;
        this.key = Key.key("soulenergy", id);
        this.display = display;
        this.maxLevel = maxLevel;
        this.anvilCost = anvilCost;
        this.description = description;
    }

    public Enchantment get() {
        return RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT).getOrThrow(key);
    }

    public int level(ItemStack item) {
        return item == null || item.isEmpty() ? 0 : item.getEnchantmentLevel(get());
    }
}
