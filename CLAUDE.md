# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Status

Milestones 2 to 6 are done: the server-checked craft request, tabs loaded from files and synced from the server, the console screen that shows them, a search by name, favorites, a tab editor, a settings menu with an on/off switch, and controller support. Controller support, including favorites and the tab editor, was tested in the dev client with a real Xbox controller; other controllers and remapped buttons are untested. Milestone 7 is partly done: the install guide and release checklist are written, v0.1.0 is released on GitHub and the owner tested it in Prism, but no playtest with two players has been reported. The console screen also opens without a crafting table, for recipes that fit the inventory's 2x2 grid; that was tested in the dev client with a simulated controller, not yet with a real one. EMI below is planned, not built. Cobblemon 1.8.4 loads in dev runs and game tests, and `EveryRecipeGameTest` checks that every loaded recipe with a fixed result can be crafted.

## Commands

On Windows use `.\gradlew.bat` in PowerShell, or `./gradlew` in Git Bash.

- Build and run all tests, unit and game: `./gradlew build` (mod jar goes to `build/libs/`)
- Unit tests only: `./gradlew test`
- Server game tests only: `./gradlew runGametest` (real server, headless, no EULA needed)
- Single test: `./gradlew test --tests '*MinecraftBootstrapTest.itemsAndStacksWorkInTests'`
- Dev client: `./gradlew runClient` (add `-PwithoutModMenu` or `-PwithoutControlify` to run without that mod)
- Dev server: `./gradlew runServer` (stops until the user accepts the Minecraft EULA in `run/eula.txt`)
- Deploy to the user's Prism test instance: `.\scripts\deploy.ps1` (see `docs/deploy.md`; both are gitignored, so they exist only on the user's machine)

`runClient` and `runServer` share the `run/` folder, and so the same `config/consolecrafting/tabs/` files. To tell a player's tabs from the server's, give one of them its own folder with a Loom run config that sets `runDir`.

`clean` deletes all of `build/`, including any notes or logs saved there.

No linter is configured.

## Releases

To release, follow `docs/release-checklist.md`. `.github/workflows/build.yml` builds and tests pull requests and main. For a pushed tag `v<version>` it also makes a draft GitHub release with the mod jar, which the owner tries and then publishes by hand. Behaviors to keep:

- It stops if the tag differs from `version` in `gradle.properties`, the commit is not in main, there is not exactly one mod jar, or a release or draft for the tag exists.
- Never replace a published jar or attach a second one. packwiz stores the jar's hash, and takes the last `.jar` of the newest published release, pre-releases included.
- Only the `release` job can write to the repository, so it must not check out or run project code. Tag builds use no cache.
- Pin actions to full commit hashes, and pass tag names to scripts through `env`.

## Code layout and build

- `src/main` is common and server code; `src/client` is client-only. The split is enforced at compile time: `src/main` cannot reference client classes.
- Names come from official Mojang mappings (`ResourceLocation`, `ItemStack`), not Yarn. Many Fabric examples use Yarn names.
- Unit tests run through `fabric-loader-junit`. Tests that touch items or registries must call `SharedConstants.tryDetectVersion()` and `Bootstrap.bootStrap()` first, as in `MinecraftBootstrapTest`.
- Loom is pinned to 1.17.x in `gradle.properties` because 1.18 and newer need Java 25 to run. The project uses Java 21.
- The minimums in `fabric.mod.json` are the versions tested, not proven limits. Keep the loader one in the form `>=x.y.z`, which the deploy script reads. Below 0.20.0 it would also make the loader apply this mod's mixins with older compatibility rules.
- The jar has no refmap, and that is correct: Loom writes the intermediary names straight into the mixins.
- Cobblemon is a local runtime mod only: never compile against it or bundle it. Loom drops the libraries inside its jar, so `build.gradle` lists them by hand, and the Kotlin plugin is there only so Loom remaps Cobblemon correctly. When updating Cobblemon, update those versions in `gradle.properties` to match the new jar's `META-INF/jars`. If a run hangs at startup, look for an "Uncaught exception in thread Cobblemon Showdown" error in the log.
- Mod Menu is optional: compiled against by the client code only, present in dev runs, never bundled. Only `ModMenuIntegration` may reference its classes, and only the `modmenu` entrypoint loads it. Text Placeholder API is there only because Mod Menu requires it.
- Controlify is optional in the same way. Only `ControlifyIntegration` and `ConsoleCraftingController` may reference its classes, and only the `controlify` entrypoint loads them. YACL is there only because Controlify requires it. Loom drops the libraries inside both jars, so the `extractControlifyLibraries` task takes them out of those jars for dev runs. Controlify is LGPL: compile against it, but never copy its code.

