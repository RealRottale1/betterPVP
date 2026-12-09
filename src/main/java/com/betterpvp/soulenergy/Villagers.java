package com.betterpvp.soulenergy;

import com.destroystokyo.paper.entity.villager.Reputation;
import com.destroystokyo.paper.entity.villager.ReputationType;
import io.papermc.paper.event.player.PlayerTradeEvent;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Villager;
import org.bukkit.entity.ZombieVillager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityTransformEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Instant restock, and curing discounts that stack (vanilla caps the cure discount at one cure). */
final class Villagers implements Listener {
    private static final String CURES = "cures_"; // per-player cure count, kept on the villager across infection and cure
    private static final int REP_PER_CURE = 20;   // what one vanilla cure adds to MAJOR_POSITIVE
    private final SoulEnergy pl;

    Villagers(SoulEnergy pl) { this.pl = pl; }

    // Trades never use up, and ones already locked are refilled when the villager is opened.
    @EventHandler(ignoreCancelled = true)
    public void onTrade(PlayerTradeEvent e) { e.setIncreaseTradeUses(false); }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onOpen(PlayerInteractEntityEvent e) {
        if (!(e.getRightClicked() instanceof Villager v)) return;
        List<MerchantRecipe> recipes = new ArrayList<>(v.getRecipes());
        recipes.forEach(r -> r.setUses(0));
        v.setRecipes(recipes);
    }

    @EventHandler(ignoreCancelled = true)
    public void onTransform(EntityTransformEvent e) {
        Entity from = e.getEntity(), to = e.getTransformedEntity();
        boolean infected = from instanceof Villager && to instanceof ZombieVillager;
        boolean cured = from instanceof ZombieVillager && to instanceof Villager && e.getTransformReason() == EntityTransformEvent.TransformReason.CURED;
        if (!infected && !cured) return;
        // Conversion makes a new entity, so carry the counts over ourselves rather than trust vanilla to.
        var src = from.getPersistentDataContainer();
        var dst = to.getPersistentDataContainer();
        for (NamespacedKey k : src.getKeys())
            if (k.getNamespace().equals("soulenergy") && k.getKey().startsWith(CURES)) {
                Integer n = src.get(k, PersistentDataType.INTEGER);
                if (n != null) dst.set(k, PersistentDataType.INTEGER, n);
            }
        OfflinePlayer curer = cured ? ((ZombieVillager) from).getConversionPlayer() : null;
        if (curer == null) return;
        UUID id = curer.getUniqueId();
        NamespacedKey key = new NamespacedKey(pl, CURES + id);
        int n = Math.min(dst.getOrDefault(key, PersistentDataType.INTEGER, 0) + 1, (int) pl.num("villagers.cure-stack-max"));
        dst.set(key, PersistentDataType.INTEGER, n);
        Villager v = (Villager) to;
        // Vanilla adds its single cure bonus right after this event, so set the stacked total a tick later.
        Bukkit.getScheduler().runTask(pl, () -> {
            Reputation r = v.getReputation(id);
            if (r.getReputation(ReputationType.MAJOR_POSITIVE) >= n * REP_PER_CURE) return;
            r.setReputation(ReputationType.MAJOR_POSITIVE, n * REP_PER_CURE);
            v.setReputation(id, r);
        });
    }
}
