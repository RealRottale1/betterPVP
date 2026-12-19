package com.betterpvp.soulenergy;

import io.papermc.paper.event.entity.EntityKnockbackEvent;
import io.papermc.paper.event.entity.EntityLungeEvent;
import io.papermc.paper.event.entity.EntityPushedByEntityAttackEvent;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Guardian;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDispenseLootEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * EPVP rules. Registry-level parts (Lunge and Density max level, Knockback/Sharpness exclusivity, no Punch/Thorns)
 * are in SoulEnergyBootstrap; this handles the rest. Older items are left alone, except Lunge and Density (capped on use).
 */
public final class Epvp implements Listener {
    private static final List<Material> SPEARS = List.of(Material.WOODEN_SPEAR, Material.STONE_SPEAR, Material.COPPER_SPEAR,
            Material.IRON_SPEAR, Material.GOLDEN_SPEAR, Material.DIAMOND_SPEAR, Material.NETHERITE_SPEAR);
    private final SoulEnergy pl;
    private final Map<UUID, Long> lastLunge = new HashMap<>();

    Epvp(SoulEnergy pl) {
        this.pl = pl;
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

    /** A Punch arrow gives its extra push as a separate PUSH; the arrow's ordinary knockback has another cause and is untouched. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPunch(EntityPushedByEntityAttackEvent e) {
        if (e.getCause() == EntityKnockbackEvent.Cause.PUSH && e.getPushedBy() instanceof AbstractArrow)
            e.setKnockback(e.getKnockback().multiply(pl.dbl("epvp.punch-multiplier")));
    }

    /** Guardian spikes share the THORNS cause but aren't the enchantment. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onThorns(EntityDamageByEntityEvent e) {
        if (e.getCause() == DamageCause.THORNS && !(e.getDamager() instanceof Guardian))
            e.setDamage(e.getDamage() * pl.dbl("epvp.thorns-multiplier"));
    }

    /** New maces can't exceed the cap (SoulEnergyBootstrap); ones made before it are lowered when they are swung. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onAttack(PrePlayerAttackEntityEvent e) {
        cap(e.getPlayer().getInventory().getItemInMainHand(), Enchantment.DENSITY, (int) pl.num("epvp.density-max-level"));
    }

    private static boolean cap(ItemStack it, Enchantment ench, int max) {
        if (it.getEnchantmentLevel(ench) <= max) return false;
        it.removeEnchantment(ench);
        if (max > 0) it.addUnsafeEnchantment(ench, max);
        return true;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLoot(LootGenerateEvent e) {
        e.setLoot(e.getLoot().stream().map(Epvp::withoutRemoved).toList());
    }

    /** Trial vaults and spawners. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onVaultLoot(BlockDispenseLootEvent e) {
        e.setDispensedLoot(e.getDispensedLoot().stream().map(Epvp::withoutRemoved).toList());
    }

    /** Some loot tables name Punch directly instead of using the tags, so freshly generated loot is cleaned as well. */
    private static ItemStack withoutRemoved(ItemStack it) {
        if (it == null) return null;
        it.removeEnchantment(Enchantment.PUNCH);
        it.removeEnchantment(Enchantment.THORNS);
        if (!(it.getItemMeta() instanceof EnchantmentStorageMeta m)) return it;
        if (!(m.removeStoredEnchant(Enchantment.PUNCH) | m.removeStoredEnchant(Enchantment.THORNS))) return it;
        if (!m.hasStoredEnchants()) return ItemStack.of(Material.BOOK, it.getAmount());
        it.setItemMeta(m);
        return it;
    }
}
