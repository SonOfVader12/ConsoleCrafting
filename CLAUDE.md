# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Status

Milestones 2 to 4 are done: the server-checked craft request, tabs loaded from files and synced from the server, and the console screen that shows them. Settings, controller support and EMI below are planned, not built, so there is no off switch yet. Cobblemon 1.8.4 loads in dev runs and game tests, and `EveryRecipeGameTest` checks that every loaded recipe with a fixed result can be crafted.

## Commands

On Windows use `.\gradlew.bat` in PowerShell, or `./gradlew` in Git Bash.

- Build and run all tests, unit and game: `./gradlew build` (mod jar goes to `build/libs/`)
- Unit tests only: `./gradlew test`
- Server game tests only: `./gradlew runGametest` (real server, headless, no EULA needed)
- Single test: `./gradlew test --tests '*MinecraftBootstrapTest.itemsAndStacksWorkInTests'`
- Dev client: `./gradlew runClient`
- Dev server: `./gradlew runServer` (stops until the user accepts the Minecraft EULA in `run/eula.txt`)
- Deploy to the user's Prism test instance: `.\scripts\deploy.ps1` (see `docs/deploy.md`; both are gitignored, so they exist only on the user's machine)

No linter is configured.

## Code layout and build

- `src/main` is common and server code; `src/client` is client-only. The split is enforced at compile time: `src/main` cannot reference client classes.
- Names come from official Mojang mappings (`ResourceLocation`, `ItemStack`), not Yarn. Many Fabric examples use Yarn names.
- Unit tests run through `fabric-loader-junit`. Tests that touch items or registries must call `SharedConstants.tryDetectVersion()` and `Bootstrap.bootStrap()` first, as in `MinecraftBootstrapTest`.
- Loom is pinned to 1.17.x in `gradle.properties` because 1.18 and newer need Java 25 to run. The project uses Java 21.
- Cobblemon is a local runtime mod only: never compile against it or bundle it. Loom drops the libraries inside its jar, so `build.gradle` lists them by hand, and the Kotlin plugin is there only so Loom remaps Cobblemon correctly. When updating Cobblemon, update those versions in `gradle.properties` to match the new jar's `META-INF/jars`. If a run hangs at startup, look for an "Uncaught exception in thread Cobblemon Showdown" error in the log.

## What this is

A standalone Fabric mod for Minecraft 1.21.1 (the version Cobblemon targets) that replaces the crafting table screen with a Legacy Console Edition-style one. It is for a Cobblemon server played with friends, which may later open to the public. The server and every player install it.

## Decided constraints

- **Legacy4J is a behavior reference, never a dependency.** Its other features cause conflicts even when turned off. Write the screen from scratch: Legacy4J is LGPL-3.0 and this repo is Apache-2.0, so don't copy its code in without asking.
- **Version 1 covers crafting-table recipes only.** Inventory crafting, Cobblemon's campfire pot and brewing keep their own screens.
- **Regular Java look.** Reuse vanilla textures.
- **All supported recipes are visible from the start.** Uncraftable ones are greyed out with the needed ingredients shown, not hidden.
- **A settings menu can turn the mod off,** restoring the regular crafting screen.
- **Controller support is core** and builds on Controlify.
- **The server sends a default tab layout and each player can override it** with their own tab files. Layout is display only and never affects what the server lets a player craft.
- **EMI is optional.** The mod must work without it.

## Architecture

| Part | Side | Job |
| --- | --- | --- |
| Crafting screen | Client | Tabs, recipe row, variant scrolling, ingredient preview |
| Tab listings | Server default sent to client, client can override; both from JSON | Decide which recipes sit in which tab and group |
| Craft request | Client to server | Send the chosen recipe ID |
| Craft handler | Server | Check station and ingredients, consume them, give the result and any leftovers |

The server decides every craft. The client sends only a recipe ID, and the server trusts nothing else, so a modified client cannot create items. Item duplication or loss is the main risk: craft handler changes need automated tests for stacks, full inventories and leftovers.

The server side exists in `src/main/.../craft/`: `CraftRequestHandler` does the player and menu checks and side effects, and `CraftPlanner` computes the whole craft before anything changes, with no player or network code so it can be unit tested. Behaviors to keep:

- Ingredients come from the main inventory and hotbar only. Damaged, enchanted, named or filled items are never used.
- If the result does not fit, nothing changes. Leftovers that do not fit are dropped at the player.
- Do not use `Inventory.add` for results: it silently deletes overflow for creative players.

The tab side exists in `src/main/.../tabs/`, with no networking or client classes so it can be unit tested: `TabFolder` and `TabParser` read files, `TabLayout` merges by ID, `TabResolver` turns a layout plus recipes into `ResolvedTabs`. `ServerTabSync` sends the layout on join and after `/reload`. `ClientTabs.current()` is what the screen should read. A mixin tells it when recipes arrive, because Fabric API has no event for that in 1.21.1.

The screen is in `src/client`: `CraftingScreenSwap` replaces the vanilla crafting table screen as it opens, through a mixin on `Minecraft.setScreen`. It leaves the vanilla screen alone if the server lacks the mod, if there are no tabs, or if another mod opens its own subclass. `ConsoleCraftingScreen` draws and handles input; `TabSelection` in `tabs/` holds what is selected and scrolled, so that it can be unit tested. Behaviors to keep:

- It runs the same `CraftPlanner` as the server to grey things out, but only as a prediction. It never changes the inventory itself.
- It must fit 320x240, Minecraft's smallest scaled window.
- The "Regular grid" button must stay: special recipes (fireworks, dyed armor, map copying, repairs) can only be crafted there.

Known gaps: rejection reasons only reach the server debug log, there is no request rate limit, and modded containers that store contents in their own component are not recognized as filled.

## Tab configuration

Each tab is one JSON file in `config/consolecrafting/tabs/`; adding a tab must not need code. All five fields are required:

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

- Player and server tabs combine by `id`: a player's file replaces the server tab with the same `id`, other server tabs still show, and new `id`s add tabs.
- The built-in default tabs are in `src/main/resources/consolecrafting/default_tabs/`. The server's own files override them by `id`. `TabsGameTest` checks that every item they name exists and has a recipe; update its tab count when adding one.
- A tab with empty `groups` hides the server tab with that `id`.
- Never write the built-in default tabs into a player's config folder. Those copies would count as overrides and hide every server's layout.
- Each group is one slot whose variants the player scrolls through.
- Entries name the crafted **item**, not a recipe ID; every recipe for that item appears.
- Recipes no file lists go to an automatic tab named after their mod, so nothing becomes uncraftable.
- A file with an error is skipped and logged. The tab it would have replaced stays; otherwise its recipes fall back to the automatic tab. If two files share an `id`, the first file name wins.
- Items that do not exist are not errors, so one layout works with and without a mod.
- Recipes with no fixed result (e.g. firework variants) are left out, because the server rejects them.

## Build order

1. Fabric 1.21.1 project and dev environment with Cobblemon (done)
2. One recipe crafted through a server-checked request (done)
3. Tabs from config files, plus automatic mod tabs (done)
4. Screen with variants and missing-ingredient display (done)
5. Settings menu with the on/off switch
6. Controller navigation
7. Playtest, then package the modpack

Stretch goals, in order: search, an in-game tab editor that saves to the same config files, EMI integration.
