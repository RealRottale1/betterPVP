# Graph Report - betterPVP  (2026-12-08)

## Corpus Check
- Corpus is ~14,384 words - fits in a single context window. You may not need a graph.

## Summary
- 670 nodes · 1481 edges · 18 communities (13 shown, 5 thin omitted)
- Extraction: 90% EXTRACTED · 10% INFERRED · 0% AMBIGUOUS · INFERRED: 142 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Community Hubs (Navigation)
- Config Messages
- Combat Events
- Shop and Java Utilities
- Commands and Paper API
- Clans
- Powerups and Enchant Effects
- Bootstrap and Registry
- Powerup Definitions
- Config Settings
- Sell Config (Renewable)
- Sell Config (Non-renewable)
- Distribution and Tests
- Shop Menu
- Custom Enchant List
- Plugin Descriptor

## God Nodes (most connected - your core abstractions)
1. `messages` - 86 edges
2. `Combat` - 47 edges
3. `SoulEnergy` - 42 edges
4. `Clans` - 33 edges
5. `Sell` - 24 edges
6. `Shop` - 21 edges
7. `Enchants` - 20 edges
8. `SoulItem` - 18 edges
9. `CustomEnchant` - 15 edges
10. `Powerup` - 15 edges

## Surprising Connections (you probably didn't know these)
- `Clans` --references--> `SoulEnergy`  [EXTRACTED]
  src/main/java/com/betterpvp/soulenergy/Clans.java → src/main/java/com/betterpvp/soulenergy/SoulEnergy.java
- `Combat` --references--> `SoulEnergy`  [EXTRACTED]
  src/main/java/com/betterpvp/soulenergy/Combat.java → src/main/java/com/betterpvp/soulenergy/SoulEnergy.java
- `Entry` --references--> `CustomEnchant`  [EXTRACTED]
  src/main/java/com/betterpvp/soulenergy/Shop.java → src/main/java/com/betterpvp/soulenergy/CustomEnchant.java
- `Enchants` --references--> `SoulEnergy`  [EXTRACTED]
  src/main/java/com/betterpvp/soulenergy/Enchants.java → src/main/java/com/betterpvp/soulenergy/SoulEnergy.java
- `Epvp` --references--> `SoulEnergy`  [EXTRACTED]
  src/main/java/com/betterpvp/soulenergy/Epvp.java → src/main/java/com/betterpvp/soulenergy/SoulEnergy.java

## Import Cycles
- None detected.

## Communities (18 total, 5 thin omitted)

### Community 0 - "Config Messages"
Cohesion: 0.02
Nodes (86): messages, already-owned, bad-amount, balance, bought, cant-afford, cant-give-self, clan-accept-button (+78 more)

### Community 1 - "Combat Events"
Cohesion: 0.05
Nodes (3): Combat, Source, Enchants

### Community 3 - "Commands and Paper API"
Cohesion: 0.06
Nodes (6): ClanCommand, Cmd, Commands, SoulEnergy, Request, Warp

### Community 4 - "Clans"
Cohesion: 0.15
Nodes (8): Clan, Request, Role, CHIEF, COCHIEF, MEMBER, Clans, Store

### Community 6 - "Bootstrap and Registry"
Cohesion: 0.06
Nodes (10): CustomEnchant, INVISIBLE, LIFESTEAL, PHANTOM, REPLANT, RESPAWN, SLICK, TRACKING (+2 more)

### Community 7 - "Powerup Definitions"
Cohesion: 0.12
Nodes (18): Powerup, CONDUIT, HASTE, JUMP_BOOST, REACH, REGENERATION, RESISTANCE, SPEED (+10 more)

### Community 8 - "Config Settings"
Cohesion: 0.05
Nodes (40): clans, request-cooldown-seconds, request-expiry-hours, combat, chase-damage, crouch-distance, fist-window-seconds, glide-message-cooldown-seconds (+32 more)

### Community 9 - "Sell Config (Renewable)"
Cohesion: 0.06
Nodes (31): amount, reward, amount, reward, amount, reward, amount, reward (+23 more)

### Community 10 - "Sell Config (Non-renewable)"
Cohesion: 0.07
Nodes (30): amount, reward, amount, reward, amount, reward, amount, reward (+22 more)

### Community 11 - "Distribution and Tests"
Cohesion: 0.15
Nodes (5): Distribution, Payout, Result, PlayerData, DistributionTest

### Community 12 - "Shop Menu"
Cohesion: 0.19
Nodes (8): Entry, Kind, BOOKS, CONFIRM, HUB, POWERUPS, Menu, Shop

### Community 13 - "Custom Enchant List"
Cohesion: 0.10
Nodes (20): invisible, lifesteal, phantom, replant, respawn, slick, tracking, withering (+12 more)

### Community 14 - "Plugin Descriptor"
Cohesion: 0.18
Nodes (10): api-version, bootstrapper, description, main, name, permissions, soulenergy.admin, default (+2 more)

## Knowledge Gaps
- **28 isolated node(s):** `CHIEF`, `COCHIEF`, `MEMBER`, `SLICK`, `TRACKING` (+23 more)
  These have ≤1 connection - possible missing edges. (Counts symbols only; 270 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **5 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `SoulEnergy` connect `Commands and Paper API` to `Combat Events`, `Shop and Java Utilities`, `Clans`, `Powerups and Enchant Effects`, `Powerup Definitions`, `Shop Menu`?**
  _High betweenness centrality (0.072) - this node is a cross-community bridge._
- **What connects `CHIEF`, `COCHIEF`, `MEMBER` to the rest of the system?**
  _28 weakly-connected nodes found - possible missing edges._
- **Should `Config Messages` be split into smaller, more focused modules?**
  _Cohesion score 0.023255813953488372 - nodes in this community are weakly interconnected._
- **Why does `messages` connect `Config Messages` to `Config Settings`?**
  _High betweenness centrality (0.062) - this node is a cross-community bridge._
- **Should `Combat Events` be split into smaller, more focused modules?**
  _Cohesion score 0.053482221569203646 - nodes in this community are weakly interconnected._
- **Why does `Combat` connect `Combat Events` to `Commands and Paper API`, `Powerups and Enchant Effects`?**
  _High betweenness centrality (0.045) - this node is a cross-community bridge._
- **Should `Shop and Java Utilities` be split into smaller, more focused modules?**
  _Cohesion score 0.05432692307692308 - nodes in this community are weakly interconnected._