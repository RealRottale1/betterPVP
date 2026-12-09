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
    private final NamespacedKey reachKey, vitalityKey;

    Powerups(SoulEnergy pl) {
        this.pl = pl;
        reachKey = new NamespacedKey(pl, "reach");
        vitalityKey = new NamespacedKey(pl, "vitality");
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
        for (Attribute a : REACH) modifier(p, a, reachKey, owned.contains(Powerup.REACH), pl.dbl("powerups.reach-bonus"));
        modifier(p, Attribute.MAX_HEALTH, vitalityKey, owned.contains(Powerup.VITALITY), pl.dbl("powerups.vitality-health"));
    }

    // Persistent (saved with the player) so a relog doesn't clamp health down to 20 before we re-add it.
    private static void modifier(Player p, Attribute attr, NamespacedKey key, boolean want, double amount) {
        AttributeInstance ai = p.getAttribute(attr);
        if (ai == null) return;
        AttributeModifier m = ai.getModifier(key);
        if (m != null && (!want || m.getAmount() != amount)) ai.removeModifier(key);
        if (want && (m == null || m.getAmount() != amount))
            ai.addModifier(new AttributeModifier(key, amount, AttributeModifier.Operation.ADD_NUMBER));
    }

    /** After a combat death: drop the effects we granted and the reach bonus. */
    void clear(Player p) {
        for (Powerup u : Powerup.values()) {
            PotionEffect cur = u.effect == null ? null : p.getPotionEffect(u.effect);
            if (cur != null && cur.isInfinite()) p.removePotionEffect(u.effect);
        }
        for (Attribute a : REACH) modifier(p, a, reachKey, false, 0);
        modifier(p, Attribute.MAX_HEALTH, vitalityKey, false, 0);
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
