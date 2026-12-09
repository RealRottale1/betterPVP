package com.betterpvp.soulenergy;

import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import io.papermc.paper.event.player.PlayerTradeEvent;
import org.bukkit.entity.Villager;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.inventory.meta.Damageable;

import java.util.*;

/** Quality of life: tree felling (sneak + axe on a log), ore vein mining (pickaxe on an ore) and instant villager restock. */
public final class Gathering implements Listener {
    /** Ores that count as one vein: deepslate and normal variants mix, other ores don't. */
    private static final List<Tag<Material>> ORE_FAMILIES = List.of(Tag.COAL_ORES, Tag.COPPER_ORES, Tag.IRON_ORES, Tag.GOLD_ORES,
            Tag.REDSTONE_ORES, Tag.LAPIS_ORES, Tag.DIAMOND_ORES, Tag.EMERALD_ORES);
    private final SoulEnergy pl;
    private boolean breaking; // our own breakBlock calls fire BlockBreakEvent too; don't recurse

    Gathering(SoulEnergy pl) { this.pl = pl; }

    // Instant restock: trades never use up, and ones already locked are refilled when the villager is opened.
    @EventHandler(ignoreCancelled = true)
    public void onTrade(PlayerTradeEvent e) { e.setIncreaseTradeUses(false); }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onOpenVillager(PlayerInteractEntityEvent e) {
        if (!(e.getRightClicked() instanceof Villager v)) return;
        List<MerchantRecipe> recipes = new ArrayList<>(v.getRecipes());
        recipes.forEach(r -> r.setUses(0));
        v.setRecipes(recipes);
    }

    private static Set<Material> family(Material m) {
        for (Tag<Material> t : ORE_FAMILIES) if (t.isTagged(m)) return t.getValues();
        if (m == Material.NETHER_QUARTZ_ORE || m == Material.ANCIENT_DEBRIS) return Set.of(m);
        return null;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (breaking) return;
        Player p = e.getPlayer();
        if (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR) return;
        ItemStack tool = p.getInventory().getItemInMainHand();
        Block b = e.getBlock();
        Set<Material> same;
        int max;
        if (Tag.LOGS.isTagged(b.getType())) {
            if (!p.isSneaking() || !Tag.ITEMS_AXES.isTagged(tool.getType())) return;
            same = Set.of(b.getType()); // only the same wood, so a mixed-wood build isn't flattened
            max = (int) pl.num("gathering.timber-max-blocks");
        } else {
            same = family(b.getType());
            if (same == null || !Tag.ITEMS_PICKAXES.isTagged(tool.getType()) || !b.isPreferredTool(tool)) return;
            max = (int) pl.num("gathering.vein-max-blocks");
        }
        List<Block> extra = connected(b, same, max - 1);
        breaking = true;
        try {
            for (Block x : extra) {
                if (aboutToBreak(p.getInventory().getItemInMainHand())) break; // never destroy the tool
                p.breakBlock(x); // as if the player mined it: drops, Fortune/Silk Touch, durability, XP, protections
            }
        } finally {
            breaking = false;
        }
    }

    /** Blocks of the given types connected to start (including diagonals), nearest first, excluding start. */
    private static List<Block> connected(Block start, Set<Material> types, int limit) {
        List<Block> out = new ArrayList<>();
        Set<Block> seen = new HashSet<>(Set.of(start));
        Deque<Block> queue = new ArrayDeque<>(List.of(start));
        while (!queue.isEmpty() && out.size() < limit) {
            Block cur = queue.poll();
            for (int dx = -1; dx <= 1; dx++)
                for (int dy = -1; dy <= 1; dy++)
                    for (int dz = -1; dz <= 1; dz++) {
                        Block n = cur.getRelative(dx, dy, dz);
                        if (out.size() < limit && types.contains(n.getType()) && seen.add(n)) {
                            out.add(n);
                            queue.add(n);
                        }
                    }
        }
        return out;
    }

    private static boolean aboutToBreak(ItemStack tool) {
        if (!(tool.getItemMeta() instanceof Damageable d) || d.isUnbreakable()) return false;
        int max = d.hasMaxDamage() ? d.getMaxDamage() : tool.getType().getMaxDurability();
        return max > 0 && max - d.getDamage() <= 1;
    }
}
