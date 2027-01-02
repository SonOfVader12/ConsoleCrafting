package io.github.sonofvader12.consolecrafting.tabs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The edits themselves. In here, items of the mod "no" are not installed. */
class TabDraftTest {
	private static final ResourceLocation STICK = ResourceLocation.parse("stick");

	@TempDir
	Path folder;

	@Test
	void slotsMoveWithinATabToTheGivenPosition() {
		TabDraft draft = draft(TabTestFiles.tab("t", 1, "a b/b2 c"));

		assertEquals(EditResult.DONE, draft.move(slot("t", 0), place("t", 1)));
		assertEquals("b/b2 a c", groups(draft, "t"));
		assertEquals(EditResult.DONE, draft.move(slot("t", 0), place("t", 99)));
		assertEquals("a c b/b2", groups(draft, "t"));
		assertEquals(EditResult.DONE, draft.move(slot("t", 2), place("t", 0)));
		assertEquals("b/b2 a c", groups(draft, "t"));
		assertEquals(EditResult.UNCHANGED, draft.move(slot("t", 1), place("t", 1)));
		assertTrue(draft.hasChanges());
		assertEquals(EditResult.DONE, draft.move(slot("t", 1), place("t", 0)));
		assertFalse(draft.hasChanges());
	}

	@Test
	void movingToAnotherTabChangesBothAndMovingBackNeither() {
		TabDraft draft = draft(TabTestFiles.tab("s", 1, "no:x a no:y b/no:z no:w"), TabTestFiles.tab("t", 2, "c no:v d"));

		assertEquals(EditResult.DONE, draft.move(slot("s", 1), place("t", 1)));
		assertEquals("no:x a no:y no:w", groups(draft, "s"));
		assertEquals("c no:v b/no:z d", groups(draft, "t"));
		assertTrue(draft.hasChanges());
		assertEquals(EditResult.DONE, draft.move(slot("t", 1), place("s", 1)));
		assertFalse(draft.hasChanges());
		assertEquals("no:x a no:y b/no:z no:w", groups(draft, "s"));
	}

	@Test
	void itemsThatAreNotShownStayInEveryMoveWithinATab() {
		for (int from = 0; from < 3; from++) {
			for (int to = 0; to < 3; to++) {
				TabDraft draft = draft(TabTestFiles.tab("t", 1, "no:1 a/no:2 no:3 b no:4/no:5 c no:6"));
				draft.move(slot("t", from), place("t", to));
				assertEquals(List.of("a", "b", "c", "no:1", "no:2", "no:3", "no:4", "no:5", "no:6"), sortedItems(draft, "t"));
				assertEquals(7, draft.tab("t").orElseThrow().groups().size());
				assertEquals(List.of("a", "b", "c").get(from), shown(draft, "t").split(" ")[to]);
				draft.move(slot("t", to), place("t", from));
				assertFalse(draft.hasChanges(), from + " to " + to);
			}
		}
	}

	@Test
	void singleItemsMoveOutOfTheirSlotAndLeaveTheRest() {
		TabDraft draft = draft(TabTestFiles.tab("t", 1, "a/no:x/b/a c"), TabTestFiles.tab("u", 2, "d"));

		assertEquals(EditResult.DONE, draft.move(item("t", 0, "a"), place("t", 1)));
		assertEquals("no:x/b a c", groups(draft, "t"), "an item listed twice in a slot moves as one");
		// The last item that shows takes the others along, or they would be stuck in a slot that nobody sees.
		assertEquals(EditResult.DONE, draft.move(item("t", 0, "b"), place("u", 0)));
		assertEquals("a c", groups(draft, "t"));
		assertEquals("no:x/b d", groups(draft, "u"));
	}

	@Test
	void takingAnItemOutAndPuttingItBackIsNoChange() {
		TabDraft draft = draft(TabTestFiles.tab("t", 1, "a/b/no:x c"));

		draft.move(item("t", 0, "b"), place("t", 1));
		assertEquals("a/no:x b c", groups(draft, "t"));
		draft.move(slot("t", 1), into("t", 0));
		assertEquals("a/b/no:x c", groups(draft, "t"));
		assertFalse(draft.hasChanges());
		assertEquals(EditResult.UNCHANGED, draft.move(item("t", 1, "c"), place("t", 1)), "it has a slot of its own already");
	}

