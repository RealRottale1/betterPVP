package com.betterpvp.soulenergy;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.entity.EntityType;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.Locale;

/** Pets and spawners sold in the shop, Spawner Touch, and keeping a spawner's mob fixed. */
final class Spawners implements Listener {
    /** A shop offer; spawns is set for spawners only. The price is prices.mobs.(id) in config.yml. */
    record Mob(String id, String display, Material material, EntityType spawns, String description) { }

    static final Mob[] MOBS = {
            new Mob("parrot", "Parrot Spawn Egg", Material.PARROT_SPAWN_EGG, null, "Hatches a parrot."),
            new Mob("cat", "Cat Spawn Egg", Material.CAT_SPAWN_EGG, null, "Hatches a cat."),
            new Mob("axolotl", "Axolotl Bucket", Material.AXOLOTL_BUCKET, null, "An axolotl in a bucket."),
            new Mob("goat", "Goat Spawn Egg", Material.GOAT_SPAWN_EGG, null, "Hatches a goat."),
            new Mob("fox", "Fox Spawn Egg", Material.FOX_SPAWN_EGG, null, "Hatches a fox."),
            new Mob("zombie_spawner", "Zombie Spawner", Material.SPAWNER, EntityType.ZOMBIE, "Spawns zombies."),
            new Mob("skeleton_spawner", "Skeleton Spawner", Material.SPAWNER, EntityType.SKELETON, "Spawns skeletons."),
            new Mob("spider_spawner", "Spider Spawner", Material.SPAWNER, EntityType.SPIDER, "Spawns spiders."),
            new Mob("creeper_spawner", "Creeper Spawner", Material.SPAWNER, EntityType.CREEPER, "Spawns creepers."),
    };

    private final NamespacedKey typeKey;

    Spawners(SoulEnergy pl) { typeKey = new NamespacedKey(pl, "spawner_type"); }

    ItemStack item(Mob m) { return m.spawns() == null ? ItemStack.of(m.material()) : spawner(m.spawns()); }

    // Vanilla ignores a spawner item's block data when a non-op places it, so the mob is stored on the item and applied on place.
    private ItemStack spawner(EntityType type) {
        ItemStack it = ItemStack.of(Material.SPAWNER);
        String words = type.getKey().getKey().replace('_', ' ');
        String name = Character.toUpperCase(words.charAt(0)) + words.substring(1) + " Spawner";
        it.editMeta(meta -> {
            meta.itemName(Component.text(name).decoration(TextDecoration.ITALIC, false));
            meta.getPersistentDataContainer().set(typeKey, PersistentDataType.STRING, type.name().toLowerCase(Locale.ROOT));
        });
        return it;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Block b = e.getBlock();
        if (b.getType() != Material.SPAWNER || e.getPlayer().getGameMode() == GameMode.CREATIVE
                || CustomEnchant.SPAWNER_TOUCH.level(e.getPlayer().getInventory().getItemInMainHand()) == 0) return;
        EntityType type = ((CreatureSpawner) b.getState()).getSpawnedType();
        if (type == null) return; // an empty spawner breaks as usual
        e.setExpToDrop(0); // or place-and-break would farm XP
        b.getWorld().dropItemNaturally(b.getLocation().add(0.5, 0.5, 0.5), spawner(type));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (e.getBlockPlaced().getType() != Material.SPAWNER) return;
        String type = e.getItemInHand().getPersistentDataContainer().get(typeKey, PersistentDataType.STRING);
        if (type == null) return;
        CreatureSpawner state = (CreatureSpawner) e.getBlockPlaced().getState();
        state.setSpawnedType(EntityType.valueOf(type.toUpperCase(Locale.ROOT)));
        state.update();
    }

    /** A spawn egg used on a spawner would change its mob; only creative-mode admins may do that. */
    @EventHandler
    public void onEgg(PlayerInteractEvent e) {
        if (e.getAction() == Action.RIGHT_CLICK_BLOCK && e.getClickedBlock() != null && e.getClickedBlock().getType() == Material.SPAWNER
                && e.getItem() != null && e.getItem().getType().name().endsWith("_SPAWN_EGG")
                && e.getPlayer().getGameMode() != GameMode.CREATIVE) e.setCancelled(true);
    }
}
