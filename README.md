# Rankup GUI

A free rankup plugin that feels premium: rank up with money, playtime, quests and any PlaceholderAPI value,
sell donor ranks, prestige, and build your own menus like DeluxeMenus. By [Voltz Studio](https://www.voltzstudio.online).

**Download:** [latest release](https://github.com/Kazumiii-arch/RankupGUI/releases/latest) · [Voltz Studio store](https://www.voltzstudio.online/product.html?id=rankupgui)

## Features

- **In-game editor**: `/rgui editor` creates, edits, reorders and deletes ranks, their requirements, rewards,
  description and perks from a GUI. Everything is saved to `ranks.yml` at once.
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
- **Auto rank up**: players turn on `/rankup auto` (or the switch in `/ranks`) and rank up the moment they're ready.
- **Leaderboards**: `/ranktop` and `/pointstop` with a podium of player heads, placeholders for holograms and
  scoreboards, and each player's own place.
- **Networks**: keep progress in MySQL / MariaDB and share it across every server of a BungeeCord or Velocity network.
- **LuckPerms**: groups and prefixes are created for you, and players move between groups as they rank up.
- **Your own menus**: every GUI is a file in `menus/` with its own command, items, slots, lore,
  click actions and view requirements. Make shops, warps or profiles, not just rank menus.
- **Feels good to play**: a sound for every click and result (a villager "no" when you can't rank up yet,
  a short tune when you do), a chime and a clickable "you're ready to rank up" message the moment a player can,
  rank-up titles and fireworks, progress bars. Every sound can be changed in `config.yml`.
- **Bedrock players**: with Geyser + Floodgate, every menu (your own ones too) opens as a native Bedrock form.
- **Discord announcements**: post prestiges and players reaching the last rank to a Discord channel with a webhook.
- **Polished**: hex colors and gradients, every text in `messages.yml`, PlaceholderAPI placeholders, update notices.
- Spigot, Paper, Purpur and Folia, 1.20.4+, Java 17+.

## Install

1. Drop the jar into `plugins/` and start the server.
2. Optional: Vault + an economy plugin (money), PlaceholderAPI, LuckPerms, Floodgate (Bedrock menus).
3. Type `/ranks`. Change ranks with `/rgui editor` (or in `ranks.yml`, then `/rgui reload`), and menus in `menus/`.

## Commands

| Command | What it does | Permission |
|---|---|---|
| `/ranks` | Open the rank path | `rankupgui.ranks` (everyone) |
| `/rankup` | Rank up (with a confirm screen) | `rankupgui.rankup` (everyone) |
| `/rankup max` | Rank up as far as you can | `rankupgui.rankup.max` (everyone) |
| `/rankup auto` | Turn auto rank up on or off | `rankupgui.rankup.auto` (everyone) |
| `/prestige` | Prestige after the last rank | `rankupgui.prestige` (everyone) |
| `/prestigeshop` | Spend prestige points | everyone |
| `/ranktop`, `/pointstop` | Leaderboards | everyone |
| `/rgui editor` | Create and edit ranks in game | `rankupgui.admin` |
| `/rgui reload` | Reload config, ranks and menus | `rankupgui.admin` |
| `/rgui info <player>` | A player's rank, prestige and donor ranks | `rankupgui.admin` |
| `/rgui set <player> <rank> [-commands]` | Set a rank | `rankupgui.admin` |
| `/rgui reset <player>` | First rank, no prestige | `rankupgui.admin` |
| `/rgui prestige <player> <n>` | Set prestige | `rankupgui.admin` |
| `/rgui points <player> <give\|take\|set> <n>` | Prestige points | `rankupgui.admin` |
| `/rgui donor <give\|take> <player> <rank>` | Donor ranks (use this in your store) | `rankupgui.admin` |
| `/rgui open <menu> [player]` | Open any menu | `rankupgui.admin` |
| `/rgui top` | Update the leaderboards now | `rankupgui.admin` |
| `/rgui migrate` | Copy YAML player files into MySQL | `rankupgui.admin` |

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

`[confirm] text` opens `menus/confirm.yml` first: the actions after it only run when the player clicks Confirm.
Put it before a `[buy]` and players who can't afford it are told straight away. `[auto-rankup]` flips auto rank up.

Leaderboard items: `type: leaderboard`, `board: prestige` or `points`, `from: 1` (the first place shown), one place
per slot, with an `entry` look and an `empty` look. In them: `%top_position%`, `%top_name%`, `%top_uuid%`
(use `material: head-%top_uuid%`), `%top_rank%`, `%top_prestige%`, `%top_points%`. See `menus/leaderboard.yml`.

View requirements: `permission: node`, `rank: id`, `rank-at-least: id`, `prestige-at-least: n`, `donor: id`,
`max-rank`, `auto-rankup`, `points-at-least: n`, `bought: id` (or `bought: id 3`), `placeholder: %x% >= 10` (also `>`, `<`, `<=`, `==`, `!=`). Put `!` in front to flip one.

## Placeholders

`%rankupgui_rank%`, `_rank_display`, `_rank_prefix`, `_rank_number`, `_ranks_total`, `_next_rank`,
`_next_rank_display`, `_progress`, `_progress_bar`, `_prestige`, `_prestige_tag`, `_donor_display`,
`_donor_prefix`, `_full_prefix`, `_is_max`, `_balance`, `_points`, `_points_short`, `_points_name`,
`_points_next_prestige`, `_bought_<id>`, `_auto_rankup`, `_position_prestige`, `_position_points`.
Leaderboards: `%rankupgui_top_<prestige|points>_<place>_<name|rank|prestige|points|value|uuid>%`,
e.g. `%rankupgui_top_prestige_1_name%`. Inside menus you can leave out `rankupgui_`.

## Networks (MySQL)

1. In `config.yml` set `storage.type: mysql` and fill in `storage.mysql` on every server, all pointing at the same database.
2. Restart. The server downloads the MySQL driver by itself the first time.
3. Moving from YAML? Run `/rgui migrate` once on the server that has the player files, ideally with nobody online.

Use the same `ranks.yml` on every server. LuckPerms should share its own database too, so rank groups follow players.

## Stats and updates

With `stats: true`, the plugin sends anonymous numbers every 2 hours: a random server ID, the plugin and
server version and the player count. With `update-notify: true`, admins are told when an update is out.

## License

Rankup GUI is free software under the [GNU GPL v3](LICENSE). You may use it on any server, read the code and
change it. If you share a changed version, it must stay open source under the same license and keep the credit
to Voltz Studio. Selling closed-source copies is not allowed.
