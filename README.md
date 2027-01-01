# Console Crafting

A Fabric mod for Minecraft Java 1.21.1 that replaces the crafting table screen with one inspired by Minecraft's console editions. Pick what you want to make from tabs instead of memorizing grid patterns, in the regular Java look.

## Features

- Every recipe with a fixed result is visible from the start, sorted into tabs. What you can't make is greyed out, with the missing ingredients in red.
- Variants such as wood types and colors share one slot that you scroll through.
- Search finds recipes by name in every tab at once. Type the words in any order; capitals and accents don't matter. The tab each result belongs to is raised, so you learn where things are.
- Built-in tabs for vanilla and [Cobblemon](https://modrinth.com/mod/cobblemon) items. Cobblemon is optional.
- Recipes from other mods get a tab named after their mod automatically.
- The server checks and performs every craft, and tells you why if it refuses one.
- Items that are damaged, named, enchanted or hold something are never used up, including backpacks and other items with data from other mods. Use the regular grid if you do want to craft with one. The exception is a mod that stores an item's contents only on the server: this mod cannot see those.
- A "Regular grid" button opens the normal crafting grid, for recipes without a fixed result such as fireworks and repairs.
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
| Search | / or Ctrl+F | Click the search box | Press the left stick |
| From the search box to the results | Enter, Tab or Down | Click a result | B closes the on-screen keyboard |
| Clear the search | Esc | Right-click the search box | B |
| Close | E, or Esc when there is no search | | B when there is no search |
| Regular grid | | Click Regular grid | Y |
| Settings | | Click Settings | X |

While you type, every letter and Space goes into the search box. Changing the tab also leaves the search.

Clearing the search from the results takes you to the selected recipe in its own tab. Clearing it while you type takes you back to where you were.

These are Controlify's default buttons. If you change them in Controlify, this screen and its hints follow. The View button (Back) switches on Controlify's virtual mouse, for example to read item tooltips.

## Settings

"Console crafting screen" switches between this mod's screen and the regular crafting table screen. It applies right away and only affects you. There are three ways to open the settings:

- The Settings button on the console crafting screen.
- A key you choose under Console Crafting in Options > Controls > Key Binds. It has none by default.
- [Mod Menu](https://modrinth.com/mod/modmenu), if you have it. It is optional.

With the console screen off, its Settings button is gone too, so use the key or Mod Menu to switch it back on. Without either, set `enabled` to `true` in `config/consolecrafting/settings.json` and restart the game.

## Custom tabs

Each tab is a JSON file in `config/consolecrafting/tabs/`:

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
- Run `/reload` on the server to apply changes. Files with mistakes are skipped, and the log says why.

The [built-in tabs](src/main/resources/consolecrafting/default_tabs/) are good examples to copy from.

## Building

Needs Java 21. Run `./gradlew build` (`.\gradlew.bat build` in PowerShell); the mod is written to `build/libs/`. GitHub runs the same build and tests on every pull request. Releases are built there too, from a version tag: see the [release checklist](docs/release-checklist.md).

## License

[Apache License 2.0](LICENSE). Not an official Minecraft product, and not approved by or associated with Mojang or Microsoft.