	@Test
	void removingLeavesWhatIsNotShown() {
		TabDraft draft = draft(TabTestFiles.tab("t", 1, "no:w a/no:x/b c/a d"));

		assertEquals(EditResult.DONE, draft.remove(item("t", 0, "a")));
		assertEquals("no:w no:x/b c/a d", groups(draft, "t"));
		assertEquals(EditResult.DONE, draft.remove(slot("t", 0)));
		assertEquals("no:w no:x c/a d", groups(draft, "t"));
		assertEquals(List.of("t"), draft.changedTabs());
		assertEquals(EditResult.DONE, draft.remove(slot("t", 0)));
		assertEquals("no:w no:x d", groups(draft, "t"));
		for (TabDraft.Source gone : List.of(slot("t", 1), slot("t", -1), item("t", 0, "a"), slot("none", 0))) {
			assertEquals(EditResult.NOT_THERE, draft.remove(gone));
		}
		assertEquals(EditResult.AUTOMATIC_TAB, draft.remove(slot("auto:minecraft", 0)));
		assertEquals(EditResult.AUTOMATIC_TAB, draft.remove(new TabDraft.Automatic(List.of(STICK))));
		assertEquals("no:w no:x d", groups(draft, "t"));
	}

	@Test
	void joiningPutsNewVariantsBehindTheOldOnes() {
		TabDraft draft = draft(TabTestFiles.tab("t", 1, "a b/no:x c/b"), TabTestFiles.tab("u", 2, "d/e"));

		assertEquals(EditResult.DONE, draft.move(slot("t", 1), into("t", 2)));
		assertEquals("a c/b/no:x", groups(draft, "t"), "no item twice in one slot");
		assertEquals(EditResult.DONE, draft.move(item("u", 0, "d"), into("t", 0)));
		assertEquals("a/d c/b/no:x", groups(draft, "t"));
		assertEquals("e", groups(draft, "u"));
		assertEquals(EditResult.UNCHANGED, draft.move(slot("t", 0), into("t", 0)));
		assertEquals(EditResult.UNCHANGED, draft.move(item("t", 0, "a"), into("t", 0)));
	}

	@Test
	void copyingLeavesTheSourceAndSkipsWhatIsThere() {
		TabDraft draft = draft(TabTestFiles.tab("s", 1, "a/b/no:x c"), TabTestFiles.tab("t", 2, "d/b no:y"));

		assertEquals(EditResult.DONE, draft.copy(slot("s", 0), place("t", 0)));
		assertEquals("a/no:x d/b no:y", groups(draft, "t"));
		assertEquals(EditResult.ALREADY_THERE, draft.copy(item("s", 0, "a"), into("t", 1)));
		assertEquals(EditResult.ALREADY_THERE, draft.copy(slot("s", 0), place("t", 0)));
		assertEquals(EditResult.ALREADY_THERE, draft.copy(slot("s", 0), place("s", 1)));
		assertEquals(EditResult.DONE, draft.copy(item("s", 1, "c"), into("t", 1)));
		assertEquals("a/no:x d/b/c no:y", groups(draft, "t"));
		assertEquals("a/b/no:x c", groups(draft, "s"));
	}

	@Test
	void movingToATabThatListsTheItemElsewhereKeepsBoth() {
		TabDraft draft = draft(TabTestFiles.tab("s", 1, "a"), TabTestFiles.tab("t", 2, "b a"));

		assertEquals(EditResult.DONE, draft.move(slot("s", 0), place("t", 0)));
		assertEquals("a b a", groups(draft, "t"));
		draft.move(slot("t", 0), place("s", 0));
		assertFalse(draft.hasChanges());
	}

