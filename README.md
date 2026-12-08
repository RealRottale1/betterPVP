# SoulEnergy (betterPVP)

Paper 26.3 plugin: Soul Energy economy, pairwise combat tagging, combat-log punishment, clans, a shop with
permanent power-ups, and four custom enchantments (Slick, Tracking, Withering, Respawn). Vanilla clients, no resource pack.

## Build

Needs JDK 25.

```sh
./gradlew build          # runs unit tests, produces build/libs/SoulEnergy-1.0.0.jar
```

## Install

Drop `SoulEnergy-1.0.0.jar` in `plugins/`, start the server once, then edit `plugins/SoulEnergy/config.yml`
(prices, timers, distances, loot chances, all messages) and restart. Use a full restart, never `/reload`:
the enchantments are registered at server bootstrap.

Data lives in `plugins/SoulEnergy/players.yml` and `clans.yml`.

## Commands

| Command | Who |
|---|---|
| `/tokens`, `/give_tokens <player> <amount>`, `/shop [books\|powerups]` | everyone |
| `/set_tokens <player> <amount>` | `tokens.admin` (ops by default) |
| `/make_clan`, `/request_clan`, `/clan_accept`, `/clan_reject`, `/make_cochief`, `/exile`, `/leave_clan`, `/transfer_chief`, `/disband_clan`, `/clan_info` | everyone |

## Source map

| File | Spec section |
|---|---|
| `SoulEnergyBootstrap`, `CustomEnchant` | 8.3 enchantment registration |
| `Tokens` | 3.2–3.4 starter tokens, token item, loot |
| `Combat` | 4, 5 combat pairs, ledger, death pot, combat logging |
| `Distribution` | 5.3 split algorithm (unit tested) |
| `Clans`, `Clan` | 6 |
| `Commands` | 7 |
| `Shop`, `Powerups`, `Powerup` | 8.1, 8.2 |
| `Enchants` | 8.4 |
| `Store`, `PlayerData` | 2 persistence |
