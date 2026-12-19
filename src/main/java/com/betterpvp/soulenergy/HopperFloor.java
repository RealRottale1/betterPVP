package com.betterpvp.soulenergy;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Item;
import org.bukkit.util.Vector;

/**
 * Items act as if hoppers were full blocks: an item that dips into a hopper's bowl is lifted back onto the rim,
 * so water can push it across. A hopper that can take the item still pulls it in from there.
 */
final class HopperFloor {
    static void tick() {
        for (World w : Bukkit.getWorlds())
            for (Item item : w.getEntitiesByClass(Item.class)) {
                Location l = item.getLocation();
                if (l.getBlock().getType() != Material.HOPPER) continue;
                l.setY(l.getBlockY() + 1);
                item.teleport(l);
                Vector v = item.getVelocity();
                if (v.getY() < 0) item.setVelocity(v.setY(0));
            }
    }
}
