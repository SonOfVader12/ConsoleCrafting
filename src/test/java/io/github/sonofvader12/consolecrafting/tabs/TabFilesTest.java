package io.github.sonofvader12.consolecrafting.tabs;

import static io.github.sonofvader12.consolecrafting.tabs.TabTestFiles.changed;
import static io.github.sonofvader12.consolecrafting.tabs.TabTestFiles.snapshot;
import static io.github.sonofvader12.consolecrafting.tabs.TabTestFiles.tab;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** What saving, resetting and hiding do to the files. */
class TabFilesTest {
	private static final ResourceLocation STICK = ResourceLocation.parse("stick");

	@TempDir
	Path config;
	private Path tabs;
	private Path backups;

	/** Fails from the given step on, counted from 0, until it is repaired. Works alike on every system. */
	private static final class FailingDisk implements TabFiles.Disk {
		private int stepsLeft;
		private final List<String> steps = new ArrayList<>();

		private FailingDisk(int stepsLeft) {
			this.stepsLeft = stepsLeft;
		}

		@Override
		public void move(Path from, Path to, boolean replace) throws IOException {
			step(to);
			TabFiles.Disk.super.move(from, to, replace);
		}

		@Override
		public void delete(Path file) throws IOException {
			step(file);
			TabFiles.Disk.super.delete(file);
		}

		private void step(Path file) throws IOException {
			if (stepsLeft-- <= 0) {
				throw new IOException("the disk is full");
			}
			steps.add(file.getFileName().toString());
		}
	}

	@BeforeEach
	void makeFolder() throws IOException {
		tabs = Files.createDirectory(config.resolve("tabs"));
		backups = config.resolve("tabs-backup");
	}

	@Test
	void onlyChangedTabsAreWrittenAndUnusableFilesStayByteForByte() throws IOException {
		Files.writeString(tabs.resolve("My own name.JSON"), "{\"id\":\"one\",\"name\":\"1\",\"icon\":\"stick\",\"order\":1,\"groups\":[[\"a\"],[\"b\"]],\"note\":\"é\"}");
		TabTestFiles.write(tabs, "two.json", tab("two", 2, "c"));
		TabTestFiles.write(tabs, "zz_duplicate.json", tab("one", 2, "c"));
		Files.writeString(tabs.resolve("broken.json"), "{ \"id\": \"three\", ");
		Files.write(tabs.resolve("latin.json"), "{\"name\": \"é\"}".getBytes(StandardCharsets.ISO_8859_1));
		Files.writeString(tabs.resolve("notes.txt"), "mine");
		Files.createDirectory(tabs.resolve("folder.json"));
		Map<String, String> before = snapshot(config);
		TabDraft draft = draft(tab("one", 1, "x"), tab("three", 3, "d e"), tab("four", 4, "f"));

		assertEquals(new SaveResult.Saved(List.of(), List.of()), draft.save());
		assertEquals(before, snapshot(config));
		draft.move(slot("one", 0), place("one", 1));
		assertEquals(new SaveResult.Saved(List.of("one"), List.of()), draft.save());
		assertEquals(List.of("tabs/My own name.JSON"), changed(before, snapshot(config)));
		assertTrue(Files.readString(tabs.resolve("My own name.JSON")).contains("\"note\": \"é\""));
		assertFalse(draft.hasChanges());

		before = snapshot(config);
		draft.move(slot("three", 0), place("four", 0));
		assertEquals(new SaveResult.Saved(List.of("four", "three"), List.of()), draft.save());
		assertEquals(List.of("tabs/four.json", "tabs/three.json"), changed(before, snapshot(config)));

		before = snapshot(config);
		draft.copy(slot("three", 0), place("four", 0));
		assertEquals(new SaveResult.Saved(List.of("four"), List.of()), draft.save());
		assertEquals(List.of("tabs/four.json"), changed(before, snapshot(config)));
		assertEquals(draft.layout().tabs().stream().sorted(TabLayout.ORDER).toList(),
				draft(tab("one", 1, "x"), tab("three", 3, "d e"), tab("four", 4, "f")).tabs(), "a new draft reads what was saved");
		assertEquals(List.of("broken.json", "latin.json", "zz_duplicate.json"), draft.skippedFiles().stream().map(TabFolder.Skipped::fileName).toList());
	}

