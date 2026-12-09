package com.betterpvp.soulenergy;

import io.papermc.paper.event.entity.EntityLungeEvent;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * EPVP rules. Registry-level parts (Lunge max level, Knockback/Sharpness exclusivity, Punch unobtainable)
 * are in SoulEnergyBootstrap; this handles the rest. Items made before these rules are left alone.
 */
public final class Epvp implements Listener {
    private static final List<Material> SPEARS = List.of(Material.WOODEN_SPEAR, Material.STONE_SPEAR, Material.COPPER_SPEAR,
            Material.IRON_SPEAR, Material.GOLDEN_SPEAR, Material.DIAMOND_SPEAR, Material.NETHERITE_SPEAR);
    private final SoulEnergy pl;
    private final Map<UUID, Long> lastLunge = new HashMap<>();

    Epvp(SoulEnergy pl) {
        this.pl = pl;
        for (String r : pl.getConfig().getStringList("epvp.banned-recipes")) {
            NamespacedKey key = NamespacedKey.fromString(r);
            if (key == null || !Bukkit.removeRecipe(key)) pl.getLogger().warning("EPVP: no recipe named " + r + " to remove");
        }
    }

    /**
     * The cooldown belongs to the player, not the item, so swapping to another spear (or swapping items mid-attack)
     * can't dodge it. The ender-pearl style overlay is shown on every spear type.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLunge(EntityLungeEvent e) {
        int max = (int) pl.num("epvp.lunge-max-level");
        if (e.getLungePower() > max) e.setLungePower(max); // also caps Lunge III spears made before EPVP
        if (!(e.getEntity() instanceof Player p)) return;
        long now = System.currentTimeMillis(), cd = pl.num("epvp.lunge-cooldown-seconds");
        Long last = lastLunge.get(p.getUniqueId());
        if (last != null && now - last < cd * 1000) {
            e.setCancelled(true);
            return;
        }
        lastLunge.put(p.getUniqueId(), now);
        for (Material m : SPEARS) p.setCooldown(m, (int) cd * 20);
    }

    /** Punch is unobtainable now; bows that already have it fire arrows as if they didn't. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent e) {
        ItemStack bow = e.getBow();
        if (bow == null || bow.getEnchantmentLevel(Enchantment.PUNCH) == 0 || !(e.getProjectile() instanceof AbstractArrow arrow)) return;
        ItemStack noPunch = bow.clone();
        noPunch.removeEnchantment(Enchantment.PUNCH);
        arrow.setWeapon(noPunch);
    }

    // ---------------------------------------------------------------- axes: Sharpness IV max

    /** Lowers Sharpness on an axe to the cap. Returns true if it changed anything. */
    private boolean capAxe(ItemStack it) {
        int max = (int) pl.num("epvp.axe-max-sharpness");
        if (it == null || !Tag.ITEMS_AXES.isTagged(it.getType()) || it.getEnchantmentLevel(Enchantment.SHARPNESS) <= max) return false;
        it.removeEnchantment(Enchantment.SHARPNESS);
        if (max > 0) it.addUnsafeEnchantment(Enchantment.SHARPNESS, max);
        return true;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onAnvil(PrepareAnvilEvent e) {
        ItemStack r = e.getResult();
        if (r == null || !capAxe(r)) return;
        // Capping can leave the result identical to the input; don't let the player pay XP for nothing.
        e.setResult(r.isSimilar(e.getInventory().getFirstItem()) ? null : r);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEnchant(EnchantItemEvent e) {
        int max = (int) pl.num("epvp.axe-max-sharpness");
        if (Tag.ITEMS_AXES.isTagged(e.getItem().getType()) && e.getEnchantsToAdd().getOrDefault(Enchantment.SHARPNESS, 0) > max)
            e.getEnchantsToAdd().put(Enchantment.SHARPNESS, max);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLoot(LootGenerateEvent e) {
        e.getLoot().forEach(this::capAxe);
    }
}
