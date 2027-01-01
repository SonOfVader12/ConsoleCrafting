# Release checklist

For the owner. Work from top to bottom and stop at the first thing that fails. Commands are for PowerShell in the project folder.

## 1. Build

- [ ] Raise `version` in `gradle.properties`. Never hand out two different files with the same version.
- [ ] If Minecraft, Fabric Loader, Fabric API or an optional mod changed version, update the ranges in `src/main/resources/fabric.mod.json` and the table in [installing.md](installing.md).
- [ ] Commit, so that the release matches a commit. This should print nothing:

  ```powershell
  git status --short
  ```

- [ ] Build from scratch and run every test. `clean` deletes the whole `build` folder, so move anything you want to keep out of it first.

  ```powershell
  .\gradlew.bat clean build
  ```

  It must end with `BUILD SUCCESSFUL`, and `All ... required tests passed` must appear above that.

## 2. Check the jar

Share `build\libs\consolecrafting-<version>.jar`, never the `-sources` one.

- [ ] Look inside (put in your version):

  ```powershell
  $jar = 'build\libs\consolecrafting-0.1.0.jar'
  jar tf $jar
  Get-FileHash $jar
  ```

  Expect `fabric.mod.json`, `LICENSE_consolecrafting`, `consolecrafting.client.mixins.json`, the default tabs, the language file and classes under `io/github/sonofvader12/consolecrafting/`. There must be no `gametest` and no other `.jar` files. A missing refmap is normal.
- [ ] Keep the hash. It shows later whether someone has the same file.
- [ ] Keep the previous release's jar somewhere outside `build`, for rolling back.

## 3. Try it in a real launcher

- [ ] With only Fabric API and this jar: the game starts, and a crafting table in a singleplayer world shows the tabs. Craft something.
- [ ] With the mods your friends will use (Cobblemon, and Controlify or Mod Menu if anyone has them): the same.

## 4. Update the server, then the players

- [ ] Tell players when it happens, and stop the server.
- [ ] Back up the world, `mods` and `config` folders to somewhere outside the server folder.
- [ ] Replace the old jar in the server's `mods` folder, and start the server.
- [ ] The log says `Console Crafting loaded` and has no new errors or `Skipped tab file` warnings.
- [ ] Send players the jar and [installing.md](installing.md). Nothing warns about different versions, so make sure everyone has updated.

## 5. Smoke test with two players

Both online at once, each at a crafting table:

- [ ] Each crafts something. Ingredients go down and the result arrives once, also after leaving and rejoining.
- [ ] Both craft at the same time, also at the same table.
- [ ] Hold Enter until the ingredients run out. The total adds up.
- [ ] Fill an inventory completely and craft something that doesn't fit. Nothing is used up, and the screen says the inventory is full.
- [ ] "Regular grid" opens the normal grid and it works.
- [ ] Run `/reload` while the other player has the screen open. The screen and the selected recipe stay.
- [ ] If anyone uses a controller: change recipe, variant and tab, craft, and close.

If items appear or vanish, stop and roll back.

## 6. Tag and push, when you choose to

This makes the release public on GitHub, so do it only once the smoke test passes.

```powershell
git tag v0.1.0
git push origin HEAD
git push origin v0.1.0
```

## Rolling back

1. Stop the server.
2. Put the previous jar back in its `mods` folder and remove the new one. To go without the mod, just remove it.
3. Start the server, and have players do the same.

The mod stores nothing in the world, so the world backup is only needed if items were lost or duplicated. Restoring it also undoes everything else players did since.

## Not tested yet

Remove a line once you have tried it.

- Two players online at once
- Logging in with `online-mode=true`
- A server on another machine, or a connection that loses packets
- A proxy such as Velocity
- A controller on a dedicated server
- Controllers other than an Xbox one, and remapped buttons
- The narrator
- Different versions of this mod on the server and a player
- Legacy4J together with this mod
- Newer versions of Fabric Loader, Fabric API or the optional mods than those in [installing.md](installing.md)
