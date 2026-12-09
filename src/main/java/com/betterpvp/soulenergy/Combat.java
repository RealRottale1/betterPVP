package com.betterpvp.soulenergy;

import com.destroystokyo.paper.event.player.PlayerElytraBoostEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.damage.DamageSource;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.entity.*;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.player.*;
import org.bukkit.event.player.PlayerQuitEvent.QuitReason;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.stream.Collectors;

/** Sections 4 and 5: pairwise combat tags, damage ledger, combat logging and the death pot. Memory only. */
public final class Combat implements Listener {
    private record Source(UUID attacker, long until) { }

    private final SoulEnergy pl;
    private final Map<UUID, Map<UUID, Long>> pairs = new HashMap<>();        // symmetric: a -> b -> last hit millis
    private final Map<UUID, Map<UUID, Double>> ledger = new HashMap<>();     // victim -> attacker -> health removed
    private final Map<UUID, Map<UUID, Long>> lastDamage = new HashMap<>();   // victim -> attacker -> millis
    private final Map<UUID, Map<UUID, Double>> pairDamage = new HashMap<>(); // symmetric: damage dealt either way in a pair
    private final Map<String, Long> fistHits = new HashMap<>();              // "attacker>victim" -> first fist hit
    private final Map<UUID, Source> dotSource = new HashMap<>();             // who caused a victim's poison/wither/fire
    private final Map<Location, Source> hazards = new HashMap<>();           // lava/fire placed by a player
    private final Map<UUID, BukkitTask> grace = new HashMap<>();             // combat-loggers waiting to be punished
    private final Map<UUID, Long> glideMsg = new HashMap<>();

    Combat(SoulEnergy pl) { this.pl = pl; }

    public boolean inCombat(UUID id) {
        Map<UUID, Long> m = pairs.get(id);
        return m != null && !m.isEmpty();
    }

    /** A pair starts as a short skirmish and becomes a chase once enough damage has been dealt between the two. */
    private boolean chase(UUID a, UUID b) {
        return pairDamage.getOrDefault(a, Map.of()).getOrDefault(b, 0.0) >= pl.dbl("combat.chase-damage");
    }

    private long timeoutMs(UUID a, UUID b) {
        return ms(chase(a, b) ? "combat.timeout-seconds" : "combat.initial-timeout-seconds");
    }

    /** {ms left, that pair's full timeout} for the pair that will keep this player in combat longest. */
    long[] timer(UUID id) {
        long now = System.currentTimeMillis(), left = 0, total = 1;
        for (var o : pairs.getOrDefault(id, Map.of()).entrySet()) {
            long t = timeoutMs(id, o.getKey()), l = o.getValue() + t - now;
            if (l > left) { left = l; total = t; }
        }
        return new long[]{Math.max(0, left), total};
    }

    private String duration(String path) {
        long t = pl.num(path);
        return t % 60 == 0 ? t / 60 + " minute" + (t == 60 ? "" : "s") : t + " seconds";
    }

    Set<UUID> opponents(UUID id) { return pairs.getOrDefault(id, Map.of()).keySet(); }

    private boolean paired(UUID a, UUID b) { return pairs.getOrDefault(a, Map.of()).containsKey(b); }

    private static boolean ignored(Player p) {
        return p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR;
    }

    private static boolean invisible(Player p) {
        return p.isInvisible() || p.hasPotionEffect(PotionEffectType.INVISIBILITY);
    }

    private long ms(String path) { return (long) (pl.dbl(path) * 1000); }

    // ---------------------------------------------------------------- attribution

    /** The player responsible for an entity: itself, a pet's owner, or a projectile's shooter. */
    private static Player resolve(Entity e) {
        if (e instanceof Player p) return p;
        if (e instanceof Tameable t && t.isTamed() && t.getOwnerUniqueId() != null) return Bukkit.getPlayer(t.getOwnerUniqueId());
        if (e instanceof Projectile pr && pr.getShooter() instanceof Entity s) return resolve(s);
        if (e instanceof AreaEffectCloud c && c.getSource() instanceof Entity s) return resolve(s);
        return null;
    }

    void markDot(UUID victim, UUID attacker, long ticks) {
        dotSource.put(victim, new Source(attacker, System.currentTimeMillis() + ticks * 50 + 1000));
    }

