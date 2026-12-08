package com.betterpvp.soulenergy;

import java.util.*;

/** Section 5.3: pot split by ledger share with largest-remainder rounding. Pure, so it is unit-tested. */
public final class Distribution {
    /** share = this player's fraction of the eligible ledger damage before the low-share filter (used in messages). */
    public record Payout(UUID id, long amount, double share) { }
    public record Result(List<Payout> payouts, Set<UUID> tooLow) { }

    private Distribution() { }

    /**
     * @param eligible  opponents with an active pair at death (online)
     * @param damage    victim's ledger: attacker -> health removed
     * @param lastHit   victim's ledger: attacker -> last damage time (tie-break, most recent wins)
     */
    public static Result split(long pot, Collection<UUID> eligible, Map<UUID, Double> damage, Map<UUID, Long> lastHit, double minSharePercent) {
        List<UUID> elig = new ArrayList<>(new LinkedHashSet<>(eligible));
        if (elig.isEmpty()) return new Result(List.of(), Set.of());
        Comparator<UUID> recent = Comparator.comparingLong((UUID u) -> lastHit.getOrDefault(u, 0L)).reversed();
        double total = elig.stream().mapToDouble(u -> damage.getOrDefault(u, 0.0)).sum();
        Map<UUID, Double> share = new LinkedHashMap<>();
        Set<UUID> tooLow = new LinkedHashSet<>();
        List<UUID> kept;
        if (total <= 0) { // e.g. a combat-logger who never took damage: split equally
            elig.forEach(u -> share.put(u, 1.0 / elig.size()));
            kept = elig;
        } else {
            elig.forEach(u -> share.put(u, damage.getOrDefault(u, 0.0) / total));
            kept = new ArrayList<>(elig.stream().filter(u -> share.get(u) * 100 >= minSharePercent).toList());
            if (kept.isEmpty()) kept.add(elig.stream().max(Comparator.comparingDouble((UUID u) -> share.get(u)).thenComparing(recent.reversed())).orElseThrow());
            elig.stream().filter(u -> !kept.contains(u)).forEach(tooLow::add);
        }
        double keptTotal = kept.stream().mapToDouble(share::get).sum();
        Map<UUID, Long> amount = new LinkedHashMap<>();
        Map<UUID, Double> frac = new HashMap<>();
        long given = 0;
        for (UUID u : kept) {
            double exact = pot * share.get(u) / keptTotal;
            long base = (long) Math.floor(exact + 1e-9);
            amount.put(u, base);
            frac.put(u, exact - base);
            given += base;
        }
        List<UUID> order = new ArrayList<>(kept);
        order.sort(Comparator.comparingDouble((UUID u) -> frac.get(u)).reversed().thenComparing(recent));
        for (int i = 0; given < pot; i++, given++) amount.merge(order.get(i % order.size()), 1L, Long::sum);
        List<Payout> out = new ArrayList<>();
        amount.forEach((u, n) -> out.add(new Payout(u, n, share.get(u))));
        out.sort(Comparator.comparingLong(Payout::amount).reversed());
        return new Result(out, tooLow);
    }
}
