# KothOrigins

Origins / superpowers for SMP and KOTH servers. Paper 1.21, Java 21. Java and Bedrock (Geyser + Floodgate) players can both use every power.

## What it does

- **Pick an origin** from a chest menu on first join (`/origin` opens it again). Geyser shows chest menus to Bedrock players as-is.
- **Passive effects** stay on while you have the origin (re-applied every 2 seconds, so milk or `/effect clear` can't remove them).
- **Two active abilities per origin**, each with its own cooldown, shown on the action bar.
  - Java: **F** = ability 1, **Shift+F** = ability 2.
  - Bedrock / mobile: a **power item** (right-click / sneak + right-click) or `/ability 1` and `/ability 2`. Floodgate is detected automatically, with no hard dependency.
- **Everything in config.yml**: origins, names, icons, passives, ability types, cooldowns, damage, radius, sounds, particles and messages. `/origin reload` applies changes without a restart.
- Picks are saved on the player (PersistentDataContainer), so no database or files are needed.

## Origins in the demo config

| Origin | Passive | Ability 1 | Ability 2 |
|---|---|---|---|
| Blaze | Fire resistance | Fireball | Flame Dash |
| Phantom | Night vision | Blink (teleport where you look) | Smoke Veil (invisible + blinds nearby) |
| Titan | Resistance, slowness | Ground Slam (AoE damage + knockback) | Second Wind (heal + absorption) |
| Frost | Speed | Frost Nova (slows nearby) | Ice Leap |

Ability types you can mix in config: `PROJECTILE`, `DASH`, `LEAP`, `BLINK`, `SHOCKWAVE`, `EFFECTS`.

## Commands and permissions

| Command | Permission | |
|---|---|---|
| `/origin` | `kothorigins.use` | Open the menu |
| `/origin info [player]` | `kothorigins.use` | Show an origin and its powers |
| `/ability <1\|2>` | `kothorigins.use` | Use a power |
| `/origin set <player> <origin>` | `kothorigins.admin` | Set someone's origin |
| `/origin reset <player>` | `kothorigins.admin` | Clear it and reopen the menu |
| `/origin reload` | `kothorigins.admin` | Reload config |
| - | `kothorigins.change` | Change origin after the first pick (cooldown in config) |

## Build

`mvn package` → `target/KothOrigins-1.0.0.jar`. GitHub Actions builds it on every push (see the Actions tab).