	@Test
	void anEditUndoneByHandWritesNothing() throws IOException {
		TabTestFiles.write(tabs, "one.json", tab("one", 1, "a b"));
		Map<String, String> before = snapshot(config);
		TabDraft draft = draft(tab("two", 2, "c"));

		for (String id : List.of("one", "two")) {
			draft.rename(id, "Other");
			draft.rename(id, "Tab " + id);
		}
		draft.move(slot("one", 0), place("two", 0));
		draft.move(slot("two", 0), place("one", 0));
		assertEquals(new SaveResult.Saved(List.of(), List.of()), draft.save());
		assertEquals(before, snapshot(config));
	}

	@Test
	void takenReservedAndOddNamesGetAnotherFile() throws IOException {
		Files.writeString(tabs.resolve("broken.json"), "{");
		TabTestFiles.write(tabs, "other.json", tab("something_else", 1, "a"));
		Files.createDirectory(tabs.resolve("folder.json"));
		Files.writeString(tabs.resolve("CASE.json"), "{");
		Files.writeString(tabs.resolve("tab_con.json"), "{");
		List<String> ids = List.of("broken", "other", "folder", "case", "con", "nul.txt", "com1", "lpt9.a.b", "dots..", ".", "-", "console", "x".repeat(64));
		Map<String, String> before = snapshot(config);
		TabDraft draft = draft(ids.stream().map(id -> tab(id, 1, "a")).toArray(TabDefinition[]::new));
		ids.forEach(id -> assertEquals(EditResult.DONE, draft.rename(id, "New")));

		SaveResult.Saved saved = assertInstanceOf(SaveResult.Saved.class, draft.save());

		assertEquals(ids.stream().sorted().toList(), saved.tabs());
		assertEquals(List.of("tabs/-.json", "tabs/..json", "tabs/broken_2.json", "tabs/case_2.json", "tabs/console.json", "tabs/dots...json",
				"tabs/folder_2.json", "tabs/other_2.json", "tabs/tab_com1.json", "tabs/tab_con_2.json", "tabs/tab_lpt9.a.b.json",
				"tabs/tab_nul.txt.json", "tabs/" + "x".repeat(64) + ".json"), changed(before, snapshot(config)));
		TabFolder read = TabFolder.read(tabs);
		ids.forEach(id -> assertEquals("New", read.file(id).orElseThrow().tab().name()));
	}

	@Test
	void filesThatChangedMeanwhileStopEverything() throws IOException {
		TabTestFiles.write(tabs, "one.json", tab("one", 1, "a b"));
		TabTestFiles.write(tabs, "two.json", tab("two", 2, "c"));

		assertConflict("two.json", SaveResult.Cause.CHANGED, () -> TabTestFiles.write(tabs, "two.json", tab("two", 2, "d")));
		assertConflict("two.json", SaveResult.Cause.CHANGED, () -> Files.writeString(tabs.resolve("two.json"), "{"));
		assertConflict("two.json", SaveResult.Cause.GONE, () -> Files.delete(tabs.resolve("two.json")));
		assertConflict("three.json", SaveResult.Cause.TAKEN, () -> Files.writeString(tabs.resolve("three.json"), "{"));
		assertConflict("three.json", SaveResult.Cause.TAKEN, () -> Files.createDirectory(tabs.resolve("three.json")));
		assertConflict("new.json", SaveResult.Cause.TAKEN, () -> TabTestFiles.write(tabs, "new.json", tab("three", 2, "d")));
		assertConflict("a_first.json", SaveResult.Cause.TAKEN, () -> TabTestFiles.write(tabs, "a_first.json", tab("one", 2, "d")));
	}

	private interface Meddling {
		void run() throws IOException;
	}

	/** Edits three tabs, lets another program do something, and expects that saving touches nothing. Then cleans up. */
	private void assertConflict(String fileName, SaveResult.Cause cause, Meddling meddling) throws IOException {
		Map<String, String> original = snapshot(tabs);
		TabDraft draft = draft(tab("three", 3, "e"));
		draft.rename("one", "New");
		draft.resetTab("two");
		draft.rename("three", "New");
		meddling.run();
		Map<String, String> before = snapshot(config);

		assertEquals(new SaveResult.Conflict(fileName, cause), draft.save());
		assertEquals(List.of(), changed(before, snapshot(config)));
		assertTrue(draft.hasChanges());

		for (String name : changed(original, snapshot(tabs))) {
			Files.deleteIfExists(tabs.resolve(name));
			if (original.containsKey(name)) {
				Files.write(tabs.resolve(name), original.get(name).getBytes(StandardCharsets.ISO_8859_1));
			}
		}
	}