    // shortcut: credits the newest player-placed lava/fire within 8 blocks, since flowing lava/fire spread isn't traced block by block.
    private Source hazardNear(Location l) {
        Source best = null;
        for (var en : hazards.entrySet())
            if (en.getKey().getWorld() == l.getWorld() && en.getKey().distanceSquared(l) <= 64
                    && (best == null || en.getValue().until > best.until)) best = en.getValue();
        return best;
    }

    /** The player this damage should be credited to: a direct attacker, a shooter or pet owner, or whoever lit the fire/poison. */
    private Player responsible(EntityDamageEvent e, Player v, long now) {
        DamageSource ds = e.getDamageSource();
        Player a = resolve(ds.getCausingEntity());
        if (a == null) a = resolve(ds.getDirectEntity());
        if (a == null) {
            Source s = switch (e.getCause()) {
                case FIRE_TICK, POISON, WITHER -> dotSource.get(v.getUniqueId());
                case LAVA, FIRE, CAMPFIRE -> hazardNear(v.getLocation());
                default -> null;
            };
            if (s != null && s.until >= now) a = Bukkit.getPlayer(s.attacker);
        }
        return a;
    }

    // ---------------------------------------------------------------- new player protection

    /** Protected while under the playtime limit, until the player attacks someone. Playtime is vanilla's own stat, so it persists. */
    static boolean protectedFor(long playTicks, boolean ended, long minutes) { return !ended && playTicks < minutes * 1200; }

    boolean newPlayerProtected(Player p) {
        return protectedFor(p.getStatistic(Statistic.PLAY_ONE_MINUTE), pl.store.get(p.getUniqueId()).protectionEnded, pl.num("newplayer.protection-minutes"));
    }

    /** Seconds of protection left (0 if none). */
    long protectionSecondsLeft(Player p) {
        return newPlayerProtected(p) ? pl.num("newplayer.protection-minutes") * 60 - p.getStatistic(Statistic.PLAY_ONE_MINUTE) / 20 : 0;
    }

    /** Runs before combat tagging: a protected player can't be hurt by players, and attacking someone ends your own protection. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onProtection(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player v) || e.getDamage() <= 0) return;
        Player a = responsible(e, v, System.currentTimeMillis());
        if (a == null || a == v || ignored(a) || ignored(v) || pl.store.clanmates(a.getUniqueId(), v.getUniqueId())) return;
        if (newPlayerProtected(a)) {
            pl.store.get(a.getUniqueId()).protectionEnded = true;
            pl.store.save();
            a.sendMessage(pl.msg("protection-lost"));
        }
        if (newPlayerProtected(v)) {
            e.setCancelled(true);
            a.sendActionBar(pl.msg("protected-target", "name", v.getName()));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player v)) return;
        long now = System.currentTimeMillis();
        DamageSource ds = e.getDamageSource();
        Player a = responsible(e, v, now);
        // zero base damage = snowballs/eggs/wind charges; shield-blocked hits still have base damage
        if (a == null || a == v || e.getDamage() <= 0) return;
        if (pl.store.clanmates(a.getUniqueId(), v.getUniqueId())) return;

        boolean melee = ds.getDirectEntity() == a && (e.getCause() == DamageCause.ENTITY_ATTACK || e.getCause() == DamageCause.ENTITY_SWEEP_ATTACK);
        if (melee && a.getInventory().getItemInMainHand().isEmpty() && !paired(a.getUniqueId(), v.getUniqueId())) {
            String k = a.getUniqueId() + ">" + v.getUniqueId();
            Long first = fistHits.get(k);
            if (first == null || now - first > ms("combat.fist-window-seconds")) {
                fistHits.put(k, now);
                return;
            }
            fistHits.remove(k);
        }
        hit(a, v, Math.max(0, Math.min(e.getFinalDamage(), v.getHealth())));
    }

    void hit(Player a, Player v, double dealt) {
        UUID ai = a.getUniqueId(), vi = v.getUniqueId();
        if (ai.equals(vi) || ignored(a) || ignored(v) || pl.store.clanmates(ai, vi)) return;
        long now = System.currentTimeMillis();
        boolean fresh = !paired(ai, vi);
        if (fresh) announceJoin(ai, vi);
        pairs.computeIfAbsent(ai, k -> new HashMap<>()).put(vi, now);
        pairs.computeIfAbsent(vi, k -> new HashMap<>()).put(ai, now);
        ledger.computeIfAbsent(vi, k -> new HashMap<>()).merge(ai, dealt, Double::sum);
        lastDamage.computeIfAbsent(vi, k -> new HashMap<>()).put(ai, now);
        boolean wasChase = chase(ai, vi);
        pairDamage.computeIfAbsent(ai, k -> new HashMap<>()).merge(vi, dealt, Double::sum);
        pairDamage.computeIfAbsent(vi, k -> new HashMap<>()).merge(ai, dealt, Double::sum);
        if (!wasChase && chase(ai, vi)) {
            var c = pl.msg("combat-chase", "timeout", duration("combat.timeout-seconds"));
            a.sendMessage(c);
            v.sendMessage(c);
        }
        if (fresh) {
            String timeout = duration("combat.initial-timeout-seconds");
            a.sendMessage(pl.msg("combat-start", "name", v.getName(), "timeout", timeout));
            v.sendMessage(pl.msg("combat-start", "name", a.getName(), "timeout", timeout));
            stopGlide(a);
            stopGlide(v);
        }
    }

    /** X just hit Y for the first time while Y is already fighting someone. */
    private void announceJoin(UUID x, UUID y) {
        Map<UUID, Double> yLedger = ledger.getOrDefault(y, Map.of());
        UUID z = opponents(y).stream().filter(o -> !o.equals(x))
                .max(Comparator.comparingDouble(o -> yLedger.getOrDefault(o, 0.0))).orElse(null);
        if (z == null) return;
        Component c = paired(x, z)
                ? pl.msg("combat-also", "x", pl.name(x), "y", pl.name(y))
                : pl.msg("combat-helping", "x", pl.name(x), "z", pl.name(z), "y", pl.name(y));
        for (UUID u : List.of(x, y, z)) pl.send(u, c);
    }

