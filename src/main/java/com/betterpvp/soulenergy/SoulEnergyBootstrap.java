package com.betterpvp.soulenergy;

import io.papermc.paper.plugin.bootstrap.BootstrapContext;
import io.papermc.paper.plugin.bootstrap.PluginBootstrap;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.data.EnchantmentRegistryEntry.EnchantmentCost;
import io.papermc.paper.registry.event.RegistryEvents;
import io.papermc.paper.registry.keys.EnchantmentKeys;
import io.papermc.paper.registry.keys.tags.ItemTypeTagKeys;
import io.papermc.paper.registry.set.RegistrySet;
import io.papermc.paper.registry.tag.TagKey;
import org.bukkit.configuration.file.YamlConfiguration;
import io.papermc.paper.tag.TagEntry;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemType;

import java.util.List;

/** Registers the four custom enchantments as real data-driven enchantments so the vanilla anvil handles them. */
public final class SoulEnergyBootstrap implements PluginBootstrap {
    static final TagKey<ItemType> TRACKING_ITEMS = TagKey.create(RegistryKey.ITEM, Key.key("soulenergy", "tracking_items"));
    static final TagKey<ItemType> WITHERING_ITEMS = TagKey.create(RegistryKey.ITEM, Key.key("soulenergy", "withering_items"));

    @Override
    public void bootstrap(BootstrapContext ctx) {
        var lm = ctx.getLifecycleManager();
        lm.registerEventHandler(LifecycleEvents.TAGS.preFlatten(RegistryKey.ITEM), ev -> {
            ev.registrar().setTag(TRACKING_ITEMS, List.of(
                    TagEntry.tagEntry(ItemTypeTagKeys.ENCHANTABLE_WEAPON), TagEntry.tagEntry(ItemTypeTagKeys.ENCHANTABLE_BOW),
                    TagEntry.tagEntry(ItemTypeTagKeys.ENCHANTABLE_CROSSBOW), TagEntry.tagEntry(ItemTypeTagKeys.ENCHANTABLE_TRIDENT)));
            ev.registrar().setTag(WITHERING_ITEMS, List.of(
                    TagEntry.tagEntry(ItemTypeTagKeys.ENCHANTABLE_WEAPON), TagEntry.tagEntry(ItemTypeTagKeys.ENCHANTABLE_TRIDENT)));
        });
        // ---- EPVP: changes to vanilla enchantments (enforced everywhere: tables, anvils, loot, trades)
        int lungeMax = YamlConfiguration.loadConfiguration(ctx.getDataDirectory().resolve("config.yml").toFile())
                .getInt("epvp.lunge-max-level", 2);
        lm.registerEventHandler(RegistryEvents.ENCHANTMENT.entryAdd()
                .newHandler(e -> e.builder().maxLevel(lungeMax)).filter(EnchantmentKeys.LUNGE));
        lm.registerEventHandler(RegistryEvents.ENCHANTMENT.entryAdd()
                .newHandler(e -> e.builder().exclusiveWith(RegistrySet.keySet(RegistryKey.ENCHANTMENT, EnchantmentKeys.SHARPNESS)))
                .filter(EnchantmentKeys.KNOCKBACK));
        lm.registerEventHandler(RegistryEvents.ENCHANTMENT.entryAdd() // no item accepts Punch any more
                .newHandler(e -> e.builder().supportedItems(RegistrySet.keySet(RegistryKey.ITEM))).filter(EnchantmentKeys.PUNCH));

        // Not added to any enchantment tag (in_enchanting_table, tradeable, on_random_loot, ...) so vanilla never rolls them.
        lm.registerEventHandler(RegistryEvents.ENCHANTMENT.compose().newHandler(ev -> {
            for (CustomEnchant ce : CustomEnchant.values()) {
                TagKey<ItemType> items = switch (ce) {
                    case SLICK -> ItemTypeTagKeys.ENCHANTABLE_FOOT_ARMOR;
                    case TRACKING -> TRACKING_ITEMS;
                    case WITHERING -> WITHERING_ITEMS;
                    case RESPAWN -> ItemTypeTagKeys.ENCHANTABLE_DURABILITY;
                    case PHANTOM -> ItemTypeTagKeys.ENCHANTABLE_HEAD_ARMOR;
                    case INVISIBLE -> ItemTypeTagKeys.ENCHANTABLE_ARMOR;
                    case LIFESTEAL -> WITHERING_ITEMS;
                    case REPLANT -> ItemTypeTagKeys.HOES;
                    case SPAWNER_TOUCH -> ItemTypeTagKeys.PICKAXES;
                };
                ev.registry().register(EnchantmentKeys.create(ce.key), b -> b
                        // max-level-1 enchantments get no numeral from the client, so it is baked into the name
                        .description(Component.text(ce.maxLevel == 1 ? ce.display + " I" : ce.display))
                        .supportedItems(ev.getOrCreateTag(items))
                        .anvilCost(ce.anvilCost)
                        .maxLevel(ce.maxLevel)
                        .weight(1)
                        .minimumCost(EnchantmentCost.of(1, 1))
                        .maximumCost(EnchantmentCost.of(1, 1))
                        .activeSlots(EquipmentSlotGroup.ANY));
            }
        }));
    }
}