	/** Between the first check of all files and the moment one is replaced. */
	@Test
	void aFileThatChangesDuringTheSaveIsNotOverwritten() throws IOException {
		TabTestFiles.write(tabs, "a.json", tab("a", 1, "x"));
		TabTestFiles.write(tabs, "b.json", tab("b", 2, "y"));
		TabDraft draft = draft(new TabFiles.Disk() {
			@Override
			public void move(Path from, Path to, boolean replace) throws IOException {
				TabFiles.Disk.super.move(from, to, replace);
				Files.writeString(tabs.resolve("b.json"), "changed just now");
			}
		});
		draft.rename("a", "New");
		draft.rename("b", "New");

		SaveResult.Failed failed = assertInstanceOf(SaveResult.Failed.class, draft.save());

		assertEquals(List.of("a"), failed.saved());
		assertEquals("b.json", failed.fileName());
		assertEquals("changed just now", Files.readString(tabs.resolve("b.json")));
		assertEquals(List.of("a.json", "b.json"), TabFolder.read(tabs).names());
	}

	@Test
	void aFailureHalfwayIsReportedAndSavingAgainFinishes() throws IOException {
		TabTestFiles.write(tabs, "gone.json", tab("gone", 1, "x"));
		TabTestFiles.write(tabs, "s.json", tab("s", 1, "a b"));
		for (int steps = 0; steps < 3; steps++) {
			FailingDisk disk = new FailingDisk(steps);
			Map<String, String> before = snapshot(config);
			TabDraft draft = draft(disk, tab("t", 2, "c"));
			draft.move(slot("s", 0), place("t", 0));
			draft.resetTab("gone");

			SaveResult.Failed failed = assertInstanceOf(SaveResult.Failed.class, draft.save());

			assertEquals(List.of("t", "gone", "s").subList(0, steps), failed.saved(), "the tab that gets the item goes first");
			assertTrue(failed.problem().contains("the disk is full"));
			assertTrue(TabFolder.read(tabs).names().stream().noneMatch(name -> name.endsWith(".tmp")));
			assertEquals(steps == 2 ? 1 : 0, backupNames().size(), "a backup of a file that is still there is taken back");
			assertEquals(steps, changed(before, snapshot(config)).stream().filter(name -> name.startsWith("tabs/")).count());
			assertTrue(draft.hasChanges());

			disk.stepsLeft = 99;
			SaveResult.Saved saved = assertInstanceOf(SaveResult.Saved.class, draft.save());
			assertEquals(3 - steps, saved.tabs().size());
			assertFalse(draft.hasChanges());
			assertEquals(List.of("s.json", "t.json"), TabFolder.read(tabs).names());
			assertEquals("b", TabTestFiles.describe(TabFolder.read(tabs).file("s").orElseThrow().tab().groups()));

			Files.delete(tabs.resolve("t.json"));
			Files.delete(backups.resolve(backupNames().getFirst()));
			TabTestFiles.write(tabs, "gone.json", tab("gone", 1, "x"));
			TabTestFiles.write(tabs, "s.json", tab("s", 1, "a b"));
		}
	}

	@Test
	void resetDeleteAndHideKeepABackupAndOrdinaryEditsDoNot() throws IOException {
		TabTestFiles.write(tabs, "reset.json", tab("reset", 1, "a"));
		TabTestFiles.write(tabs, "own.json", tab("own", 2, "b"));
		TabTestFiles.write(tabs, "hide.json", tab("hide", 3, "c"));
		TabTestFiles.write(tabs, "edit.json", tab("edit", 4, "d"));
		TabTestFiles.write(tabs, "reset_and_edit.json", tab("reset_and_edit", 5, "e"));
		Map<String, String> before = snapshot(tabs);
		TabDraft draft = draft(tab("reset", 1, "x"), tab("server", 9, "y"), tab("reset_and_edit", 1, "z"));
		draft.resetTab("reset");
		draft.resetTab("own");
		draft.hideTab("hide");
		draft.hideTab("server");
		draft.rename("edit", "New");
		draft.resetTab("reset_and_edit");
		draft.rename("reset_and_edit", "New");

		assertInstanceOf(SaveResult.Saved.class, draft.save());

		assertEquals(List.of("edit.json", "hide.json", "reset_and_edit.json", "server.json"), TabFolder.read(tabs).names());
		assertEquals(List.of(), TabFolder.read(tabs).file("hide").orElseThrow().tab().groups());
		assertEquals("z", TabTestFiles.describe(TabFolder.read(tabs).file("reset_and_edit").orElseThrow().tab().groups()));
		List<String> kept = backupNames();
		assertEquals(4, kept.size(), kept.toString());
		for (String id : List.of("hide", "own", "reset", "reset_and_edit")) {
			String name = kept.stream().filter(file -> file.matches(id + "-\\d{8}-\\d{6}\\.json")).findFirst().orElseThrow();
			assertEquals(before.get(id + ".json"), snapshot(backups).get(name));
		}
		assertFalse(draft.hasChanges());
		assertEquals("x", TabTestFiles.describe(draft.tab("reset").orElseThrow().groups()));
	}

