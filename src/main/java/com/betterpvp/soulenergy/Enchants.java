package com.betterpvp.soulenergy;

import com.destroystokyo.paper.event.player.PlayerPostRespawnEvent;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.VillagerAcquireTradeEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;

import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/** Section 8.4: behaviour of Respawn, Tracking, Withering and Slick. */
public final class Enchants implements Listener {
    private final SoulEnergy pl;

    Enchants(SoulEnergy pl) { this.pl = pl; }

    public static ItemStack book(CustomEnchant ce) {
        ItemStack b = ItemStack.of(Material.ENCHANTED_BOOK);
        b.editMeta(EnchantmentStorageMeta.class, m -> m.addStoredEnchant(ce.get(), 1, true));
        return b;
    }

    public static ItemStack randomBook() {
        CustomEnchant[] all = CustomEnchant.values();
        return book(all[ThreadLocalRandom.current().nextInt(all.length)]);
    }

    /** Damage value after a Respawn death, or -1 if the item breaks. */
    static int respawnDamage(int max, int damage, long divisor) {
        int remaining = max - damage - (int) Math.max(1, max / divisor);
        return remaining <= 0 ? -1 : max - remaining;
    }

    /** What a Respawn item comes back as after a death; null if it has no Respawn or it broke. */
    static ItemStack afterDeath(ItemStack it, long divisor) {
        if (CustomEnchant.RESPAWN.level(it) == 0) return null;
        ItemStack copy = it.clone();
        if (!(copy.getItemMeta() instanceof Damageable dm) || dm.isUnbreakable()) return copy;
        int max = dm.hasMaxDamage() ? dm.getMaxDamage() : copy.getType().getMaxDurability();
        if (max <= 0) return copy;
        int dmg = respawnDamage(max, dm.getDamage(), divisor);
        if (dmg < 0) return null;
        dm.setDamage(dmg);
        copy.setItemMeta(dm);
        return copy;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent e) {
        if (e.getKeepInventory()) return;
        PlayerData d = pl.store.get(e.getPlayer().getUniqueId());
        ItemStack[] c = e.getPlayer().getInventory().getContents();
        for (int i = 0; i < c.length; i++) {
            if (c[i] == null || CustomEnchant.RESPAWN.level(c[i]) == 0) continue;
            e.getDrops().remove(c[i]);
            ItemStack kept = afterDeath(c[i], pl.num("enchantments.respawn-durability-divisor"));
            if (kept != null) d.pendingRespawnItems.put(i, kept);
        }
        if (!d.pendingRespawnItems.isEmpty()) pl.store.save();
    }

    @EventHandler
    public void onRespawn(PlayerPostRespawnEvent e) {
        Player p = e.getPlayer();
        PlayerData d = pl.store.get(p.getUniqueId());
        if (d.pendingRespawnItems.isEmpty()) return;
        PlayerInventory inv = p.getInventory();
        for (Map.Entry<Integer, ItemStack> en : d.pendingRespawnItems.entrySet()) {
            ItemStack cur = inv.getItem(en.getKey());
            if (cur == null || cur.isEmpty()) inv.setItem(en.getKey(), en.getValue());
            else inv.addItem(en.getValue()).values().forEach(x -> p.getWorld().dropItemNaturally(p.getLocation(), x));
        }
        d.pendingRespawnItems.clear();
        pl.store.save();
    }

    private static void extend(LivingEntity le, PotionEffectType type, int ticks) {
        PotionEffect cur = le.getPotionEffect(type);
        if (cur == null || cur.getAmplifier() == 0 && !cur.isInfinite() && cur.getDuration() < ticks)
            le.addPotionEffect(new PotionEffect(type, ticks, 0));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof LivingEntity victim) || e.getFinalDamage() <= 0) return;
        Player attacker;
        ItemStack weapon;
        boolean melee = false;
        if (e.getDamager() instanceof Player p && (e.getCause() == DamageCause.ENTITY_ATTACK || e.getCause() == DamageCause.ENTITY_SWEEP_ATTACK)) {
            attacker = p;
            weapon = p.getInventory().getItemInMainHand();
            melee = true;
        } else if (e.getDamager() instanceof AbstractArrow arrow && arrow.getShooter() instanceof Player p) {
            attacker = p;
            weapon = arrow instanceof Trident t ? t.getItemStack() : arrow.getWeapon();
        } else return;

        if (CustomEnchant.TRACKING.level(weapon) > 0) extend(victim, PotionEffectType.GLOWING, (int) pl.num("enchantments.tracking-glow-seconds") * 20);
        int w = CustomEnchant.WITHERING.level(weapon);
        if (melee && w > 0) {
            int ticks = (int) (pl.num("enchantments.withering-seconds-per-level") * 20 * w);
            extend(victim, PotionEffectType.WITHER, ticks);
            if (victim instanceof Player v) pl.combat.markDot(v.getUniqueId(), attacker.getUniqueId(), ticks);
        }
    }

    /** Every tick: boots with Slick break any cobweb the wearer's hitbox touches. */
    void slickTick() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getGameMode() == GameMode.SPECTATOR || CustomEnchant.SLICK.level(p.getInventory().getBoots()) == 0) continue;
            BoundingBox b = p.getBoundingBox();
            for (int x = (int) Math.floor(b.getMinX()); x <= (int) Math.floor(b.getMaxX()); x++)
                for (int y = (int) Math.floor(b.getMinY()); y <= (int) Math.floor(b.getMaxY()); y++)
                    for (int z = (int) Math.floor(b.getMinZ()); z <= (int) Math.floor(b.getMaxZ()); z++) {
                        Block bl = p.getWorld().getBlockAt(x, y, z);
                        if (bl.getType() == Material.COBWEB) bl.breakNaturally(new ItemStack(Material.IRON_SWORD), true) /* sword tool = drops string */;
                    }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTrade(VillagerAcquireTradeEvent e) {
        ItemStack r = e.getRecipe().getResult();
        for (CustomEnchant ce : CustomEnchant.values())
            if (ce.level(r) > 0 || r.getItemMeta() instanceof EnchantmentStorageMeta m && m.hasStoredEnchant(ce.get())) {
                e.setCancelled(true);
                return;
            }
    }
}