	@Test
	void automaticTabsGiveButNeverTake() {
		TabDraft draft = draft(TabTestFiles.tab("t", 1, "a"));

		assertEquals(EditResult.DONE, draft.move(new TabDraft.Automatic(List.of(id("b"))), place("t", 0)));
		assertEquals(EditResult.ALREADY_THERE, draft.move(new TabDraft.Automatic(List.of(id("b"))), into("t", 1)));
		assertEquals("b a", groups(draft, "t"));
		assertEquals(EditResult.AUTOMATIC_TAB, draft.move(slot("t", 0), place("auto:minecraft", 0)));
		assertEquals(EditResult.AUTOMATIC_TAB, draft.move(slot("auto:minecraft", 0), place("t", 0)));
		assertEquals(EditResult.AUTOMATIC_TAB, draft.rename("auto:minecraft", "x"));
		assertEquals(EditResult.AUTOMATIC_TAB, draft.hideTab("auto:minecraft"));
		assertEquals(EditResult.AUTOMATIC_TAB, draft.resetTab("auto:minecraft"));
		assertEquals(EditResult.AUTOMATIC_TAB, draft.moveTabBefore("t", "auto:minecraft"));
	}

	@Test
	void whatIsNotThereGivesAResultAndNotACrash() {
		TabDraft draft = draft(TabTestFiles.tab("t", 1, "a no:x"));

		for (TabDraft.Source source : List.of(slot("t", 1), slot("t", -1), slot("absent", 0), item("t", 0, "b"), new TabDraft.Automatic(List.of()))) {
			assertEquals(EditResult.NOT_THERE, draft.move(source, place("t", 0)), source.toString());
			assertEquals(EditResult.NOT_THERE, draft.copy(source, place("t", 0)), source.toString());
		}
		assertEquals(EditResult.NOT_THERE, draft.move(slot("t", 0), into("t", 1)));
		assertEquals(EditResult.NOT_THERE, draft.move(slot("t", 0), place("absent", 1)));
		assertEquals(EditResult.NOT_THERE, draft.rename("absent", "x"));
		assertEquals(EditResult.ITEM_ID_TOO_LONG, draft.setIcon("t", id("x".repeat(300))));
		assertEquals(EditResult.ITEM_ID_TOO_LONG, draft.move(new TabDraft.Automatic(List.of(id("x".repeat(300)))), place("t", 0)));
		assertFalse(draft.hasChanges());
	}

	@Test
	void fullTabsAndSlotsRefuseAndStayAsTheyWere() {
		String many = IntStream.range(0, TabDefinition.MAX_GROUPS).mapToObj(i -> "i" + i).collect(Collectors.joining(" "));
		String wide = IntStream.range(0, TabDefinition.MAX_GROUP_ENTRIES).mapToObj(i -> "i" + i).collect(Collectors.joining("/"));
		TabDraft draft = draft(TabTestFiles.tab("many", 1, many), TabTestFiles.tab("wide", 2, wide + " a/b"));

		assertEquals(EditResult.TAB_FULL, draft.move(slot("wide", 1), place("many", 0)));
		assertEquals(EditResult.SLOT_FULL, draft.move(slot("wide", 1), into("wide", 0)));
		assertEquals(EditResult.SLOT_FULL, draft.copy(slot("many", 300), into("wide", 0)));
		assertFalse(draft.hasChanges());
		assertEquals(EditResult.DONE, draft.move(slot("many", 0), place("many", 5)), "a full tab can still be rearranged");
		assertEquals(EditResult.DONE, draft.move(slot("wide", 1), into("many", 0)));
	}

	@Test
	void namesAndIconsChangeAndChangeBack() {
		TabDraft draft = draft(TabTestFiles.tab("t", 1, "a"));

		assertEquals(EditResult.NAME_BLANK, draft.rename("t", " \t"));
		assertEquals(EditResult.NAME_TOO_LONG, draft.rename("t", "x".repeat(65)));
		assertEquals(EditResult.UNCHANGED, draft.rename("t", "Tab t"));
		assertEquals(EditResult.DONE, draft.rename("t", "  New  "));
		assertEquals("New", draft.tab("t").orElseThrow().name());
		assertEquals(EditResult.DONE, draft.setIcon("t", id("no:gone")));
		assertEquals(EditResult.UNCHANGED, draft.setIcon("t", id("no:gone")));
		draft.setIcon("t", STICK);
		draft.rename("t", "Tab t");
		assertFalse(draft.hasChanges());
	}