	@Test
	void aFileThatOnlyRepeatsTheBaseCanBeResetToo() throws IOException {
		TabTestFiles.write(tabs, "t.json", tab("t", 1, "a"));
		TabDraft draft = draft(tab("t", 1, "a"));

		assertTrue(draft.canReset("t"));
		assertEquals(EditResult.DONE, draft.resetTab("t"));
		draft.save();
		assertEquals(List.of(), TabFolder.read(tabs).names());
		assertFalse(draft.canReset("t"));
	}

	@Test
	void backupsNeverReplaceEachOther() throws IOException {
		String longName = "n".repeat(200) + ".json";
		for (int round = 0; round < 5; round++) {
			TabTestFiles.write(tabs, "t.json", tab("t", round, "a"));
			TabTestFiles.write(tabs, longName, tab("long", round, "a"));
			TabDraft draft = draft();
			draft.resetTab("t");
			draft.resetTab("long");
			assertInstanceOf(SaveResult.Saved.class, draft.save());
		}
		assertEquals(10, backupNames().size());
		assertEquals(10, snapshot(backups).values().stream().distinct().count() - 1, "every version is there, and the folder itself");
	}

	@Test
	void withoutABackupNothingIsTouched() throws IOException {
		TabTestFiles.write(tabs, "t.json", tab("t", 1, "a"));
		TabTestFiles.write(tabs, "u.json", tab("u", 1, "a"));
		Files.writeString(backups, "a file where the folder should be");
		Map<String, String> before = snapshot(config);
		TabDraft draft = draft();
		draft.resetTab("t");
		draft.rename("u", "New");

		SaveResult.Failed failed = assertInstanceOf(SaveResult.Failed.class, draft.save());

		assertEquals(List.of(), failed.saved());
		assertEquals("t.json", failed.fileName());
		assertEquals(before, snapshot(config));
		ResetEverythingResult reset = TabFiles.resetEverything(tabs);
		assertTrue(reset.problem().isPresent());
		assertEquals(List.of("t.json", "u.json"), reset.left());
		assertEquals(before, snapshot(config));
	}

	@Test
	void resettingATabWithADuplicateSaysThatTheDuplicateTakesOver() throws IOException {
		TabTestFiles.write(tabs, "a.json", tab("t", 1, "a"));
		TabTestFiles.write(tabs, "b.json", tab("t", 1, "b"));
		TabDraft draft = draft(tab("t", 1, "x"));
		String duplicate = Files.readString(tabs.resolve("b.json"));

		assertEquals(List.of("b.json"), draft.duplicatesOf("t"));
		draft.resetTab("t");
		assertEquals(new SaveResult.Saved(List.of("t"), List.of("b.json")), draft.save());
		assertEquals(duplicate, Files.readString(tabs.resolve("b.json")));
		assertEquals("b", TabTestFiles.describe(draft.tab("t").orElseThrow().groups()));
		assertFalse(draft.hasChanges());
		assertEquals(List.of(), draft.duplicatesOf("t"));
		draft.resetTab("t");
		assertEquals(new SaveResult.Saved(List.of("t"), List.of()), draft.save());
		assertEquals(List.of(), TabFolder.read(tabs).names());
	}

	@Test
	void resetEverythingMovesReadableTabsAndLeavesTheRest() throws IOException {
		TabTestFiles.write(tabs, "a.json", tab("t", 1, "a"));
		TabTestFiles.write(tabs, "b.json", tab("t", 1, "b"));
		TabTestFiles.write(tabs, "favorites.json", tab("my_favorites", 1, "b"));
		Files.writeString(tabs.resolve("broken.json"), "{");
		Files.writeString(tabs.resolve("notes.txt"), "mine");
		Map<String, String> before = snapshot(tabs);

		ResetEverythingResult result = TabFiles.resetEverything(tabs);

		assertEquals(List.of("b.json", "a.json", "favorites.json"), result.moved());
		assertEquals(List.of("broken.json", "notes.txt"), result.left());
		assertTrue(result.problem().isEmpty());
		Map<String, String> backup = snapshot(result.backup().orElseThrow());
		assertEquals(backups, result.backup().get().getParent());
		assertEquals(4, backup.size());
		result.moved().forEach(name -> assertEquals(before.get(name), backup.get(name)));
		assertEquals("{", Files.readString(tabs.resolve("broken.json")));

		Map<String, String> after = snapshot(config);
		assertEquals(new ResetEverythingResult(List.of(), List.of("broken.json", "notes.txt"), Optional.empty(), Optional.empty()),
				TabFiles.resetEverything(tabs));
		assertEquals(after, snapshot(config));
		TabTestFiles.write(tabs, "a.json", tab("t", 1, "a"));
		assertFalse(TabFiles.resetEverything(tabs).backup().equals(result.backup()), "a folder of its own each time");
		assertEquals(List.of(), TabFiles.resetEverything(config.resolve("absent")).left());
	}