## What this is

A standalone Fabric mod for Minecraft 1.21.1 (the version Cobblemon targets) that replaces the crafting table screen with one inspired by Minecraft's console editions. It is for a Cobblemon server played with friends, which may later open to the public. The server and every player install it.

## Decided constraints

- **Inspired by the console editions, written from scratch.** This repo is Apache-2.0, so don't copy code from other mods without asking.
- **Crafting recipes only,** at a table or, if they fit 2x2, anywhere with a key. The normal inventory screen stays exactly as it is. Cobblemon's campfire pot and brewing keep their own screens.
- **The key and the controller button that open crafting are unbound by default.** `docs/modpack/` is an example for a pack that binds them.
- **Regular Java look.** Reuse vanilla textures.
- **All supported recipes are visible from the start.** Uncraftable ones are greyed out with the needed ingredients shown, not hidden.
- **A settings menu can turn the mod off,** restoring the regular crafting screen.
- **Controller support is core** and builds on Controlify.
- **The server sends a default tab layout and each player can override it** with their own tab files. Layout is display only and never affects what the server lets a player craft.
- **EMI is optional.** The mod must work without it.

## Architecture

| Part | Side | Job |
| --- | --- | --- |
| Crafting screen | Client | Tabs, search, recipe row, variant scrolling, ingredient preview |
| Tab listings | Server default sent to client, client can override; both from JSON | Decide which recipes sit in which tab and group |
| Craft request | Client to server | Send the chosen recipe ID, in one payload at a table and another without one |
| Craft handler | Server | Check station and ingredients, consume them, give the result and any leftovers |

The server decides every craft. The client sends only a recipe ID, and the server trusts nothing else, so a modified client cannot create items. Item duplication or loss is the main risk: craft handler changes need automated tests for stacks, full inventories and leftovers.

The server side exists in `src/main/.../craft/`: `CraftRequestHandler` does the player and menu checks and side effects, and `CraftPlanner` computes the whole craft before anything changes, with no player or network code so it can be unit tested. There are two requests: `CraftRequestPayload` needs an open crafting table, and `InventoryCraftRequestPayload` needs the player's own inventory menu and a recipe that fits 2x2 (`CraftPlanner.fits`). Behaviors to keep:

- Ingredients come from the main inventory and hotbar only. Damaged, enchanted, named or filled items are never used.
- "Filled" includes any data from another mod that differs from the item's default (`IngredientMatcher.isUsable`), because this mod cannot tell a backpack's contents from anything else. `noRecipeMakesAProtectedIngredient` checks that no loaded recipe needs an item that this rule refuses.
- If the result does not fit, nothing changes. Leftovers that do not fit are dropped at the player.
- Do not use `Inventory.add` for results: it silently deletes overflow for creative players.

Requests arrive in `network/CraftRequestReceiver`, which applies `CraftLimits` before any recipe is looked up and sends a `CraftRefusedPayload` when a craft is refused. Behaviors to keep:

- The request limit (40 a second, 200 at once) must stay above holding Enter, which crafts about 30 times a second, and must use real time rather than ticks, so that server lag does not reject normal play.
- Refusals are logged and sent at most about once a second per player, so a flood of requests cannot cause a flood of replies.
- The refusal carries only the position of a `CraftStatus`. Add new values at the end, each with a `consolecrafting.refused.*` message.