	@Test
	void hidingAndResetting() throws IOException {
		TabTestFiles.write(folder, "mine.json", TabTestFiles.tab("mine", 5, "a"));
		TabTestFiles.write(folder, "t.json", TabTestFiles.tab("t", 9, "b"));
		TabDraft draft = draft(TabTestFiles.tab("t", 1, "a"), TabTestFiles.tab("u", 2, "c"));

		assertTrue(draft.isOwn("mine"));
		assertFalse(draft.isOwn("t"));
		assertTrue(draft.canReset("t"));
		assertFalse(draft.canReset("u"));
		assertEquals(EditResult.UNCHANGED, draft.resetTab("u"));
		assertEquals(EditResult.DONE, draft.hideTab("u"));
		assertEquals(EditResult.UNCHANGED, draft.hideTab("u"));
		assertEquals("", groups(draft, "u"));
		assertEquals(EditResult.DONE, draft.resetTab("u"));
		assertFalse(draft.hasChanges());

		assertEquals(EditResult.DONE, draft.resetTab("t"));
		assertEquals(TabTestFiles.tab("t", 1, "a"), draft.tab("t").orElseThrow());
		assertFalse(draft.canReset("t"));
		assertEquals(EditResult.DONE, draft.resetTab("mine"));
		assertTrue(draft.tab("mine").isEmpty());
		assertEquals(EditResult.NOT_THERE, draft.resetTab("mine"));
		assertTrue(draft.hasChanges());
	}

	@Test
	void newTabsGoLastAndGetAUsableId() throws IOException {
		TabTestFiles.write(folder, "x.json", TabTestFiles.tab("my_stuff_2", 5, "a"));
		Files.writeString(folder.resolve("My_Broken.json"), "{");
		TabDraft draft = draft(TabTestFiles.tab("t", 1, "a"), TabTestFiles.tab("my_stuff", 70, "a"));

		Map<String, String> ids = Map.of("Redstone", "my_redstone", "Stuff", "my_stuff_3", "Favorites", "my_favorites_2",
				"Broken", "my_broken_2", "Café Straße!", "my_cafe_strasse", "木材", "my_tab", "...", "my_tab_2",
				"x".repeat(64), "my_" + "x".repeat(54));
		for (String name : List.of("Redstone", "Stuff", "Favorites", "Broken", "Café Straße!", "木材", "...", "x".repeat(64))) {
			TabDraft.NewTab made = draft.newTab(name, STICK);
			assertEquals(new TabDraft.NewTab(EditResult.DONE, ids.get(name)), made);
			assertEquals(made.id(), draft.tabs().getLast().id());
		}
		assertEquals(new TabDraft.NewTab(EditResult.NAME_BLANK, null), draft.newTab(" ", STICK));
		assertNull(draft.newTab("x".repeat(65), STICK).id());

		TabDraft fresh = draft(TabTestFiles.tab("t", 1, "a"));
		String id = fresh.newTab("Gone again", STICK).id();
		fresh.resetTab(id);
		assertFalse(fresh.hasChanges());
	}

	@Test
	void tabsMoveByChangingOnlyTheirOwnNumber() {
		TabDraft draft = draft(TabTestFiles.tab("a", 10, "x"), TabTestFiles.tab("b", 20, ""), TabTestFiles.tab("c", 30, "no:x"), TabTestFiles.tab("d", 31, "x"));

		assertEquals(EditResult.DONE, draft.moveTabAfter("a", "b"));
		assertEquals("b=20 a=25 c=30 d=31", order(draft));
		assertEquals(EditResult.UNCHANGED, draft.moveTabBefore("a", "c"));
		assertEquals(EditResult.DONE, draft.moveTabBefore("a", "b"));
		assertFalse(draft.hasChanges(), "back to its old number");
		assertEquals(EditResult.NOT_THERE, draft.moveTabBefore("absent", "d"));
		assertEquals(EditResult.NOT_THERE, draft.moveTabAfter("a", "absent"));
		assertEquals(EditResult.DONE, draft.moveTabAfter("a", "d"));
		assertEquals("b=20 c=30 d=31 a=41", order(draft));
		assertEquals(EditResult.DONE, draft.moveTabBefore("d", "b"));
		assertEquals("d=10 b=20 c=30 a=41", order(draft));
	}

