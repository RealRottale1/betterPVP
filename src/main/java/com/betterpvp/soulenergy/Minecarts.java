package com.betterpvp.soulenergy;

import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Minecart;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

/** Faster minecarts. Paper's per-cart max speed caps carts on every rail type; powered rails then accelerate up to it. */
final class Minecarts implements Listener {
    private final double speed; // blocks per tick; vanilla is 0.4 (8 blocks/s)

    Minecarts(SoulEnergy pl) {
        speed = pl.dbl("minecarts.max-speed-blocks-per-second") / 20;
        Bukkit.getWorlds().forEach(w -> w.getEntitiesByClass(Minecart.class).forEach(m -> m.setMaxSpeed(speed))); // already loaded
    }

    @EventHandler // spawned, placed, or loaded with a chunk
    public void onAdd(EntityAddToWorldEvent e) {
        if (e.getEntity() instanceof Minecart m) m.setMaxSpeed(speed);
    }
}
