# Console Crafting

A Fabric mod for Minecraft Java 1.21.1 that replaces the crafting table screen with one inspired by Minecraft's console editions. Pick what you want to make from tabs instead of memorizing grid patterns, in the regular Java look.

## Features

- Every recipe with a fixed result is visible from the start, sorted into tabs. What you can't make is greyed out, with the missing ingredients in red.
- Variants such as wood types and colors share one slot that you scroll through.
- Search finds recipes by name in every tab at once. Type the words in any order; capitals and accents don't matter. The tab each result belongs to is raised, so you learn where things are.
- Mark recipes as favorites with the star beside their name. They get a tab of their own in front of the others, and also stay where they were.
- Edit the tabs in the game: move recipes around, and make, rename, move or hide tabs. Everything can be reset.
- Built-in tabs for vanilla and [Cobblemon](https://modrinth.com/mod/cobblemon) items. Cobblemon is optional.
- Recipes from other mods get a tab named after their mod automatically.
- The server checks and performs every craft, and tells you why if it refuses one.
- Items that are damaged, named, enchanted or hold something are never used up, including backpacks and other items with data from other mods. Use the regular grid if you do want to craft with one. The exception is a mod that stores an item's contents only on the server: this mod cannot see those.
- A "Regular grid" button opens the normal crafting grid, for recipes without a fixed result such as fireworks and repairs.
- Craft small recipes anywhere: a key of your choice opens the same screen without a crafting table, with the recipes that fit the inventory's 2x2 grid.
- A settings menu can switch the console screen off, which brings back the regular crafting table screen.
- Controller support through [Controlify](https://modrinth.com/mod/controlify), with button hints on the screen. Controlify is optional.

## Installing

Download the mod from the [releases page](https://github.com/SonOfVader12/ConsoleCrafting/releases). Take the file ending in `.jar`.

Needs exactly Minecraft 1.21.1, Fabric Loader 0.20.1 or newer, and [Fabric API](https://modrinth.com/mod/fabric-api) 0.116.19+1.21.1 or a newer build for 1.21.1. Install the same version of the mod on the server and in every player's game.

To play with a controller, also install [Controlify](https://modrinth.com/mod/controlify). Only the players who use a controller need it.

The [install guide](docs/installing.md) has the steps, the tested versions and help with problems.

## Controls

| Action | Keyboard | Mouse | Controller (Xbox names) |
| --- | --- | --- | --- |
| Change recipe | Left/Right or A/D | Click it, or scroll | D-pad or left stick, left/right |
| Change variant | Up/Down or W/S | Scroll over it, or click the one above or below | D-pad or left stick, up/down |
| Change tab | Tab, Shift+Tab, or Page Up/Down | Click it, or scroll over the tabs | LB/RB |
| Craft | Enter or Space | Click the selected recipe, or Craft | A, hold to repeat |
| Add to or remove from Favorites | F | Click the star beside the recipe's name | Press the right stick |
| Search | / or Ctrl+F | Click the search box | Press the left stick |
| From the search box to the results | Enter, Tab or Down | Click a result | B closes the on-screen keyboard |
| Clear the search | Esc | Right-click the search box | B |
| Close | E, your Open Crafting key, or Esc when there is no search | | B when there is no search |
| Regular grid, or the inventory without a table | | Click Regular grid or Inventory | Y |
| Settings | | Click Settings | X |

While you type, every letter and Space goes into the search box. Changing the tab also leaves the search.

Clearing the search from the results takes you to the selected recipe in its own tab. Clearing it while you type takes you back to where you were.

A favorite counts for the item, so every recipe for that item comes along. Favorites are saved right away in `config/consolecrafting/tabs/my_favorites.json`, and are the same on every server.

The table shows the default controller buttons. If you change them in Controlify, this screen and its hints follow. The favorites button is this mod's own, listed there under Console Crafting. The View button (Back) switches on Controlify's virtual mouse, for example to read item tooltips.

## Crafting without a table

Choose a key for "Open Crafting" under Console Crafting in Options > Controls > Key Binds. It has none by default. The controller button of the same name is in Controlify's settings, also without a default.

The screen then shows only recipes that fit the inventory's 2x2 grid. Everything else works as at a crafting table, and the "Inventory" button opens the normal inventory. That one never changes, and your inventory key still opens it.

If the console screen can't open, for example because it is switched off or the server has an older version of the mod, the key opens the inventory instead.

For modpacks, [this example](docs/modpack/README.md) puts crafting on E and on X of the controller.

## Settings

"Console crafting screen" switches between this mod's screen and the regular crafting table screen. When off, the Open Crafting key opens the inventory. It applies right away and only affects you. There are three ways to open the settings:

- The Settings button on the console crafting screen.
- A key you choose under Console Crafting in Options > Controls > Key Binds. It has none by default.
- [Mod Menu](https://modrinth.com/mod/modmenu), if you have it. It is optional.

With the console screen off, its Settings button is gone too, so use the key or Mod Menu to switch it back on. Without either, set `enabled` to `true` in `config/consolecrafting/settings.json` and restart the game.

## Editing tabs in the game

Open the settings and choose "Edit tabs". You need to be in a world, because the recipes come from there. From a crafting table, the editor starts on the recipe you had selected, and you return there afterwards.

Pick something up, choose a place, put it down. A green bar means it gets a slot of its own there. A blue slot means it joins that slot as a variant.

| Action | Keyboard | Mouse | Controller (Xbox names) |
| --- | --- | --- | --- |
| Take the whole slot | Enter or Space | Click the selected slot | A |
| Take only the selected item | X or Shift+Enter | Click Take only this item | X |
| Choose the place | Left/Right | Point between two slots, or at a slot | D-pad or left stick, left/right |
| A slot of its own, or join one | Up/Down | Point between two slots, or at a slot | D-pad or left stick, up/down |
| Change tab, also while carrying | Tab, Shift+Tab, or Page Up/Down | Click it, or scroll over the tabs | LB/RB |
| Put it down | Enter or Space | Click | A |
| Switch between moving and copying | X or C | Click Copy instead | X |
| Remove it from its tab | Delete | Click Remove from tab | Y |
| Put it back | Esc | Right-click | B |
| Tab options: name, icon, place, hide, reset, new tab | O | Click Tab options | Y with empty hands |
| Save | Ctrl+S | Click Save | Press the left stick |
| Finish | Esc with empty hands | Click Finish | B with empty hands |

- Nothing is written until you save. If you leave with changes, the editor asks first. Dying, a broken table or a lost connection loses unsaved changes.
- A recipe that you remove from its last tab goes to the automatic tab of its mod, so it can still be crafted. Automatic tabs can't be edited: put their recipes in other tabs instead.
- Favorites only repeats recipes, so putting something there is always a copy.
- Hidden and empty tabs show only in the editor, with a faded icon.
- The editor changes only your own files, in `config/consolecrafting/tabs/`, and only for the tabs you changed. Your version of a tab is used on every server, and replaces the server's tab with the same `id`.
- To undo your changes to one tab, use Reset in its options. To undo everything, including your favorites and your own tabs, use "Reset all tabs" in the settings. The old files go to `config/consolecrafting/tabs-backup/`.

## Custom tab files

The editor writes these files for you. You can also write them by hand, for example to give a server its own tabs. Each tab is a JSON file in `config/consolecrafting/tabs/`:

```json
{
  "id": "poke_balls",
  "name": "Poké Balls",
  "icon": "cobblemon:poke_ball",
  "order": 10,
  "groups": [
    ["cobblemon:poke_ball", "cobblemon:great_ball", "cobblemon:ultra_ball"]
  ]
}
```

- All five fields are required. Each group is one slot, and lists the crafted items to scroll through.
- The server's tabs are sent to every player. A player's own file replaces the server tab with the same `id`, and a new `id` adds a tab.
- An empty `groups` list hides a tab. Its recipes move to the automatic tab of their mod.
- Run `/reload` on the server to apply changes made by hand. Files with mistakes are skipped, and the log says why.

The [built-in tabs](src/main/resources/consolecrafting/default_tabs/) are good examples to copy from.

## Building

Needs Java 21. Run `./gradlew build` (`.\gradlew.bat build` in PowerShell); the mod is written to `build/libs/`. GitHub runs the same build and tests on every pull request. Releases are built there too, from a version tag: see the [release checklist](docs/release-checklist.md).

## License

[Apache License 2.0](LICENSE). Not an official Minecraft product, and not approved by or associated with Mojang or Microsoft.