    // ---------------------------------------------------------------- pair lifetime

    void endPair(UUID a, UUID b) {
        unlink(a, b);
        unlink(b, a);
    }

    private void unlink(UUID a, UUID b) {
        Map<UUID, Double> pd = pairDamage.get(a);
        if (pd != null && pd.remove(b) != null && pd.isEmpty()) pairDamage.remove(a);
        Map<UUID, Long> m = pairs.get(a);
        if (m == null || m.remove(b) == null || !m.isEmpty()) return;
        pairs.remove(a);
        ledger.remove(a);
        lastDamage.remove(a);
        pl.send(a, pl.msg("combat-end"));
    }

    void endAll(UUID a) {
        for (UUID b : new ArrayList<>(opponents(a))) endPair(a, b);
    }

    /** Runs once per second. */
    void checkPairs() {
        long now = System.currentTimeMillis();
        List<UUID[]> ends = new ArrayList<>();
        for (var en : pairs.entrySet())
            for (var o : en.getValue().entrySet()) {
                UUID a = en.getKey(), b = o.getKey();
                if (a.compareTo(b) < 0 && (now - o.getValue() > timeoutMs(a, b) || shouldEnd(a, b))) ends.add(new UUID[]{a, b});
            }
        ends.forEach(p -> endPair(p[0], p[1]));
        long fist = ms("combat.fist-window-seconds");
        fistHits.values().removeIf(t -> now - t > fist);
        dotSource.values().removeIf(s -> s.until < now);
        hazards.values().removeIf(s -> s.until < now);
    }