The tab side exists in `src/main/.../tabs/`, with no networking or client classes so it can be unit tested: `TabFolder` and `TabParser` read files, `TabLayout` merges by ID, `TabResolver` turns a layout plus recipes into `ResolvedTabs`. `ServerTabSync` sends the layout on join and after `/reload`. `ClientTabs.current()` is what the screen should read. A mixin tells it when recipes arrive, because Fabric API has no event for that in 1.21.1. When the client runs the server itself (singleplayer or LAN host), `ClientTabs.base()` is the built-in tabs instead of the received layout, because that server reads the player's own files and a reset would bring back the old tab.

Editing tabs is in the same package. The crafting screen uses it for favorites, and the tab editor below for everything else. `TabDraft` holds the edits in memory, `TabWriter` writes the JSON, `TabFiles` changes the files, and `Favorites` toggles an item in the tab `my_favorites` and saves at once. Losing a player's file is the worst that can happen here. Behaviors to keep:

- Write only tabs that differ from their file, or from the base layout if they have no file. A copy of an unchanged server tab would hide the server's later changes.
- Edits work on `TabDefinition.groups`, but slots are counted as shown. Items without a recipe here, and groups that show nothing, must survive every edit. `TabDraft` and `TabResolver` must leave out the same slots.
- Before the first write, check every affected file against the content that was read, and prepare all backups and new files. Replace files only in one step (atomic move), without a fallback.
- Nothing may change a file that cannot be read, or a skipped duplicate. The one exception is `TabFiles.resetEverything`, which moves the duplicates too, because they would come into use.
- Reset, delete and hide first copy the old file to `config/consolecrafting/tabs-backup/`. Without a backup the file is not touched.
- Keep JSON fields the mod does not know, and keep links as links.
- Moving a tab changes only its own `order`. If no number fits, refuse.
- `my_favorites` only repeats recipes: they also keep their regular or automatic tab, and search points there (`ResolvedTabs.searchOrder`). `ServerTabSync` never sends it, because a LAN host's folder is also the server's.
- After changing files, call `ClientTabs.refresh()`. Not after a failure: it would take away a tab whose file has just become unreadable.

The screen is in `src/client`: `CraftingScreenSwap` replaces the vanilla crafting table screen as it opens, through a mixin on `Minecraft.setScreen`. It leaves the vanilla screen alone if the server lacks the mod, if there are no tabs, or if another mod opens its own subclass. `ConsoleCraftingScreen` draws and handles input; `TabSelection` in `tabs/` holds what is selected and scrolled, so that it can be unit tested. Behaviors to keep:

- It runs the same `CraftPlanner` as the server to grey things out, but only as a prediction. It never changes the inventory itself.
- It must fit 320x240, Minecraft's smallest scaled window.
- A refusal covers the tab's name for a few seconds, or goes to the action bar if the screen is closed or closes meanwhile, as it does when the table is broken. It is skipped when the client already predicts the same reason for the recipe it last asked for, which happens whenever Enter is held until the ingredients run out.
- A `/reload` replaces the tabs while the screen is open. The selected recipe must stay selected (`TabSelection.restore`), or a held Enter would craft something else.
- When something else closes the screen, such as a nether portal, `CraftingScreenSwap` must tell the server. Vanilla does that only for its own container screens.
- The "Regular grid" button must stay: special recipes (fireworks, dyed armor, map copying, repairs) can only be crafted there.
- Another screen can lie on top of the console screen, such as Controlify's on-screen keyboard, and may put it back without `Minecraft.setScreen`. So never use `Minecraft.screen` to ask whether the table is open: `CraftingScreenSwap` tracks the console screen, and `openScreen()` answers that.

Without a table it is the same `ConsoleCraftingScreen`, on `player.inventoryMenu` with grid size 2 (`isAtTable()` is false). `CraftingKey` and the controller's button, which presses that key, open it through `CraftingScreenSwap.openWithoutTable`. Behaviors to keep:

- The inventory menu counts as open whenever nothing else is, so it cannot tell whether this screen is open. Here only `CraftingScreenSwap.tracked` can: it must be cleared on every way out. `LocalPlayerMixin` does that for closed containers, `replace` for screens that take its place.
- Tell the server once when the player closes it, and not at all when the server did or opened something else: the server ignores which menu a close is for, and would close the new one.
- If it cannot open, the key does exactly what the vanilla inventory key does, including on a horse and in creative. An older server lacks the payload, which `ClientPlayNetworking.canSend` tells.
- Show only what fits: `ClientTabs.currentWithoutTable()`. The tab editor and `craftableItems` keep using all recipes. Each mode remembers its own last tab.
- The key also closes the screen, at a table too, and before any other meaning of the same key. Its repeats must not open it again (`KeyboardHandlerMixin`).
- "Inventory" takes the place of "Regular grid".

Search is part of the same screen. `tabs/RecipeSearch` prepares the names and finds the slots, `TabSelection` shows them in place of the tab's row, and `tabs/HeldKeys` tells which held keys still count. All three sit in common code only so that they can be unit tested. Behaviors to keep:

- While the search box has the focus, every key belongs to it. Otherwise all keys do what they do without a search.
- A key or button held while its meaning changes does nothing more until it is released (`HeldKeys.spend`): the Enter that leaves the box must not craft, and the Esc that clears the search must not close the screen. The same happens when the selected recipe disappears under a held Enter.
- `onClose()` leaves the search first and the table second, because Esc and Controlify's virtual mouse both end there. `close()` always leaves the table.
- Without matches nothing is selected, so `TabSelection.variant()` can be empty.
- The tab that the selected result lives in looks selected and is scrolled into view (`TabSelection.litTab`), so that search teaches the layout. A recipe in several places belongs to the first one in tab order, with Favorites last, the same one `RecipeSearch` takes. Without matches no tab is lit.
- Clearing the search while browsing the results goes to the selected one in its own tab (`goToResult`). Clearing it while typing, or without matches, returns to the tab, recipe and scrolling from before the search (`leaveSearch`). That place must survive any number of searches and lit tabs, so `tab()` keeps meaning the tab from before the search.
- Changing the tab leaves the search. Next and previous count from the lit tab, or from the tab before the search if none is lit.
- The search box must stay the same object when the widgets are rebuilt, because Controlify's keyboard holds on to it.
- Names are prepared once per set of tabs and language, not for every letter.

Favorites are marked on the same screen: `toggleFavorite()` is the one action behind F, the star and the controller. Behaviors to keep:

- The player stays in the same tab, on the same recipe, with the same scrolling, also during a search (`TabSelection.restoreAfterFavorite`, then `updateResultsAfterFavorite`). Favorites comes and goes as the first tab, which shifts every tab index.
- Removing a favorite inside Favorites selects its neighbor, and removing the last one goes to the recipe's regular tab. Either way a held Enter must not craft the newly selected recipe.
- One press toggles once, however long it is held. F held since before the screen opened does nothing: players hold it to swap hands. Movement and inventory keys bound to F win.
- If a change fails, the screen stays as it is and a message says so where refusals appear. The log has the reason.
- The star and its hint follow the recipe's name. The name is shortened so that they never reach the "Inventory" label.
- The star is a character that the default font and Unifont both have, so there is no image for it.

Controller input is in `ConsoleCraftingController`, a Controlify `ScreenProcessor` that `ControlifyIntegration` registers for the console screen. It calls the same package-private actions as the keyboard. Behaviors to keep:

- Use bindings, never fixed buttons, so that remapped buttons and their icons stay correct. Use Controlify's own GUI bindings where one is free. All of them are in use here, so favorites has a binding of this mod (`ControlifyIntegration.favorite`), with the right stick press as its default.
- The screen overrides `setInitialFocus` to do nothing. Otherwise Controlify or the keyboard would give a button the focus, which competes with the selected recipe.
- Buttons act on the press, not on the release like most Controlify screens, so that a button held since before the screen opened does nothing. A switch of input while it is held must not count as a press either (`rememberPresses`): X can both open this screen and mean Settings on it. Holding A repeats about seven times a second.
- The virtual mouse is off here unless the player turns it on, and then Controlify handles everything except changing tabs. The favorites button is off then, and the star can be clicked.
- The search button starts typing and opens Controlify's keyboard through `tryOpenKeyboard`. A player can switch that keyboard off in Controlify, and then types on a real one.
- Hints for actions without a button of their own go beside the tabs (previous and next tab), beside the search box, beside the star, and between the two bottom buttons (close). Controlify's icons are 16 pixels wide, so at 320x240 only 10 tabs fit between them. The same 10 show without a controller, so that the tabs do not move when the input changes.

