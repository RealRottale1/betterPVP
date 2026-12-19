# SoulEnergy (betterPVP)

A Paper 26.3 plugin that gives survival PvP real stakes. Players earn **Soul Energy**, spend it on permanent
power-ups and custom enchantments, and put it on the line every time they fight.

Works with vanilla clients. No mods or resource pack needed.

- [The core loop](#the-core-loop)
- [Combat](#combat)
- [Shop and selling](#shop-and-selling)
- [Custom enchantments](#custom-enchantments)
- [Clans](#clans)
- [PvP balance rules](#pvp-balance-rules)
- [Quality of life](#quality-of-life)
- [Commands](#commands)
- [Build and install](#build-and-install)
- [How it works inside](#how-it-works-inside)

## The core loop

```mermaid
flowchart LR
    A[Loot chests] --> E((Soul Energy))
    B[Sell items] --> E
    C[Kill players] --> E
    E --> S[Shop: power-ups and books]
    S --> F[Fight]
    F --> C
    F -->|die in combat| L[Lose Soul Energy and power-ups]
```

**Getting it**

- 3 on your first join.
- Naturally generated loot chests (including minecart chests and trial vaults) have about a 1 in 15 chance,
  or 1 in 10 in ancient cities, end cities and strongholds. It is credited as soon as you pick it up.
- Selling items (see [below](#shop-and-selling)).
- Your share of a defeated opponent's bounty, or a gift from another player.

**Balance and bounty** are tracked separately:

| | What it is | Spending | Gifting |
|---|---|---|---|
| Balance | What you can spend | goes down | goes down |
| Bounty | What your killers receive | **unchanged** | goes down |

Buying upgrades does not make you a less valuable target. Die in combat and your balance, bounty and
power-ups are all wiped.

A bar at the top of the screen shows your balance, and turns into a red countdown while you are in combat.

## Combat

Combat is tracked **per pair of players**, so you can be in several fights at once.

**Starting and ending**

- Any damage from another player starts it: melee, projectiles, pets, potions, and lava or fire they placed.
  A single bare-fist hit doesn't; a second within 10s does.
- A new fight is a **20s skirmish**. Once 4 damage (2 hearts) has been dealt between the two, it becomes a
  **5-minute chase**. Each hit restarts the timer.
- It also ends if you get more than 100 blocks apart (75 if either is sneaking, 40 if either is invisible),
  change worlds, or become clanmates.
- No elytra flight while in combat.

**Death payout**

When you die in combat, your whole bounty is split among your active, online opponents in proportion to the
damage each one dealt. Anyone under 10% gets nothing, and their part goes to the others.

> Example: your bounty is 10. Alex dealt 60% of the damage, Sam 35%, Kit 5%.
> Kit is below the cut, so Alex receives 6 and Sam 4.

**Combat logging**

Disconnect mid-fight and you have 60s to return. Otherwise your items and XP drop where you left, your bounty
is paid out to your opponents, and you rejoin as if you had died. Server shutdowns and staff kicks are exempt.

## Shop and selling

`/shop` opens an in-game menu with a confirmation step on every purchase and sale. Buying is blocked during
combat.

**Power-ups** last until you die in combat.

| Power-up | Price | Power-up | Price |
|---|---|---|---|
| Increased reach (+2.5 blocks) | 3 | Strength I | 5 |
| Jump Boost I | 3 | Conduit Power | 6 |
| Speed I | 3 | Vitality (+2 hearts) | 8 |
| Haste I | 3 | Regeneration I | 12 |
| Resistance I | 5 | | |

**Selling** (`/sell`) trades item bundles for Soul Energy.

- Renewables (wheat, carrots, potatoes, sugar cane, melons and other crops): 128 or 192 items for 1,
  capped at 5 per player per day.
- Rare items, uncapped: 10 diamonds, 4 ancient debris or 8 echo shards for 1; netherite ingot, upgrade
  template or heart of the sea 1; elytra or enchanted golden apple 2; nether star 8.

## Custom enchantments

These are real enchantments, so the vanilla anvil applies them. Books come from the shop or from loot chests
(about 1 in 40). They never appear in the enchanting table or villager trades.

| Enchantment | Goes on | Effect | Price |
|---|---|---|---|
| Replant I | Hoes | Harvested crops replant themselves | 1 |
| Slick I | Boots | Breaks cobwebs you touch | 2 |
| Tracking I | Weapons, bows, tridents | Hits make the target glow for 10s | 2 |
| Invisible I | Armor | The piece is not drawn while worn | 2 |
| Withering I–II | Melee weapons | Wither for 3s per level | 3 |
| Phantom I | Helmets | Phantoms ignore you | 3 |
| Lifesteal I–II | Melee weapons | Heal 10% of damage dealt per level | 5 |
| Respawn I | Anything with durability | Kept on death, loses 1/3 durability | 5 |

## Clans

Clanmates can't put each other in combat. A clan has one chief, any number of co-chiefs, and members.

- **Chief and co-chiefs:** invite players, accept or reject join requests.
- **Chief only:** promote co-chiefs, exile, transfer leadership, disband.

Invites and requests arrive as clickable chat buttons. Membership can't be changed to escape a fight.

## PvP balance rules

- Lunge is capped at II, with a 10s cooldown shared by all spears.
- Punch and Thorns are unobtainable. Items that already have them keep them, with Punch's push cut by a third and Thorns damage halved.
- Density is capped at III. Older maces are lowered when swung.
- Knockback and Sharpness are mutually exclusive.
- New players are protected from other players for their first 5 minutes of play, until they attack someone.

## Quality of life

- **Tree felling:** sneak and break a log with an axe to fell connected logs of that wood (up to 128).
- **Vein mining:** break an ore with a suitable pickaxe to mine the whole vein (up to 64).
- Both use normal durability and enchantments, and stop before your tool breaks.
- **Hoppers:** dropped items slide across hoppers as if they were full blocks, so water streams don't get stuck on them.
- **Anvils:** no "Too Expensive!" limit. Any combine works if you have the levels.
- **Warping:** `/warp <player>` asks to teleport to them. They have 30s to accept. Not usable in combat.

## Commands

| Command | Does |
|---|---|
| `/soul_energy` | Show your balance and bounty |
| `/give_soul_energy <player> <amount>` | Gift Soul Energy |
| `/shop [books\|powerups]` | Open the shop |
| `/sell` | Open the sell menu |
| `/warp <player>`, `/warp accept\|deny [player]` | Request or answer a teleport |
| `/clan create\|join\|invite\|decline\|accept\|reject\|cochief\|exile\|transfer\|leave\|disband\|members\|list` | Clan actions (`/clan` shows help) |
| `/set_soul_energy <player> <amount>` | Admin only (`soulenergy.admin`, ops by default) |

Commands with underscores also work without them (`/givesoulenergy`).

## Build and install

Needs JDK 25.

```sh
./gradlew build   # runs unit tests, produces build/libs/SoulEnergy-1.16.6.jar
```

1. Drop the jar in `plugins/` and start the server once.
2. Edit `plugins/SoulEnergy/config.yml`: prices, timers, distances, loot chances, sell rates and all messages.
3. Restart. Use a full restart, never `/reload`, because enchantments are registered at server bootstrap.

All numbers in this README are the defaults.

## How it works inside

- **Startup:** `SoulEnergyBootstrap` registers the custom enchantments and edits vanilla ones before the
  server loads. `SoulEnergy` then wires up the listeners and commands.
- **Ticking:** once a second the plugin expires combat pairs, re-applies power-ups and updates the top bar.
  Slick runs every tick.
- **Storage:** player and clan data are saved to `players.yml` and `clans.yml` in the plugin folder, sized for
  a small server (about 20 players). Combat state is kept in memory and resets on restart.

All source is in `src/main/java/com/betterpvp/soulenergy/`:

| File | Responsibility |
|---|---|
| `SoulEnergy` | Plugin entry point, timers, top bar, messages |
| `SoulEnergyBootstrap`, `CustomEnchant` | Enchantment registration |
| `Combat` | Combat pairs, damage ledger, death payout, combat logging |
| `Distribution` | Payout split (unit tested) |
| `SoulItem` | Starting grant, the Soul Energy item, chest loot |
| `Shop`, `Sell` | Menus |
| `Powerups`, `Powerup` | Power-up effects |
| `Enchants` | Enchantment behavior |
| `Epvp` | PvP balance rules |
| `Clans`, `Clan`, `ClanCommand` | Clans |
| `Commands`, `Warp` | Commands and teleport requests |
| `Gathering` | Tree felling and vein mining |
| `Store`, `PlayerData` | Persistence |