	@Test
	void resetEverythingThatStopsHalfwayLosesNothingAndPutsNoDuplicateInUse() throws IOException {
		TabTestFiles.write(tabs, "a.json", tab("t", 1, "a"));
		TabTestFiles.write(tabs, "b.json", tab("t", 1, "b"));

		ResetEverythingResult result = new TabFiles(tabs, new FailingDisk(1)).resetEverything();

		assertEquals(List.of("b.json"), result.moved());
		assertEquals(List.of("a.json"), result.left());
		assertTrue(result.problem().orElseThrow().contains("the disk is full"));
		assertEquals(2, TabFolder.read(result.backup().orElseThrow()).names().size());
	}

	@Test
	void linksStayLinks() throws IOException {
		Path elsewhere = Files.createDirectory(config.resolve("elsewhere"));
		TabTestFiles.write(elsewhere, "real.json", tab("t", 1, "a"));
		try {
			Files.createSymbolicLink(tabs.resolve("link.json"), Path.of("..", "elsewhere", "real.json"));
			Files.createSymbolicLink(tabs.resolve("u.json"), Path.of("nowhere"));
		} catch (IOException | UnsupportedOperationException e) {
			Assumptions.abort("This system does not let tests make links: " + e);
		}
		TabDraft draft = draft(tab("u", 2, "b"));
		draft.rename("t", "New");
		draft.rename("u", "New");

		assertInstanceOf(SaveResult.Saved.class, draft.save());

		assertTrue(Files.isSymbolicLink(tabs.resolve("link.json")));
		assertEquals("New", TabParser.parse(Files.readString(elsewhere.resolve("real.json"))).name());
		assertTrue(Files.isSymbolicLink(tabs.resolve("u.json")), "a link that leads nowhere is a taken name");
		assertEquals(List.of("link.json", "u.json", "u_2.json"), TabFolder.read(tabs).names());
		assertEquals(List.of("real.json"), TabFolder.read(elsewhere).names());

		draft.resetTab("t");
		assertInstanceOf(SaveResult.Saved.class, draft.save());
		assertTrue(Files.exists(elsewhere.resolve("real.json")), "only the link goes");
		assertEquals(1, backupNames().size());
	}

	@Test
	void theFirstSaveMakesTheFolder() throws IOException {
		Files.delete(tabs);
		TabDraft draft = draft();
		draft.newTab("Poké 'Balls' <3", STICK);

		assertEquals(new SaveResult.Saved(List.of("my_poke_balls_3"), List.of()), draft.save());
		assertTrue(Files.readString(tabs.resolve("my_poke_balls_3.json")).contains("\"Poké 'Balls' <3\""));
	}

	/** Cleans up nothing that was there before it. */
	@Test
	void aTemporaryFileOfSomeoneElseStays() throws IOException {
		TabTestFiles.write(tabs, "t.json", tab("t", 1, "a"));
		Files.writeString(tabs.resolve("t.json.tmp"), "not ours");
		TabDraft draft = draft();
		draft.rename("t", "New");

		assertInstanceOf(SaveResult.Saved.class, draft.save());
		assertEquals("not ours", Files.readString(tabs.resolve("t.json.tmp")));
		assertEquals(List.of("t.json", "t.json.tmp"), TabFolder.read(tabs).names());
	}

	private List<String> backupNames() {
		return TabFolder.read(backups).names();
	}

	private TabDraft draft(TabDefinition... base) {
		return draft(new TabFiles.Disk() {
		}, base);
	}

	private TabDraft draft(TabFiles.Disk disk, TabDefinition... base) {
		return new TabDraft(new TabLayout(List.of(base)), TabFolder.read(tabs), item -> true, new TabFiles(tabs, disk));
	}

	private static TabDraft.Slot slot(String tab, int slot) {
		return new TabDraft.Slot(tab, slot);
	}

	private static TabDraft.Place place(String tab, int position) {
		return new TabDraft.Place(tab, position);
	}
}
