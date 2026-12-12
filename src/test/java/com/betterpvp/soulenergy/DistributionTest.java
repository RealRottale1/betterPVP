package com.betterpvp.soulenergy;

import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class DistributionTest {
    final UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID();

    long amt(Distribution.Result r, UUID u) {
        return r.payouts().stream().filter(p -> p.id().equals(u)).mapToLong(Distribution.Payout::amount).sum();
    }

    @Test void quarterAndThreeQuarters() {
        var r = Distribution.split(4, List.of(a, c), Map.of(a, 5.0, c, 15.0), Map.of(a, 1L, c, 2L), 10);
        assertEquals(1, amt(r, a));
        assertEquals(3, amt(r, c));
    }

    @Test void evenSplitTieGoesToMostRecent() {
        var r = Distribution.split(5, List.of(a, b), Map.of(a, 10.0, b, 10.0), Map.of(a, 100L, b, 200L), 10);
        assertEquals(3, amt(r, b));
        assertEquals(2, amt(r, a));
    }

    @Test void underTenPercentGetsNothing() {
        var r = Distribution.split(10, List.of(a, b), Map.of(a, 19.0, b, 1.0), Map.of(), 10);
        assertEquals(10, amt(r, a));
        assertEquals(0, amt(r, b));
        assertEquals(Set.of(b), r.tooLow());
    }

    @Test void everyoneUnderMinimumKeepsTopDamager() {
        var r = Distribution.split(7, List.of(a, b), Map.of(a, 1.0, b, 2.0), Map.of(), 90);
        assertEquals(7, amt(r, b));
        assertEquals(Set.of(a), r.tooLow());
    }

    @Test void emptyLedgerSplitsEqually() {
        var r = Distribution.split(7, List.of(a, b, c), Map.of(), Map.of(), 10);
        assertEquals(7, r.payouts().stream().mapToLong(Distribution.Payout::amount).sum());
        r.payouts().forEach(p -> assertTrue(p.amount() == 2 || p.amount() == 3));
    }

    @Test void noRecipientsDestroysPot() {
        assertTrue(Distribution.split(9, List.of(), Map.of(), Map.of(), 10).payouts().isEmpty());
    }

    @Test void totalAlwaysEqualsPot() {
        Random rnd = new Random(1);
        for (int i = 0; i < 2000; i++) {
            long pot = rnd.nextInt(50);
            Map<UUID, Double> dmg = new HashMap<>();
            List<UUID> e = new ArrayList<>();
            for (int k = 0; k < 1 + rnd.nextInt(5); k++) { UUID u = UUID.randomUUID(); e.add(u); dmg.put(u, rnd.nextDouble() * 20); }
            var r = Distribution.split(pot, e, dmg, Map.of(), 10);
            assertEquals(pot, r.payouts().stream().mapToLong(Distribution.Payout::amount).sum());
        }
    }

    @Test void bountyAccounting() {
        PlayerData d = new PlayerData(UUID.randomUUID());
        d.gain(15); d.giveAway(5); d.spend(4);
        assertEquals(6, d.balance);
        assertEquals(10, d.bounty);
        d.set(2);
        assertEquals(6, d.bounty);
        d.set(0); d.set(20);
        assertEquals(20, d.balance);
        assertTrue(d.bounty >= d.balance);
    }

    @Test void respawnDurabilityMatchesSpec() {
        assertEquals(250 - 17, Enchants.respawnDamage(250, 150, 3)); // remaining 100 -> 17
        assertEquals(-1, Enchants.respawnDamage(250, 167, 3));       // remaining 83 -> breaks
        assertEquals(-1, Enchants.respawnDamage(2, 1, 3));           // loss is at least 1
    }

    @Test void sellBundlesRespectSharedRenewableCap() {
        assertEquals(3, Sell.bundles(400, 128, 1, false, 0));  // non-renewable ignores the cap
        assertEquals(2, Sell.bundles(400, 128, 1, true, 2));   // 3 bundles carried, only 2 left today
        assertEquals(0, Sell.bundles(400, 128, 1, true, 0));   // cap used up by other crops
        assertEquals(0, Sell.bundles(100, 128, 1, true, 5));   // not a full bundle
        assertEquals(1, Sell.bundles(2, 1, 2, true, 3));       // reward 2 with 3 left: one bundle fits
    }

    @Test void newPlayerProtectionWindow() {
        assertTrue(Combat.protectedFor(0, false, 5));
        assertTrue(Combat.protectedFor(5 * 1200 - 1, false, 5));
        assertFalse(Combat.protectedFor(5 * 1200, false, 5));  // five minutes of play used up
        assertFalse(Combat.protectedFor(100, true, 5));        // attacked someone first
    }

    @Test void everyShopItemHasAPrice() { // a missing price reads as 0, i.e. free
        var config = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(new java.io.File("src/main/resources/config.yml"));
        for (var m : Spawners.MOBS) assertTrue(config.getLong("prices.mobs." + m.id()) > 0, m.id());
        for (var ce : CustomEnchant.values()) assertTrue(config.getLong("prices.books." + ce.id) > 0, ce.id);
    }

    @Test void verityReadsFirstCandidateText() {
        String body = "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"  Mine deeper.  \"}]}}]}";
        assertEquals("Mine deeper.", Verity.extract(body));
    }
}
