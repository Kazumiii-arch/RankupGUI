# Rankup GUI

A free rankup plugin that feels premium: rank up with money, playtime, quests and any PlaceholderAPI value,
sell donor ranks, prestige, and build your own menus like DeluxeMenus. By [Voltz Studio](https://www.voltzstudio.online).

## Features

- **Ready on install**: a 10-rank path (Novice → Legend), 4 donor ranks (VIP, VIP+, MVP, MVP+) and prestige,
  with rewards, perks and clean menus.
- **Any requirement**: money, playtime, XP level, items (optionally handed in), any Minecraft statistic,
  any PlaceholderAPI number, a permission.
- **Rank quests**: mine, place, kill mobs or players, fish, craft, eat, breed, enchant, harvest, walk, tame.
  They count from the moment a player reaches the rank, with action-bar progress.
- **Donor ranks**: give them from your store with one command, or let players buy them with money.
  They stack with the rank path.
- **Prestige**: start again at the first rank with a tag, up to a max you choose; costs scale per prestige.
- **Prestige shop**: every prestige pays out prestige points. Players spend them in `/prestigeshop` on
  exclusive gear, armor sets, perks and supplies, with one-time or limited buys. Build your own shops the same way.
- **LuckPerms**: groups and prefixes are created for you, and players move between groups as they rank up.
- **Your own menus**: every GUI is a file in `menus/` with its own command, items, slots, lore,
  click actions and view requirements. Make shops, warps or profiles, not just rank menus.
- **Polished**: rank-up titles, sounds and fireworks, progress bars, hex colors and gradients, every text
  in `messages.yml`, PlaceholderAPI placeholders, update notices.
- Spigot, Paper, Purpur and Folia, 1.20.4+, Java 17+.

## Install

1. Drop the jar into `plugins/` and start the server.
2. Optional: Vault + an economy plugin (money), PlaceholderAPI, LuckPerms.
3. Type `/ranks`. Change ranks in `ranks.yml` and menus in `menus/`, then `/rgui reload`.

## Commands

| Command | What it does | Permission |
|---|---|---|
| `/ranks` | Open the rank path | `rankupgui.ranks` (everyone) |
| `/rankup` | Rank up (with a confirm screen) | `rankupgui.rankup` (everyone) |
| `/rankup max` | Rank up as far as you can | `rankupgui.rankup.max` (everyone) |
| `/prestige` | Prestige after the last rank | `rankupgui.prestige` (everyone) |
| `/rgui reload` | Reload config, ranks and menus | `rankupgui.admin` |
| `/rgui info <player>` | A player's rank, prestige and donor ranks | `rankupgui.admin` |
| `/rgui set <player> <rank> [-commands]` | Set a rank | `rankupgui.admin` |
| `/rgui reset <player>` | First rank, no prestige | `rankupgui.admin` |
| `/rgui prestige <player> <n>` | Set prestige | `rankupgui.admin` |
| `/rgui points <player> <give\|take\|set> <n>` | Prestige points | `rankupgui.admin` |
| `/rgui donor <give\|take> <player> <rank>` | Donor ranks (use this in your store) | `rankupgui.admin` |
| `/rgui open <menu> [player]` | Open any menu | `rankupgui.admin` |

## A rank in ranks.yml

```yaml
ranks:
  miner:
    display: "&#6ec1ffMiner"
    prefix: "&8[&#6ec1ffMiner&8] "
    icon: IRON_PICKAXE
    group: miner                 # LuckPerms group
    perks: ["An iron pickaxe on rank up"]
    requirements:
      - { type: money, amount: 15000 }
      - { type: break_block, amount: 750, targets: [STONE, DEEPSLATE], name: "Mine 750 stone" }
      - { type: placeholder, placeholder: "%mcmmo_power_level%", amount: 100, name: "Power level 100" }
    commands:
      - "give %player% iron_pickaxe 1"
```

## Your own menus

Create `menus/shop.yml`, then `/rgui reload` and `/shop`:

```yaml
title: "&8Shop"
rows: 3
command: [shop]
items:
  diamonds:
    material: DIAMOND
    slot: 13
    name: "&bBuy 4 diamonds"
    lore: ["&7Costs 1,000", "&7You have %balance%"]
    view-requirement: ["placeholder: %vault_eco_balance% >= 1000"]
    actions: ["[console] eco take %player% 1000", "[console] give %player% diamond 4", "[message] &aThanks!"]
```

Materials can be any item, `head-%player%` (the player's head), or a custom head from sites like
minecraft-heads.com: `texture-<texture id>` or `basehead-<base64 value>`.

Actions: `[player]`, `[console]`, `[message]`, `[broadcast]`, `[open] menu`, `[back]`, `[close]`, `[refresh]`,
`[rankup]`, `[rankup-max]`, `[confirm-rankup]`, `[prestige]`, `[buy-donor] id`, `[sound] NAME volume pitch`.

Shop actions: `[buy] id price [limit]` (prestige points) and `[buy-money] id price [limit]` (Vault). If the player
can't pay, or already bought it `limit` times, nothing after it runs. Then `[give] reward` hands out an item
from the menu's `rewards:` section (name, lore, enchantments, unbreakable, model data, or several `items:` at once).
Also `[give-points] n`, `[take-points] n` and `[give-money] n`. See `menus/prestige-shop.yml`.

View requirements: `permission: node`, `rank: id`, `rank-at-least: id`, `prestige-at-least: n`, `donor: id`,
`max-rank`, `points-at-least: n`, `bought: id` (or `bought: id 3`), `placeholder: %x% >= 10` (also `>`, `<`, `<=`, `==`, `!=`). Put `!` in front to flip one.

## Placeholders

`%rankupgui_rank%`, `_rank_display`, `_rank_prefix`, `_rank_number`, `_ranks_total`, `_next_rank`,
`_next_rank_display`, `_progress`, `_progress_bar`, `_prestige`, `_prestige_tag`, `_donor_display`,
`_donor_prefix`, `_full_prefix`, `_is_max`, `_balance`, `_points`, `_points_short`, `_points_name`,
`_points_next_prestige`, `_bought_<id>`. Inside menus you can leave out `rankupgui_`.

## Stats and updates

With `stats: true`, the plugin sends anonymous numbers every 2 hours: a random server ID, the plugin and
server version and the player count. With `update-notify: true`, admins are told when an update is out.
