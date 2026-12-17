# GensPlus — Gens gamemode core for Paper 1.21

A ready base for a Gens / Skyblock-style server: players place generators, generators drop items, players sell the drops and spend the money on upgrades.

## Features
- **Generators as items.** `/gens give <player> <tier>` hands out a generator block. Place it and it starts dropping its item on top of itself.
- **Tiers in config.** Any number of tiers: block look, drop item, drop speed, sell price, upgrade cost. Ships with Coal → Iron → Gold → Diamond → Emerald.
- **Upgrades.** Shift + right click your own generator to pay and move it to the next tier. The block changes to the new look.
- **Sell.** `/sell` sells every generator drop in your inventory. Normal items with the same material are never sold, drops are tagged.
- **Built-in balance.** `/balance` (`/bal`), saved per player. Admins add money with `/gens money <player> <amount>`.
- **Limits per rank.** `default-limit` in config, raise it with `gens.limit.<number>` (works with LuckPerms), `gens.limit.unlimited` for staff.
- **Protection.** Only the owner (or an admin) can break or upgrade a generator. Breaking it gives the generator item back. Explosions and pistons can't move or destroy generators.
- **Performance.** One timer for all generators, drops only in loaded chunks and (optionally) only while the owner is online.
- All messages in `config.yml` with `&` colors. `/gens reload` applies changes.

## Commands
| Command | Who | What |
|---|---|---|
| `/gens list` | everyone | Tiers, prices and your generator count |
| `/sell` | everyone | Sell all generator drops |
| `/balance`, `/bal` | everyone | Your money |
| `/gens give <player> <tier> [amount]` | `gens.admin` | Give generator items |
| `/gens money <player> <amount>` | `gens.admin` | Add (or remove, with a negative number) money |
| `/gens reload` | `gens.admin` | Reload config.yml |

## Build
Java 21 and Maven: `mvn package`, the jar is in `target/`. GitHub Actions builds it on every push (Actions → Build GensPlus → Artifacts).

## Easy to extend
Typical next steps for a real server: Vault economy instead of the built-in balance, a GUI shop for generators, sell multipliers per rank, auto-sell chests, events like 2x drops for an hour.