	@Test
	void tiesAndExtremesNeverSortWrongly() {
		int min = Integer.MIN_VALUE;
		int max = Integer.MAX_VALUE;
		assertEquals("empty", between("m", "a=5", "z=4"));
		assertEquals("5", between("m", "a=5", "z=5"), "the ID decides between equal numbers");
		assertEquals("empty", between("m", "n=5", "z=5"));
		assertEquals("empty", between("m", "a=5", "b=5"));
		assertEquals("5", between("m", "a=5", "b=6"));
		assertEquals("6", between("m", "n=5", "z=6"));
		assertEquals("empty", between("m", "n=5", "b=6"));
		assertEquals("-10", between("m", "a=-20", "z=0"));
		assertEquals("-1", between("m", "a=" + min, "z=" + max));
		assertEquals("" + max, between("m", "a=" + max, null));
		assertEquals("empty", between("m", "n=" + max, null));
		assertEquals("" + max, between("m", "a=" + (max - 3), null));
		assertEquals("" + min, between("m", null, "z=" + min));
		assertEquals("empty", between("m", null, "b=" + min));
		assertEquals("" + min, between("m", null, "z=" + (min + 3)));
		assertEquals("0", between("m", null, null));
	}

	@Test
	void aTabThatDoesNotFitBetweenOthersStaysWhereItIs() {
		TabDraft draft = draft(TabTestFiles.tab("a", 1, "x"), TabTestFiles.tab("b", 1, ""), TabTestFiles.tab("z", 9, "x"));

		assertEquals(EditResult.NO_ROOM_BETWEEN_TABS, draft.moveTabAfter("z", "a"));
		assertFalse(draft.hasChanges());
		TabDraft full = draft(TabTestFiles.tab("a", 5, "x"), TabTestFiles.tab("z", Integer.MAX_VALUE, "x"));
		assertEquals(EditResult.NO_ROOM_BETWEEN_TABS, full.moveTabAfter("a", "z"));
		assertEquals(EditResult.DONE, full.newTab("Last", STICK).result());
	}

	private static String between(String id, String before, String after) {
		var order = TabDraft.orderBetween(id, neighbour(before), neighbour(after));
		return order.isEmpty() ? "empty" : String.valueOf(order.getAsInt());
	}

	private static TabDefinition neighbour(String text) {
		return text == null ? null : TabTestFiles.tab(text.split("=")[0], Integer.parseInt(text.split("=")[1]), "");
	}

	private TabDraft draft(TabDefinition... base) {
		return new TabDraft(new TabLayout(List.of(base)), TabFolder.read(folder), item -> !item.getNamespace().equals("no"));
	}

	private static String order(TabDraft draft) {
		return draft.tabs().stream().map(tab -> tab.id() + "=" + tab.order()).collect(Collectors.joining(" "));
	}

	private static String groups(TabDraft draft, String tab) {
		return TabTestFiles.describe(draft.tab(tab).orElseThrow().groups());
	}

	private static String shown(TabDraft draft, String tab) {
		return TabTestFiles.describe(draft.slots(tab));
	}

	private static List<String> sortedItems(TabDraft draft, String tab) {
		return Arrays.stream(groups(draft, tab).split("[ /]")).sorted().toList();
	}

	private static TabDraft.Slot slot(String tab, int slot) {
		return new TabDraft.Slot(tab, slot);
	}

	private static TabDraft.Item item(String tab, int slot, String item) {
		return new TabDraft.Item(tab, slot, id(item));
	}

	private static TabDraft.Place place(String tab, int position) {
		return new TabDraft.Place(tab, position);
	}

	private static TabDraft.Into into(String tab, int slot) {
		return new TabDraft.Into(tab, slot);
	}

	private static ResourceLocation id(String item) {
		return ResourceLocation.parse(item);
	}
}
