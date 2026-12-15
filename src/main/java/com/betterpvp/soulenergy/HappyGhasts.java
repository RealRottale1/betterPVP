package com.betterpvp.soulenergy;

import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent;
import org.bukkit.Bukkit;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

/** Sets happy ghasts to the configured flying speed. Set on spawn and on every load; the value comes from config. */
final class HappyGhasts implements Listener {
    private final double speed;

    HappyGhasts(SoulEnergy pl) {
        speed = 0.05 * pl.dbl("happy-ghast.speed-multiplier"); // vanilla is 0.05
        Bukkit.getWorlds().forEach(w -> w.getEntities().forEach(this::apply)); // already loaded
    }

    private void apply(Entity e) {
        if (e.getType() != EntityType.HAPPY_GHAST) return;
        var attr = ((LivingEntity) e).getAttribute(Attribute.FLYING_SPEED);
        if (attr != null) attr.setBaseValue(speed);
    }

    @EventHandler
    public void onAdd(EntityAddToWorldEvent e) { apply(e.getEntity()); }
}
