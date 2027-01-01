# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Status

Milestone 2 is done: the server-checked craft request works for any normal crafting-table recipe. There is no real screen yet, only a temporary button (`TemporaryCraftButton`, delete at step 4) that crafts sticks. It shows in the dev client, or elsewhere with the JVM argument `-Dconsolecrafting.devButton=true`. Tabs, the console screen, settings, controller support and EMI below are planned, not built. Cobblemon is not in the dev environment yet and no Cobblemon recipe has been tried.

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

Known gaps: rejection reasons only reach the server debug log, there is no request rate limit, and modded containers that store contents in their own component are not recognized as filled.

## Tab configuration

Each tab is one JSON file in `config/consolecrafting/tabs/`; adding a tab must not need code. Proposed format:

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

- Each group is one slot whose variants the player scrolls through.
- Entries name the crafted **item**, not a recipe ID; every recipe for that item appears.
- Recipes no file lists go to an automatic tab named after their mod, so nothing becomes uncraftable.
- A file with an error is skipped and logged, and its recipes fall back to the automatic tab.
- Recipes with no fixed result (e.g. firework variants) may need special handling.

## Build order

1. Fabric 1.21.1 project (done) and a test server with Cobblemon (not done, due now)
2. One recipe crafted through a server-checked request (done)
3. Tabs from config files, plus automatic mod tabs
4. Screen with variants and missing-ingredient display
5. Settings menu with the on/off switch
6. Controller navigation
7. Playtest, then package the modpack

Stretch goals, in order: search, an in-game tab editor that saves to the same config files, EMI integration.

## Open question

How a player's tab files combine with the server's. Proposed, not decided: match by tab `id`, so a player's file replaces the server tab with the same `id`, other server tabs still show, and new `id`s add tabs. If so, never write the built-in default tabs into a player's config folder, because those copies would override every server's layout.