    private boolean shouldEnd(UUID a, UUID b) {
        Player pa = Bukkit.getPlayer(a), pb = Bukkit.getPlayer(b);
        // an offline player inside the reconnect grace period keeps their pairs; only the timeout applies
        if (pa == null || pb == null) return (pa == null && !grace.containsKey(a)) || (pb == null && !grace.containsKey(b));
        if (ignored(pa) || ignored(pb) || pa.getWorld() != pb.getWorld() || pl.store.clanmates(a, b)) return true;
        double d = pa.getLocation().distance(pb.getLocation());
        return d > pl.dbl("combat.max-distance")
                || d > pl.dbl("combat.crouch-distance") && (pa.isSneaking() || pb.isSneaking())
                || d > pl.dbl("combat.invisible-distance") && (invisible(pa) || invisible(pb));
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent e) { endAll(e.getPlayer().getUniqueId()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGameMode(PlayerGameModeChangeEvent e) {
        if (e.getNewGameMode() == GameMode.CREATIVE || e.getNewGameMode() == GameMode.SPECTATOR) endAll(e.getPlayer().getUniqueId());
    }

    // ---------------------------------------------------------------- damage-over-time and hazard tracking

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCombust(EntityCombustByEntityEvent e) {
        Player a = resolve(e.getCombuster());
        if (e.getEntity() instanceof Player v && a != null) markDot(v.getUniqueId(), a.getUniqueId(), (long) (e.getDuration() * 20));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCombustByBlock(EntityCombustByBlockEvent e) {
        if (!(e.getEntity() instanceof Player v) || e.getCombuster() == null) return;
        Source s = hazardNear(e.getCombuster().getLocation());
        if (s != null) markDot(v.getUniqueId(), s.attacker, (long) (e.getDuration() * 20));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSplash(PotionSplashEvent e) {
        Player a = resolve(e.getPotion());
        if (a == null) return;
        long ticks = e.getPotion().getEffects().stream()
                .filter(f -> f.getType() == PotionEffectType.POISON || f.getType() == PotionEffectType.WITHER)
                .mapToLong(PotionEffect::getDuration).max().orElse(0);
        if (ticks > 0) for (LivingEntity le : e.getAffectedEntities())
            if (le instanceof Player v) markDot(v.getUniqueId(), a.getUniqueId(), ticks);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCloud(AreaEffectCloudApplyEvent e) {
        Player a = resolve(e.getEntity());
        if (a != null) for (LivingEntity le : e.getAffectedEntities())
            if (le instanceof Player v) markDot(v.getUniqueId(), a.getUniqueId(), pl.num("combat.hazard-memory-seconds") * 20);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent e) {
        if (e.getBucket() == Material.LAVA_BUCKET) hazard(e.getBlock().getLocation(), e.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent e) {
        if (e.getPlayer() != null) hazard(e.getBlock().getLocation(), e.getPlayer());
    }

    private void hazard(Location l, Player p) {
        hazards.put(l, new Source(p.getUniqueId(), System.currentTimeMillis() + ms("combat.hazard-memory-seconds")));
    }

    // ---------------------------------------------------------------- elytra restriction

    private void noFly(Player p) {
        long now = System.currentTimeMillis();
        if (now - glideMsg.getOrDefault(p.getUniqueId(), 0L) < ms("combat.glide-message-cooldown-seconds")) return;
        glideMsg.put(p.getUniqueId(), now);
        p.sendMessage(pl.msg("no-fly"));
    }

    private void stopGlide(Player p) {
        if (!p.isGliding()) return;
        p.setGliding(false);
        noFly(p);
    }

    @EventHandler(ignoreCancelled = true)
    public void onGlide(EntityToggleGlideEvent e) {
        if (e.isGliding() && e.getEntity() instanceof Player p && inCombat(p.getUniqueId())) {
            e.setCancelled(true);
            noFly(p);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBoost(PlayerElytraBoostEvent e) {
        if (inCombat(e.getPlayer().getUniqueId())) {
            e.setCancelled(true);
            noFly(e.getPlayer());
        }
    }

    // ---------------------------------------------------------------- death and combat logging

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        if (inCombat(id)) deathPayout(id, false);
        endAll(id);
        dotSource.remove(id);
    }

    /** Section 5.2-5.4. The victim loses their whole bounty; it is split among active opponents by ledger share. */
    private void deathPayout(UUID victim, boolean combatLog) {
        PlayerData d = pl.store.get(victim);
        long pot = d.bounty;
        Map<UUID, Double> led = ledger.getOrDefault(victim, Map.of());
        Map<UUID, Long> last = lastDamage.getOrDefault(victim, Map.of());
        List<UUID> eligible = opponents(victim).stream().filter(u -> Bukkit.getPlayer(u) != null).toList();
        var r = Distribution.split(pot, eligible, led, last, pl.dbl("combat.min-share-percent"));

        d.wipe();
        Player vp = Bukkit.getPlayer(victim);
        if (vp != null) pl.powerups.clear(vp);
        String vn = pl.name(victim);
        for (var p : r.payouts()) {
            pl.store.get(p.id()).gain(p.amount());
            pl.send(p.id(), pl.msg("received", "n", p.amount(), "pct", Math.round(p.share() * 100), "victim", vn));
        }
        for (UUID u : r.tooLow()) pl.send(u, pl.msg("too-low"));

        if (combatLog) Bukkit.broadcast(pl.msg("combat-log", "name", vn, "n", pot));
        else {
            UUID top = eligible.stream().max(Comparator.comparingDouble((UUID u) -> led.getOrDefault(u, 0.0))
                    .thenComparingLong(u -> last.getOrDefault(u, 0L))).orElse(null);
            Bukkit.broadcast(top == null ? pl.msg("kill-no-killer", "victim", vn, "pot", pot)
                    : pl.msg("kill", "killer", pl.name(top), "victim", vn, "pot", pot));
            pl.send(victim, pl.msg("lost", "pot", pot));
        }
        if (r.payouts().size() > 1) Bukkit.broadcast(pl.msg("kill-split", "split", r.payouts().stream()
                .map(p -> pl.name(p.id()) + " " + Math.round(p.share() * 100) + "% (+" + p.amount() + ")")
                .collect(Collectors.joining(", "))));
        pl.store.save();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        UUID id = p.getUniqueId();
        if (!inCombat(id)) return;
        if (Bukkit.isStopping() || e.getReason() == QuitReason.KICKED) { // server stop and staff kicks/bans are exempt
            endAll(id);
            return;
        }
        Location loc = p.getLocation();
        ItemStack[] items = p.getInventory().getContents();
        int xp = Math.min(p.getLevel() * 7, 100); // what a vanilla death drops
        long delay = Math.max(0, pl.num("reconnect-grace-seconds")) * 20;
        grace.put(id, Bukkit.getScheduler().runTaskLater(pl, () -> {
            grace.remove(id);
            if (Bukkit.getPlayer(id) == null && inCombat(id)) punish(id, loc, items, xp);
            else endAll(id);
        }, delay));
    }

    private void punish(UUID id, Location loc, ItemStack[] items, int xp) {
        World w = loc.getWorld();
        for (ItemStack it : items)
            if (it != null && !it.isEmpty() && CustomEnchant.RESPAWN.level(it) == 0) w.dropItemNaturally(loc, it);
        if (xp > 0) w.spawn(loc, ExperienceOrb.class, o -> o.setExperience(xp));
        pl.store.get(id).pendingLogoutDeath = true;
        deathPayout(id, true); // saves
        endAll(id);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        BukkitTask t = grace.remove(p.getUniqueId());
        if (t != null) t.cancel(); // back in time: still in combat, no punishment
        PlayerData d = pl.store.get(p.getUniqueId());
        if (d.pendingLogoutDeath) {
            d.pendingLogoutDeath = false;
            pl.store.save();
            Bukkit.getScheduler().runTask(pl, () -> logoutDeath(p));
        }
    }

    /** The combat-logger's items were already dropped; now make it look like they died. */
    private void logoutDeath(Player p) {
        if (!p.isOnline()) {
            pl.store.get(p.getUniqueId()).pendingLogoutDeath = true;
            pl.store.save();
            return;
        }
        PlayerInventory inv = p.getInventory();
        ItemStack[] c = inv.getContents();
        for (int i = 0; i < c.length; i++) if (c[i] != null) c[i] = Enchants.afterDeath(c[i], pl.num("enchantments.respawn-durability-divisor"));
        inv.setContents(c);
        p.setItemOnCursor(null);
        p.setLevel(0);
        p.setExp(0);
        p.setTotalExperience(0);
        p.setFireTicks(0);
        p.setFallDistance(0);
        p.getActivePotionEffects().forEach(f -> p.removePotionEffect(f.getType()));
        p.setHealth(p.getAttribute(Attribute.MAX_HEALTH).getValue());
        p.setFoodLevel(20);
        p.setSaturation(5);
        Location r = p.getRespawnLocation();
        p.teleport(r != null ? r : Bukkit.getWorlds().getFirst().getSpawnLocation());
        p.sendMessage(pl.msg("combat-log-return"));
    }
}
