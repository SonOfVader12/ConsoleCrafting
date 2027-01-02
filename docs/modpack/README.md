# Example: E and X open crafting

Files for a modpack in which these open the console crafting screen, also without a crafting table:

| | Opens crafting | Opens the inventory |
| --- | --- | --- |
| Keyboard | E | I |
| Controller (Xbox names) | X | Y, as always in Controlify |

Swapping hands comes off X, and then has no button of its own. It stays in Controlify's radial menu, and on F on the keyboard.

## What to copy

Copy these into the pack, next to its `mods` folder:

- `options.txt` has only the lines this needs, and Minecraft uses its defaults for the rest. Keep the `version` line, which stands for 1.21.1: without it, the game ignored the whole file.
- `resourcepacks/console-crafting-controls/` changes two of Controlify's default buttons and nothing else. Without Controlify it does nothing.

If your pack already has an `options.txt`, don't replace it. Change these lines in it instead:

```
key_key.consolecrafting.crafting:key.keyboard.e
key_key.inventory:key.keyboard.i
resourcePacks:["fabric","file/console-crafting-controls"]
```

The last line switches the resource pack on. The order matters: with the pack before `"fabric"`, or without `"fabric"`, Controlify's own defaults win and X also keeps swapping hands. If you have other resource packs in that line, leave them there and put this one last.

## packwiz

Run `packwiz refresh` after copying. Then set `preserve = true` for `options.txt` in `index.toml`:

```toml
[[files]]
file = "options.txt"
hash = "..."
preserve = true
```

packwiz documents this as: the file is not overwritten if it already exists. Without it, every update of the pack would undo the players' own options. This part was not tried out.

## Players who already have an options.txt

They keep their own file, so neither the keys nor the resource pack change for them. They do this once by hand:

1. Options > Controls > Key Binds: set "Open/Close Inventory" to I, and "Open Crafting" under Console Crafting to E.
2. For a controller: Options > Resource Packs, and move "console-crafting-controls" to the top of the right side. Or set both buttons in Controlify's settings.

Buttons that a player has changed in Controlify stay as they are. The pack only changes the defaults.

## Good to know

- If the console screen can't open, for example on a server without the mod or when it is switched off, E and X open the normal inventory. E doesn't close that one: use I or Esc.
- On a crafting table's screen, E closes it too, and I still does.

## What was tested

In a development game with Minecraft 1.21.1, Fabric API 0.116.19, Controlify 3.0.1 and Cobblemon 1.8.4, started with these two items and a made-up controller instead of a real one:

| Player | Result |
| --- | --- |
| New | E and X open crafting, I opens the inventory, X no longer swaps hands. Every other key and button that was checked kept its default |
| Used Controlify before, without changes | The same |
| Had put jump and swap hands on other buttons | Both stay there, and X opens crafting |
| Had put Open Crafting on another button | It stays there. X does nothing, because swapping hands is off it |

Not tested: packwiz itself, a launcher such as Prism, a real controller, controllers for which Controlify has defaults of their own (DualSense and Switch), and switching the resource pack on by hand.
