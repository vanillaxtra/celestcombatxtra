![CelestCombat Xtra - anti combat log plugin for Minecraft](https://raw.githubusercontent.com/vanillaxtra/celestcombatxtra/main/assets/banner.png)

# CelestCombat Xtra

[![Modrinth](https://img.shields.io/modrinth/v/celestcombat-xtra?label=version&color=8A63D2)](https://modrinth.com/plugin/celestcombat-xtra)
[![Downloads](https://img.shields.io/modrinth/dt/celestcombat-xtra?color=1BD96A)](https://modrinth.com/plugin/celestcombat-xtra)
![Minecraft](https://img.shields.io/badge/Minecraft-1.21--26.4-blue)
![Folia](https://img.shields.io/badge/Folia-supported-brightgreen)
[![Discord](https://img.shields.io/badge/Discord-support-5865F2?logo=discord&logoColor=white)](https://discord.gg/qdmSv7usbJ)

**An anti combat log and combat tag plugin for Paper, Purpur and Folia.** Players who log out mid-fight die and drop their loot. Everyone else has to finish the fight: no `/home`, no portals, no horses, no hiding in spawn.

| Combat zones | Safe zone barrier |
|:---:|:---:|
| ![A player walks into an arena and stays in combat until leaving it](https://raw.githubusercontent.com/vanillaxtra/celestcombatxtra/main/assets/gifs/combat-zone.webp) | ![A player in combat runs for a safe zone and is stopped by a red glass wall](https://raw.githubusercontent.com/vanillaxtra/celestcombatxtra/main/assets/gifs/safe-zone.webp) |

![A player logs out during combat, is struck by lightning and drops all of their items](https://raw.githubusercontent.com/vanillaxtra/celestcombatxtra/main/assets/gifs/combat-log.webp)

## Why this one?

- **Closes the escape routes.** Logging out, commands, portals, mounts, elytra, pearls, safe zones and claims can all be blocked in combat.
- **Balances the fight too.** Limits and cooldowns for maces, tridents, spears, wind charges, crystals, harming arrows and any other item.
- **No required dependencies.** Drop in the jar and it works. WorldGuard, GriefPrevention, Lands, HuskSync and PlaceholderAPI are optional.
- **Every feature has its own switch.** Use it as a simple combat logger, or turn on the rest.
- **Updates keep your config.** New options are added to your file and your values stay.

## Features

### Combat tagging
Hitting or being hit starts a combat timer in the action bar, with an optional boss bar and nametag. End crystals, respawn anchors and TNT minecarts tag players as well. Staff kicks don't have to count as combat logging.

![An end crystal explosion puts both players in combat](https://raw.githubusercontent.com/vanillaxtra/celestcombatxtra/main/assets/gifs/explosion-tagging.webp)

![Combat nametag above a player](https://raw.githubusercontent.com/vanillaxtra/celestcombatxtra/f5cf7afe9d9ee40cfaafe0f16a88a5ace7105c9b/assets/configurablenametag.png)

### Combat zones
Mark an arena, a warzone or any WorldGuard region. Players are in combat from the moment they step in until they leave, even if nobody has hit them.

### No escaping through portals
Choose which worlds players can't travel to in combat, using a blacklist or a whitelist.

![A player in combat enters a nether portal and is not allowed through](https://raw.githubusercontent.com/vanillaxtra/celestcombatxtra/main/assets/gifs/portal-block.webp)

### No riding away
Horses, boats, minecarts, happy ghasts: block all mounts or only some. Players are thrown off when they get tagged.

![A player is thrown off a horse after being hit and cannot get back on](https://raw.githubusercontent.com/vanillaxtra/celestcombatxtra/main/assets/gifs/mount-block.webp)

### Kill shield (anti-cleaning)
Just won a fight on two hearts? For a few seconds after a kill, players who weren't part of that fight can't hurt you. The shield ends early if you attack someone new.

![An outsider attacks a player who just got a kill and deals no damage](https://raw.githubusercontent.com/vanillaxtra/celestcombatxtra/main/assets/gifs/kill-shield.webp)

### Safe zone and claim barriers
Players in combat see a glass wall at the edge of no-PvP regions and get pushed back. Works with **WorldGuard** regions, and with **GriefPrevention** and **Lands** claims.

### Item cooldowns
Set cooldowns for ender pearls, tridents, wind charges, maces, spears and any other item. They show in the action bar and as the normal hotbar sweep, even after rejoining.

![Spear lunge on a cooldown shown in the action bar and hotbar](https://raw.githubusercontent.com/vanillaxtra/celestcombatxtra/main/assets/gifs/spear-cooldown.webp)

![Several cooldowns in one action bar](https://raw.githubusercontent.com/vanillaxtra/celestcombatxtra/f5cf7afe9d9ee40cfaafe0f16a88a5ace7105c9b/assets/cooldowns.png)

### Item blocking and limits
- **Disabled items:** stop chosen items from being used in combat.
- **Item limiter:** cap how many of an item a player can carry, such as 3 totems. Set it from an in-game menu, share one limit between several items, and choose whether extras are dropped or deleted. Armor, offhand and bundles count too.
- **Enchant limiter:** lower or remove illegal enchants, such as Sharpness 255, however the item was obtained.
- **Regearing:** block ender chests, shulker boxes and bundles in combat.

![An item blocked during combat](https://raw.githubusercontent.com/vanillaxtra/celestcombatxtra/f5cf7afe9d9ee40cfaafe0f16a88a5ace7105c9b/assets/configurableblocking.png)
![An illegal enchant being corrected](https://raw.githubusercontent.com/vanillaxtra/celestcombatxtra/f5cf7afe9d9ee40cfaafe0f16a88a5ace7105c9b/assets/enchantsreverted.png)

### Elytra, harming arrows and explosives
- **Elytra:** no gliding or rocket boosting in combat. Repeat attempts unequip, temporarily break or drop the elytra.
- **Harming arrows:** block them for bows, crossbows or dispensers, or remove their damage.
- **Explosives:** control end crystals, respawn anchors, beds and TNT minecarts, including block and entity damage.

![Elytra blocked in combat](https://raw.githubusercontent.com/vanillaxtra/celestcombatxtra/f5cf7afe9d9ee40cfaafe0f16a88a5ace7105c9b/assets/elytra.png)
![Harming arrows blocked](https://raw.githubusercontent.com/vanillaxtra/celestcombatxtra/f5cf7afe9d9ee40cfaafe0f16a88a5ace7105c9b/assets/harmingarrows.png)
![End crystal placement blocked](https://raw.githubusercontent.com/vanillaxtra/celestcombatxtra/f5cf7afe9d9ee40cfaafe0f16a88a5ace7105c9b/assets/endcrystal.png)

### New player protection and kill rewards
Give new players a PvP-free start with a boss bar timer, and run any command when a player gets a kill, with cooldowns against farming.

![New player protection boss bar](https://raw.githubusercontent.com/vanillaxtra/celestcombatxtra/f5cf7afe9d9ee40cfaafe0f16a88a5ace7105c9b/assets/newplayerprotection.png)

## Installation

1. Put the jar in your server's `plugins` folder.
2. Restart the server.
3. Edit `plugins/CelestCombat-Xtra/config.yml`.
4. Run `/ccx reload`, then `/ccx validate` to check for mistakes.

**Requires** Paper, Purpur or Folia 1.21 to 26.4, and Java 21 or newer.

| Optional plugin | What it adds |
|---|---|
| WorldGuard | Safe zone barriers and region-based combat zones |
| GriefPrevention or Lands | Claim barriers in combat |
| HuskSync | Stops combat log item dupes between synced servers |
| PlaceholderAPI | Placeholders for scoreboards, tab and holograms |

## Commands

Main command: `/celestcombat-xtra`. Aliases: `/ccx`, `/combat`, `/celestcombat`.

| Command | Description |
|---|---|
| `/ccx help` | Show the command list |
| `/ccx reload` | Reload the config and messages |
| `/ccx validate` | Check the config for problems |
| `/ccx config` | Browse and edit the config in game |
| `/ccx itemLimit` | Open the item limit menu |
| `/ccx itemLimit set <amount> [item]` | Limit an item (uses the one you hold if you don't name it) |
| `/ccx itemLimit remove [item]` | Remove a limit |
| `/ccx itemLimit list/on/off` | Show limits, or switch the limiter on or off |
| `/ccx tag <player> [player2]` | Put players in combat |
| `/ccx removeTag player <player>` | Take a player out of combat |
| `/ccx removeTag world <world>` | Take everyone in a world out of combat |
| `/ccx removeTag all` | Take everyone out of combat |
| `/ccx killReward clear [player]` | Clear kill reward cooldowns |
| `/ccx newbieProtection give/remove/check <player>` | Manage new player protection |

<details>
<summary><b>Permissions</b></summary>

| Permission | Default | Description |
|---|---|---|
| `celestcombatxtra.command.use` | OP | Use the commands |
| `celestcombatxtra.command.config` | OP | Browse and edit the config in game |
| `celestcombatxtra.command.itemlimit` | OP | Set item limits |
| `celestcombatxtra.update.notify` | OP | Get update notifications |
| `celestcombatxtra.bypass.tag` | false | Never get combat tagged |
| `celestcombatxtra.bypass.poi` | OP | Ignore combat zones |
| `celestcombatxtra.bypass.dimension_change` | OP | Change worlds in combat |
| `celestcombatxtra.bypass.mounting` | OP | Ride mounts in combat |
| `celestcombatxtra.bypass.enchant_limit` | OP | Ignore enchant limits |
| `celestcombatxtra.bypass.item_limit` | OP | Ignore item limits |
| `celestcombatxtra.bypass.spear_control` | OP | Ignore spear rules |

Operators have most bypasses, so test without OP.

</details>

<details>
<summary><b>PlaceholderAPI placeholders</b></summary>

| Placeholder | Description |
|-------------|-------------|
| `%celestcombat_in_combat%` | `true` or `false` |
| `%celestcombat_time_left%` | Remaining combat seconds |
| `%celestcombat_opponent%` | Opponent name |
| `%celestcombat_opponent_display%` | Opponent display name |
| `%celestcombat_pearl_cooldown%` | Pearl cooldown seconds |
| `%celestcombat_trident_cooldown%` | Trident cooldown seconds |
| `%celestcombat_wind_cooldown%` | Wind charge cooldown seconds |
| `%celestcombat_pearl_ready%` | `true` or `false` |
| `%celestcombat_trident_ready%` | `true` or `false` |
| `%celestcombat_wind_ready%` | `true` or `false` |

</details>

<details>
<summary><b>Kill reward placeholders</b></summary>

Use these in `kill_rewards.commands`, for example `give %killer% diamond 1`.

| Placeholder | Description |
|-------------|-------------|
| `%killer%` | Killer’s name |
| `%victim%` | Victim’s name |
| `%killer_uuid%` | Killer’s UUID |
| `%victim_uuid%` | Victim’s UUID |
| `%killer_health%` | Killer’s health when reward runs |
| `%victim_health%` | Victim’s health (usually 0) |
| `%killer_max_health%` | Killer’s max health |
| `%victim_max_health%` | Victim’s max health |
| `%world%` | Victim’s world name |
| `%x%`, `%y%`, `%z%` | Victim’s block coordinates |

</details>

## Support

Questions, bugs or ideas? [Join the Discord](https://discord.gg/qdmSv7usbJ).

[![bStats: servers using CelestCombatXtra](https://bstats.org/signatures/bukkit/celestcombatxtra.svg)](https://bstats.org/plugin/bukkit/celestcombatxtra/30372)

The plugin sends anonymous usage statistics through [bStats](https://bstats.org/), which you can turn off in the bStats config.

## Credits and license

Based on [CelestCombat](https://modrinth.com/plugin/celestcombat). Licensed under CC BY-NC-SA 4.0, see [LICENSE](https://github.com/vanillaxtra/celestcombatxtra/blob/main/LICENSE).
