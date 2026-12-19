<p align="center">
  <img src=".github/icon.png" alt="RexInvRestore logo" width="128">
</p>

# RexInvRestore

Inventory backups with a staff restore menu. Every death, quit, world change and timer tick saves the player's inventory, armor, offhand, ender chest and XP. Staff browse the backups in a GUI, preview them slot by slot, and restore or hand out the items.

## Features

- Automatic backups on death, quit, join, world change, a timer and server shutdown, each one on or off
- Manual backups with `/rir save <player|*>`
- Saves inventory, armor, offhand, ender chest, XP level, health, food, location and the death message
- Browser GUI per player: newest first, pages, a filter by cause, date, age, world, coordinates and item count
- Preview GUI that lays the backup out like the player's inventory, with armor and offhand in their own row
- Restore inventory, give items on top of the current ones, restore the ender chest, restore XP, teleport to the spot, take copies of single items or everything, delete the backup
- Before a restore overwrites anything, the player's current items are saved as a "Before restore" backup, so a wrong restore can be undone
- Restores for offline players are queued and applied when they join, and staff with `rexinvrestore.notify` are told
- Each backup remembers who restored it and when
- Timer backups are skipped when nothing changed
- Retention per cause (for example 30 deaths, 10 quits) plus a maximum age in days
- SQLite by default, MySQL optional, with a table prefix for shared databases
- All database work runs on its own thread. Snapshots run on the player's own thread, so Folia is supported
- MiniMessage, legacy `&` codes, `&#RRGGBB` and `#RRGGBB` in every message, title and item

## Requirements

- Java 21
- Paper, Purpur or Folia 1.21+
- MySQL uses the driver that ships with the server

## Install

1. Put the jar in `plugins/`
2. Restart
3. Edit `plugins/RexInvRestore/config.yml`
4. Run `/rir reload`

Reload adds missing config keys and restarts the timers. A change to `storage` needs a restart.

## Commands

| Command | Permission |
|---|---|
| `/rir help` | everyone |
| `/rir <player>` or `/rir view <player> [cause]` | `rexinvrestore.view` |
| `/rir save <player\|*>` | `rexinvrestore.save` |
| `/rir restore <player> [id\|latest] [inventory\|give\|ender\|xp]` | the permission of that restore type |
| `/rir purge <player> confirm` | `rexinvrestore.purge` |
| `/rir reload` | `rexinvrestore.reload` |

Aliases: `/rexinvrestore`, `/invrestore`, `/restoreinv`

`/rir restore <player>` with no id uses the newest death backup, or the newest backup of any kind when there is no death.

## Permissions

| Permission | What it allows |
|---|---|
| `rexinvrestore.view` | Open the browser and previews |
| `rexinvrestore.restore` | Replace a player's inventory with a backup |
| `rexinvrestore.give` | Add a backup's items to a player's inventory |
| `rexinvrestore.enderchest` | View and restore ender chests |
| `rexinvrestore.xp` | Restore XP |
| `rexinvrestore.take` | Take copies of items out of a preview |
| `rexinvrestore.teleport` | Teleport to where a backup was taken |
| `rexinvrestore.delete` | Delete a single backup |
| `rexinvrestore.save` | Take manual backups |
| `rexinvrestore.purge` | Delete every backup of a player |
| `rexinvrestore.reload` | Reload the config |
| `rexinvrestore.notify` | Hear when a queued restore is applied |
| `rexinvrestore.admin` | All of the above |

All of them default to op.

## Menus

In the preview, the restore, give and delete buttons need a shift-click so a stray click never overwrites anything. Every menu button, slot, material, name and lore line lives in `config.yml` under `gui`.

## Building

```
mvn clean package
```

The jar is in `target/`.

## License

Licensed under the [GNU Affero General Public License v3.0](LICENSE).
