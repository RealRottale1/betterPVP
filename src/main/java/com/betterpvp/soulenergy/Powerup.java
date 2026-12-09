package com.betterpvp.soulenergy;

import org.bukkit.Material;
import org.bukkit.potion.PotionEffectType;

public enum Powerup {
    REACH("reach", "Increased Arm Reach", Material.SPYGLASS, null, "Longer block and entity reach."),
    JUMP_BOOST("jump_boost", "Jump Boost I", Material.RABBIT_FOOT, PotionEffectType.JUMP_BOOST, "Permanent Jump Boost I."),
    SPEED("speed", "Speed I", Material.SUGAR, PotionEffectType.SPEED, "Permanent Speed I."),
    RESISTANCE("resistance", "Resistance I", Material.IRON_CHESTPLATE, PotionEffectType.RESISTANCE, "Permanent Resistance I."),
    STRENGTH("strength", "Strength I", Material.BLAZE_POWDER, PotionEffectType.STRENGTH, "Permanent Strength I."),
    CONDUIT("conduit_power", "Conduit Power", Material.CONDUIT, PotionEffectType.CONDUIT_POWER, "Permanent Conduit Power."),
    REGENERATION("regeneration", "Regeneration I", Material.GHAST_TEAR, PotionEffectType.REGENERATION, "Permanent Regeneration I."),
    VITALITY("vitality", "Vitality", Material.GOLDEN_APPLE, null, "+2 hearts of max health."),
    HASTE("haste", "Haste I", Material.GOLDEN_PICKAXE, PotionEffectType.HASTE, "Permanent Haste I.");

    public final String id, display, description;
    public final Material icon;
    public final PotionEffectType effect;

    Powerup(String id, String display, Material icon, PotionEffectType effect, String description) {
        this.id = id;
        this.display = display;
        this.icon = icon;
        this.effect = effect;
        this.description = description;
    }
}
