package com.betterpvp.soulenergy;

import org.bukkit.inventory.ItemStack;

import java.util.HashSet;
import java.util.Set;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class PlayerData {
    public final UUID id;
    public String name = "";
    public long balance, bounty;
    public final Set<Powerup> powerups = new HashSet<>();
    public boolean starterGranted, pendingLogoutDeath;
    /** New player protection ends early once the player attacks another player. */
    public boolean protectionEnded;
    /** Renewable selling: the reset window soldToday belongs to, and Soul Energy earned from renewables in that window. */
    public long sellWindow, soldToday;
    /** Respawn-enchanted items waiting to be handed back after a death, by inventory slot. */
    public final Map<Integer, ItemStack> pendingRespawnItems = new HashMap<>();

    PlayerData(UUID id) { this.id = id; }

    // Section 3.1: the bounty tracks everything ever obtained (minus gifts given); spending leaves it alone.
    public void gain(long n) { balance += n; bounty += n; }
    public void spend(long n) { balance -= n; }
    public void giveAway(long n) { balance -= n; bounty -= n; }
    public void set(long value) { bounty = Math.max(bounty + (value - balance), value); balance = value; }
    public void wipe() { balance = 0; bounty = 0; powerups.clear(); }
}
