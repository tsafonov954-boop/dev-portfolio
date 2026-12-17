# HomesPlus — named homes for Paper/Spigot 1.21

Lightweight homes plugin: no database, no dependencies.

| Command | What it does |
|---|---|
| `/sethome [name]` | Save a home where you stand |
| `/home [name]` | Teleport after a warmup (cancelled if you move or take damage) |
| `/delhome <name>` | Delete a home |
| `/homes` | List your homes and your limit |

**Ranks and limits:** `homesplus.limit.<n>` gives n homes (highest wins), `homesplus.limit.unlimited` removes the limit. Works with LuckPerms.
**Bypass:** `homesplus.bypass.warmup`, `homesplus.bypass.cooldown`.
**Config:** default limit, warmup, cooldown and every message (with `&` colours) in `config.yml`.
**Storage:** one small YAML file per player in `plugins/HomesPlus/homes/`, loaded on demand and unloaded on quit.

**Build:** `mvn package` (Java 21), or push to GitHub and download the jar from the Actions tab.

Need a custom plugin for your server? Open an issue or message me.
