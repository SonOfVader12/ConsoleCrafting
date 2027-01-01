# Release checklist

For the owner. Work from top to bottom and stop at the first thing that fails. Commands are for PowerShell in the project folder. Put your version in place of `0.2.0`.

Pushing a version tag makes GitHub build and test the mod, and put the jar in a **draft** release that only you can see. Nobody gets it until you press Publish. Players and the server must get the jar from that draft, never one built on your PC: the two differ slightly, so their hashes don't match.

## 1. Prepare the version

- [ ] On a branch, raise `version` in `gradle.properties`. Every release needs a new number, also when it only fixes a bad draft.
- [ ] If Minecraft, Fabric Loader, Fabric API or an optional mod changed version, update the ranges in `src/main/resources/fabric.mod.json` and the table in [installing.md](installing.md).
- [ ] Commit. This should print nothing:

  ```powershell
  git status --short
  ```

- [ ] Build from scratch and run every test. `clean` deletes the whole `build` folder, so move anything you want to keep out of it first.

  ```powershell
  .\gradlew.bat clean build
  ```

  It must end with `BUILD SUCCESSFUL`, and `All ... required tests passed` must appear above that.
- [ ] Look inside the jar:

  ```powershell
  jar tf build\libs\consolecrafting-0.2.0.jar
  ```

  Expect `fabric.mod.json`, `LICENSE_consolecrafting`, `consolecrafting.client.mixins.json`, the default tabs, the language file and classes under `io/github/sonofvader12/consolecrafting/`. There must be no `gametest` and no other `.jar` files. A missing refmap is normal.
- [ ] Open a pull request, wait for its Build check to pass, and merge it into main.

## 2. Tag it

The tag must be `v` plus the version, on a commit that is in main.

- [ ] Get the merged main and check that it has the new version:

  ```powershell
  git switch main
  git pull --ff-only
  Select-String '^version=' gradle.properties
  ```

- [ ] Tag it and push only the tag:

  ```powershell
  git tag v0.2.0
  git push origin v0.2.0
  ```

- [ ] On GitHub, open Actions and wait for the Build run of the tag to finish. If it fails, see [If the run fails](#if-the-run-fails).

## 3. Check the draft's jar

- [ ] On GitHub, open Releases and then the draft. It must have exactly one `.jar`, named `consolecrafting-0.2.0.jar`. GitHub adds the two "Source code" archives itself; they do no harm.
- [ ] Improve the release notes if you like. Leave the tag and the files as they are.
- [ ] Download the jar and compare its hash with the one on the run's summary page:

  ```powershell
  Get-FileHash "$HOME\Downloads\consolecrafting-0.2.0.jar"
  ```

- [ ] Keep the hash. It shows later whether someone has the same file.
- [ ] Keep the previous release's jar at hand, for rolling back.

## 4. Try that jar in a real launcher

- [ ] With only Fabric API and this jar: the game starts, and a crafting table in a singleplayer world shows the tabs. Craft something.
- [ ] With the mods your friends will use (Cobblemon, and Controlify or Mod Menu if anyone has them): the same.

If something is wrong here or in the next two steps, see [If the draft is bad](#if-the-draft-is-bad).

## 5. Update the server

- [ ] Tell players when it happens, and stop the server.
- [ ] Back up the world, `mods` and `config` folders to somewhere outside the server folder.
- [ ] Replace the old jar in the server's `mods` folder with the draft's jar, and start the server.
- [ ] The log says `Console Crafting loaded` and has no new errors or `Skipped tab file` warnings.
- [ ] Give the same jar to whoever helps with the smoke test. Keep other players off the server until you publish: they still have the old version, and nothing warns about different versions.

## 6. Smoke test with two players

Both online at once, each at a crafting table:

- [ ] Each crafts something. Ingredients go down and the result arrives once, also after leaving and rejoining.
- [ ] Both craft at the same time, also at the same table.
- [ ] Hold Enter until the ingredients run out. The total adds up.
- [ ] Fill an inventory completely and craft something that doesn't fit. Nothing is used up, and the screen says the inventory is full.
- [ ] "Regular grid" opens the normal grid and it works.
- [ ] Run `/reload` while the other player has the screen open. The screen and the selected recipe stay.
- [ ] If anyone uses a controller: change recipe, variant and tab, craft, and close.

If items appear or vanish, stop and roll back.

## 7. Publish

Publishing reaches your friends at their next pack update, because packwiz takes the newest published release, pre-releases included.

- [ ] Once, before your first release this way: consider "Enable release immutability" in the repository's Settings > Releases. GitHub then locks the files and the tag of every release published after that. It is not confirmed that free public repositories have this setting.
- [ ] Open the draft, check once more that it has one `.jar`, and press Publish release.
- [ ] Update the pack, and tell players to update. Send [installing.md](installing.md) to anyone who installs by hand.

Never replace, add or delete a file in a published release. packwiz stores the jar's hash, so a changed file breaks the install. Release a fix as a new version.

## If the run fails

Nothing is published. Open the run to see which step failed.

- **A download failed, or GitHub had a problem:** choose "Re-run failed jobs". If a draft for this tag was already made, delete that draft first, or the run stops again.
- **"does not match version":** the tag has the wrong number. Push the right tag for this version. The number in the wrong tag is used up, so skip it later.
- **"is not in main":** merge the work into main first, with a new version number.
- **The build or a test failed:** the run has a `test-reports` file for 7 days. Fix the problem, and start again from step 1 with a new version number.
- **"already exists":** there is already a release or draft for this tag. If it is published, use a new version number.

## If the draft is bad

Delete the draft, leave its tag, and start again from step 1 with a new version number. Never move a tag or use it again: two different jars would then have the same version. If the server already runs the bad jar, roll it back.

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