The tab editor is `TabEditorScreen`, opened from the settings. `tabs/TabEditor` holds what is selected, what is carried and where it would go, so that it can be unit tested; `TabOptionsScreen` and `NewTabScreen` change the tab itself, and `TabEditorController` is its Controlify processor. `TabPanel` draws the panel, tabs and row for both this and the crafting screen. Behaviors to keep:

- Four buttons do everything, and their meaning depends on whether something is carried. Label, hint and action must always change together (`showState`).
- What is carried stays in the draft until it is put down, so putting it back, a reload or leaving cannot lose it.
- After every change of meaning, held keys and buttons do nothing until released. Holding Enter or A must never take and put down in turns.
- Before acting, ask `isSameAsBefore()`: a `/reload` can change the tabs while the editor is open. The draft keeps its edits.
- Selection is by item, not by recipe, because tab files name items.
- Tabs without slots exist only here. `TabSelection` must therefore allow them, but `ClientTabs.current()` never has any.
- From an automatic tab, and into `my_favorites`, it is always a copy (`TabEditor.OnlyCopy`), and the screen says so.
- Only `save()` writes. Closing in any other way, such as by death, a nether portal or a lost connection, must not.
- A conflict never overwrites: the player starts again from the files or keeps editing.
- Messages have three lines at 320x240. Shorten names from files with `TabTexts.shortName`.

All screens that can lie over an open table extend `OverTableScreen`: they do not pause the game then, close when the table does, and ignore keys held since before they opened. `QuestionScreen` asks; its last answer is the one for Esc and B, so that one must be harmless.

The settings are in `src/main/.../settings/`: `Settings` reads and writes `config/consolecrafting/settings.json`. It sits in common code only so that it can be unit tested; only the client may use it, through `ConsoleCraftingClient.settings()`. `SettingsScreen` opens from a button on the console screen, a key that is unbound by default (`SettingsKey`), and Mod Menu. Behaviors to keep:

- When off, `CraftingScreenSwap` leaves the vanilla screen alone, with nothing added to it, and the crafting key opens the inventory.
- A settings file that cannot be read gives the defaults and a log warning, and is not overwritten until the player changes a setting.
- Opening the settings over a crafting table keeps the table open on the server. `CraftingScreenSwap.returnTo` checks that it is still open before showing it again, as the console screen or as the vanilla grid. Without a table, switching off leads to the inventory.

Known gaps: a mod that keeps an item's contents on the server and nothing on the item itself cannot be detected, so such a container can be used up while full. Decorations such as armor trims, dyes, banner patterns and lore do not protect an item, and neither does being a filled map.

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
- Recipes that no tab except `my_favorites` lists go to an automatic tab named after their mod, so nothing becomes uncraftable.
- A file with an error is skipped and logged. The tab it would have replaced stays; otherwise its recipes fall back to the automatic tab. If two files share an `id`, the first file name wins, and the other comes into use when that file is removed.
- Items that do not exist are not errors, so one layout works with and without a mod.
- Recipes with no fixed result (e.g. firework variants) are left out, because the server rejects them.

## Build order

1. Fabric 1.21.1 project and dev environment with Cobblemon (done)
2. One recipe crafted through a server-checked request (done)
3. Tabs from config files, plus automatic mod tabs (done)
4. Screen with variants and missing-ingredient display (done)
5. Settings menu with the on/off switch (done)
6. Controller navigation (done)
7. Package for friends: install guide (`docs/installing.md`) and release checklist (`docs/release-checklist.md`) (done); v0.1.0 released and tried in Prism (done); playtest with two players by following the checklist (to do)

Stretch goals, in order: search (done), an in-game tab editor that saves to the same config files (done), crafting without a table (done), EMI integration.
