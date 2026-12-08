package com.betterpvp.soulenergy;

import com.destroystokyo.paper.event.player.PlayerPostRespawnEvent;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.potion.PotionEffect;

import java.util.Set;

/** Section 8.2: owned power-ups are re-applied after milk, totems, /effect clear, death and relog (and every second as a safety net). */
public final class Powerups implements Listener {
    private static final Attribute[] REACH = {Attribute.BLOCK_INTERACTION_RANGE, Attribute.ENTITY_INTERACTION_RANGE};
    private final SoulEnergy pl;
    private final NamespacedKey reachKey;

    Powerups(SoulEnergy pl) {
        this.pl = pl;
        reachKey = new NamespacedKey(pl, "reach");
    }

    void apply(Player p) {
        if (!p.isOnline() || p.isDead()) return;
        Set<Powerup> owned = pl.store.get(p.getUniqueId()).powerups;
        for (Powerup u : owned) {
            if (u.effect == null) continue;
            PotionEffect cur = p.getPotionEffect(u.effect);
            // leave stronger temporary effects (e.g. a Speed II potion) alone; ours comes back once it ends
            if (cur == null || !cur.isInfinite() && cur.getAmplifier() == 0)
                p.addPotionEffect(new PotionEffect(u.effect, PotionEffect.INFINITE_DURATION, 0, false, false, true));
        }
        double bonus = pl.dbl("powerups.reach-bonus");
        for (Attribute a : REACH) {
            AttributeInstance ai = p.getAttribute(a);
            if (ai == null) continue;
            AttributeModifier m = ai.getModifier(reachKey);
            boolean want = owned.contains(Powerup.REACH);
            if (m != null && (!want || m.getAmount() != bonus)) ai.removeModifier(reachKey);
            if (want && (m == null || m.getAmount() != bonus))
                ai.addTransientModifier(new AttributeModifier(reachKey, bonus, AttributeModifier.Operation.ADD_NUMBER));
        }
    }

    /** After a combat death: drop the effects we granted and the reach bonus. */
    void clear(Player p) {
        for (Powerup u : Powerup.values()) {
            PotionEffect cur = u.effect == null ? null : p.getPotionEffect(u.effect);
            if (cur != null && cur.isInfinite()) p.removePotionEffect(u.effect);
        }
        for (Attribute a : REACH) {
            AttributeInstance ai = p.getAttribute(a);
            if (ai != null) ai.removeModifier(reachKey);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEffect(EntityPotionEffectEvent e) {
        if (e.getEntity() instanceof Player p && (e.getAction() == EntityPotionEffectEvent.Action.REMOVED || e.getAction() == EntityPotionEffectEvent.Action.CLEARED))
            Bukkit.getScheduler().runTask(pl, () -> apply(p));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) { Bukkit.getScheduler().runTaskLater(pl, () -> apply(e.getPlayer()), 2); }

    @EventHandler
    public void onRespawn(PlayerPostRespawnEvent e) { apply(e.getPlayer()); }
}
