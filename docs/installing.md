# Installing Console Crafting

Put the mod in the `mods` folder on the server **and** in every player's game. Everyone must use the same version of it.

## What goes where

These are the versions it was tested with. Newer ones are allowed unless the table says "exactly", but are untested.

| | Server | Players | Tested version |
| --- | --- | --- | --- |
| Minecraft Java | Required | Everyone | exactly 1.21.1 |
| Java | Required | Everyone (most launchers include it) | 21. Cobblemon 1.8.4 accepts only 21, not newer |
| Fabric Loader | Required | Everyone | 0.20.1, the oldest allowed |
| [Fabric API](https://modrinth.com/mod/fabric-api) | Required | Everyone | 0.116.19+1.21.1, the oldest allowed |
| Console Crafting | Required | Everyone | The same file everywhere |
| [Cobblemon](https://modrinth.com/mod/cobblemon) | Only on a Cobblemon server | Everyone on that server | 1.8.4 for Fabric 1.21.1 |
| [Controlify](https://modrinth.com/mod/controlify) | Not needed | Only to play with a controller | 3.0.1+lts for Fabric 1.21.1 |
| [Mod Menu](https://modrinth.com/mod/modmenu) | Not needed | Optional, adds a settings button to the mod list | 11.0.5 |

Get the builds for **Fabric** and **1.21.1**. You don't need to install these yourself:

- Cobblemon contains Fabric Language Kotlin and its other libraries. It needs nothing else but Fabric API.
- Controlify contains YetAnotherConfigLib (YACL), and Mod Menu contains Text Placeholder API. If your launcher adds them as separate files, that is fine: YACL 3.8.2 and Text Placeholder API 2.4.2 were tested that way.

## Players

1. In your launcher, make or pick a Minecraft **1.21.1** setup with **Fabric Loader 0.20.1 or newer**.
2. Close the game.
3. Put the Fabric API file and `consolecrafting-<version>.jar` in the setup's `mods` folder. For a Cobblemon server, add Cobblemon too.
4. Add Controlify or Mod Menu if you want them.
5. Start the game, join the server and open a crafting table. You should see tabs instead of the 3x3 grid.

Don't unzip the `.jar` files. If you are given a file ending in `-sources.jar`, it is the wrong one.

To craft small recipes without a table, [choose a key for it](../README.md#crafting-without-a-table).

## Server

1. Stop the server and back it up.
2. Check that it runs Minecraft 1.21.1 with Fabric Loader 0.20.1 or newer.
3. Put the Fabric API file and `consolecrafting-<version>.jar` in the server's `mods` folder.
4. Start the server. The log should say `Console Crafting loaded`.

### Your own tabs (optional)

The mod has built-in tabs, so you can skip this. To change them for everyone, create the folder `config/consolecrafting/tabs/` on the server and add one `.json` file per tab; the [README](../README.md#custom-tab-files) shows the format. Run `/reload` afterwards. Players get the server's tabs by themselves and don't need to copy any files.

You can also make the tabs in the game: [edit them](../README.md#editing-tabs-in-the-game) in singleplayer, then copy the files from `config/consolecrafting/tabs/` in your game folder to the same folder on the server. Leave out `my_favorites.json`, which the server ignores.

Each player can edit the tabs for themselves. Their versions win over the server's, so they don't see later changes to those tabs until they reset them.

## If only one side has the mod

| Situation | What happens |
| --- | --- |
| The server has it, a player doesn't | The player can join and gets the regular crafting grid |
| A player has it, the server doesn't | The player can join and gets the regular crafting grid |
| Both have it, in different versions | Mostly untested, and nothing warns you. Use the same version |
| The server's version is too old for crafting without a table | The Open Crafting key opens the inventory. Crafting tables work as before |

## Updating

1. Stop the server and close the game.
2. In each `mods` folder, delete the old `consolecrafting` file and put in the new one. Don't keep both.
3. Start the server, then the game.

Your settings and tab files are in `config/consolecrafting/` and stay.

## Uninstalling

Close the game or stop the server, then delete the `consolecrafting` file from `mods`. You can also delete `config/consolecrafting/`. The mod adds no items or blocks, so worlds are not affected.

To get the regular grid back without uninstalling, switch off "Console crafting screen" in the mod's [settings](../README.md#settings). It only affects you.

## Problems

| Problem | What to do |
| --- | --- |
| "Incompatible mods found!" when starting | Read the lines below it: they name what is missing or too old. Usually it is Fabric API, Fabric Loader or the Minecraft version |
| It says to install `fabric-api` | Put Fabric API 0.116.19+1.21.1 or a newer 1.21.1 build in `mods`. Fabric Loader alone is not enough |
| It says the Minecraft version is wrong | Use exactly 1.21.1. Versions such as 1.21.4 don't work |
| The crafting table still shows the regular grid | Check that the mod is on the server too, and that "Console crafting screen" is on in its settings |
| It says the Java version is wrong | Use Java 21. This mod alone also allows newer, but Cobblemon 1.8.4 doesn't |
| You have Legacy4J | It also replaces the crafting screen, so the two may conflict. This is untested. Remove one of them |
| The log has an error about `AbstractRecipeBookScreenMixin` from `controlify` | It comes from Controlify, also without this mod. The game still starts and the console screen still opens |

Still stuck? Send the server owner the file `logs/latest.log` from your game folder.
