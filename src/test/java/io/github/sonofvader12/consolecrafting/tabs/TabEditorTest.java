package io.github.sonofvader12.consolecrafting.tabs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import net.minecraft.SharedConstants;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Shows 3 tabs and 4 slots at once. Items of the mod "no" do not exist. Each item here has two recipes. */
class TabEditorTest {
	@TempDir
	Path folder;

	private final Set<String> loaded = new TreeSet<>(List.of("dirt", "stone", "sand", "gravel", "clay", "stick", "torch", "chest", "barrel"));

	@BeforeAll
	static void bootstrapMinecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void tabsThatShowNothingAreThereAndSayWhy() throws IOException {
		TabTestFiles.write(folder, "own.json", TabTestFiles.tab("own", 4, ""));
		TabEditor editor = editor("a=dirt", "gone=no:x", "hidden=");

		assertEquals("a REGULAR, gone NOTHING_HERE, hidden HIDDEN, own EMPTY, auto:minecraft AUTOMATIC", editor.selection().tabs().stream()
				.map(tab -> tab.id() + " " + editor.state(tab)).collect(Collectors.joining(", ")));
		editor.select("hidden", Optional.empty());
		assertFalse(editor.take());
		assertFalse(editor.canTakeOne());
		editor.select("auto:minecraft", Optional.of(id("chest")));
		assertTrue(editor.take());
		editor.moveTab(-3);
		assertEquals("own slot 0", place(editor));
		assertFalse(editor.switchJoining());
		editor.moveTab(1);
		editor.selectTab(2);
		assertEquals(EditResult.DONE, editor.putDown());
		assertEquals("hidden chest 0", selected(editor));
		assertEquals(TabEditor.TabState.REGULAR, editor.state(editor.selection().tab()));
	}

	@Test
	void anItemWithSeveralRecipesIsOneVariant() {
		TabEditor editor = editor("a=dirt stone/sand");

		assertEquals(1, editor.selection().variantCount());
		assertFalse(editor.takeOne());
		editor.selection().moveSlot(1);
		assertEquals(2, editor.selection().variantCount());
		assertTrue(editor.canTakeOne());
	}

	@Test
	void aSlotCanGoToEveryPlaceInItsTab() {
		for (int from = 0; from < 4; from++) {
			for (int steps = 1; steps < 4; steps++) {
				TabEditor editor = editor("a=dirt no:x stone sand gravel/no:y");
				editor.selection().selectSlot(from);
				editor.take();
				assertTrue(editor.isOldPlace());
				for (int step = 0; step < steps; step++) {
					editor.movePlace(1);
					assertFalse(editor.isOldPlace());
				}
				String item = List.of("dirt", "stone", "sand", "gravel").get(from);
				assertEquals(EditResult.DONE, editor.putDown());
				assertEquals("a " + item + " " + (from + steps) % 4, selected(editor));
			}
		}
	}

	@Test
	void puttingBackChangesNothingAndReturns() {
		TabEditor editor = editor("a=dirt stone/sand gravel", "b=clay");
		editor.select("a", Optional.of(id("sand")));
		editor.takeOne();
		assertEquals("own slot 2", place(editor));
		editor.moveTab(1);
		editor.putBack();
		assertEquals("a sand 1", selected(editor));
		assertTrue(editor.carried().isEmpty());

		editor.take();
		assertEquals(EditResult.UNCHANGED, editor.putDown());
		assertTrue(editor.carried().isEmpty());
		assertEquals("a sand 1", selected(editor), "on the same item, not the slot's first");
		assertFalse(editor.draft().hasChanges());
	}

	@Test
	void oneItemLeavesItsSlotAndGoesBackIn() {
		TabEditor editor = editor("a=dirt stone/sand/gravel clay");
		editor.select("a", Optional.of(id("sand")));
		editor.takeOne();
		assertEquals(EditResult.DONE, editor.putDown());
		assertEquals("dirt stone/gravel sand clay", groups(editor, "a"));
		assertEquals("a sand 2", selected(editor));

		editor.take();
		assertTrue(editor.switchJoining());
		assertEquals("join 3", place(editor));
		editor.movePlace(-1);
		assertEquals("join 1", place(editor), "a slot cannot join itself");
		assertEquals(EditResult.DONE, editor.putDown());
		assertEquals("dirt stone/gravel/sand clay", groups(editor, "a"));
		assertEquals("a sand 1", selected(editor));

		editor.takeOne();
		editor.setPlace(true, 1);
		assertTrue(editor.isOldPlace());
		assertEquals(EditResult.UNCHANGED, editor.putDown());
	}

	@Test
	void joiningASlotBehindTheOldPlaceSelectsItThere() {
		TabEditor editor = editor("a=dirt stone sand");
		editor.take();
		editor.switchJoining();
		editor.movePlace(1);
		assertEquals("join 2", place(editor));
		assertEquals(EditResult.DONE, editor.putDown());
		assertEquals("stone sand/dirt", groups(editor, "a"));
		assertEquals("a dirt 1", selected(editor));
	}

	@Test
	void goingToAnotherTabTakesItAlong() {
		TabEditor editor = editor("a=dirt stone", "b=sand gravel");
		editor.take();
		editor.moveTab(1);
		assertEquals("own slot 2", place(editor));
		assertFalse(editor.isOldPlace());
		editor.movePlace(-1);
		assertEquals(EditResult.DONE, editor.putDown());
		assertEquals("stone", groups(editor, "a"));
		assertEquals("sand dirt gravel", groups(editor, "b"));
		assertEquals("b dirt 1", selected(editor));

		editor.take();
		assertTrue(editor.switchCopying());
		editor.moveTab(-1);
		assertTrue(editor.isCopying());
		assertEquals(EditResult.DONE, editor.putDown());
		assertEquals("stone dirt", groups(editor, "a"));
		assertEquals("sand dirt gravel", groups(editor, "b"));
	}

	@Test
	void whatCannotBePutDownStaysInTheHand() {
		TabEditor editor = editor("a=dirt stone", "b=dirt");
		editor.take();
		editor.switchCopying();
		editor.movePlace(1);
		assertEquals(EditResult.ALREADY_THERE, editor.putDown());
		assertTrue(editor.carried().isPresent());
		editor.moveTab(2);
		assertFalse(editor.canPutHere());
		assertEquals(EditResult.AUTOMATIC_TAB, editor.putDown());
		assertTrue(editor.carried().isPresent());
		assertFalse(editor.draft().hasChanges());
	}

	@Test
	void automaticTabsAndFavoritesOnlyCopy() throws IOException {
		TabTestFiles.write(folder, "f.json", TabTestFiles.tab(Favorites.TAB_ID, -5, "stone sand"));
		TabEditor editor = editor("a=dirt stone");
		editor.select("a", Optional.empty());
		editor.take();
		assertFalse(editor.isCopying());
		editor.moveTab(-1);
		assertEquals(TabEditor.OnlyCopy.INTO_FAVORITES, editor.onlyCopy());
		assertTrue(editor.isCopying());
		assertFalse(editor.switchCopying());
		assertEquals(EditResult.DONE, editor.putDown());
		assertEquals("dirt stone", groups(editor, "a"));
		assertEquals("stone sand dirt", groups(editor, Favorites.TAB_ID));

		editor.take();
		assertEquals(TabEditor.OnlyCopy.NO, editor.onlyCopy(), "within Favorites it moves");
		editor.movePlace(-1);
		assertEquals(EditResult.DONE, editor.putDown());
		assertEquals("stone dirt sand", groups(editor, Favorites.TAB_ID));

		editor.select("auto:minecraft", Optional.of(id("chest")));
		editor.take();
		assertEquals(TabEditor.OnlyCopy.FROM_AUTOMATIC, editor.onlyCopy());
		assertEquals(EditResult.AUTOMATIC_TAB, editor.remove().result());
		editor.selectTab(1);
		assertEquals(EditResult.DONE, editor.putDown());
		assertEquals("dirt stone chest", groups(editor, "a"));
		editor.moveTab(1);
		assertTrue(editor.selection().slots().stream().flatMap(slot -> slot.variants().stream()).noneMatch(variant -> variant.itemId().equals(id("chest"))));
	}

	@Test
	void removingSelectsTheNeighbourAndTellsWhereItWent() throws IOException {
		TabTestFiles.write(folder, "f.json", TabTestFiles.tab(Favorites.TAB_ID, -5, "stone"));
		TabEditor editor = editor("a=dirt stone/no:x/sand/gravel no:y clay", "b=clay");
		editor.select("a", Optional.of(id("sand")));
		editor.takeOne();
		editor.moveTab(1);
		TabEditor.Removal removal = editor.remove();
		assertEquals(EditResult.DONE, removal.result());
		assertEquals(Optional.of("Mod minecraft"), removal.automaticTab());
		assertEquals("a gravel 1", selected(editor));

		editor.take();
		editor.remove();
		assertEquals("dirt no:x no:y clay", groups(editor, "a"), "what is not shown stays in its place");
		assertEquals("a clay 1", selected(editor));
		editor.take();
		assertEquals(Optional.empty(), editor.remove().automaticTab(), "another tab has it");
		assertEquals("a dirt 0", selected(editor));
		editor.take();
		editor.remove();
		assertEquals("a nothing 0", selected(editor));
		assertEquals(TabEditor.TabState.NOTHING_HERE, editor.state(editor.selection().tab()));

		editor.select(Favorites.TAB_ID, Optional.empty());
		editor.take();
		assertEquals(Optional.empty(), editor.remove().automaticTab(), "removing a favorite sends nothing anywhere");
	}

	@Test
	void aReloadKeepsThePlaceOrLetsGo() {
		TabEditor editor = editor("a=dirt stone sand gravel", "b=clay stick torch");
		editor.select("a", Optional.of(id("sand")));
		editor.take();
		editor.moveTab(1);
		editor.setPlace(true, 1);
		assertTrue(editor.update());

		loaded.remove("dirt");
		loaded.remove("clay");
		editor.update();
		assertEquals("join 0", place(editor), "still the stick");
		assertEquals(EditResult.DONE, editor.putDown());
		assertEquals("dirt stone gravel", groups(editor, "a"));
		assertEquals("clay stick/sand torch", groups(editor, "b"));

		editor.select("a", Optional.of(id("gravel")));
		editor.take();
		editor.moveTab(1);
		loaded.remove("gravel");
		assertFalse(editor.update());
		assertTrue(editor.carried().isEmpty());
		assertEquals("a stone 0", selected(editor));
		assertEquals("dirt stone gravel", groups(editor, "a"));

		loaded.clear();
		loaded.add("chest");
		assertFalse(editor.update());
		assertEquals("a nothing 0", selected(editor));
	}

	@Test
	void theLastItemThatShowsIsAWholeSlotAfterAReload() {
		TabEditor editor = editor("a=dirt/stone sand");
		editor.takeOne();
		loaded.remove("stone");
		editor.update();
		assertTrue(editor.carried().orElseThrow().wholeSlot());
		editor.setPlace(false, 2);
		assertEquals(EditResult.DONE, editor.putDown());
		assertEquals("sand dirt/stone", groups(editor, "a"));
		assertEquals("a dirt 1", selected(editor));
	}

	@Test
	void theRowFollowsThePlaceAndTheMouseCanScrollIt() {
		TabEditor editor = editor("a=dirt stone sand gravel clay stick torch");
		editor.take();
		editor.movePlace(-1);
		assertEquals("own slot 7", place(editor));
		assertEquals(3, editor.firstSlot(), "the gap behind the last slot on show");
		editor.scroll(-2);
		assertEquals(1, editor.firstSlot());
		editor.scroll(-9);
		assertEquals(0, editor.firstSlot());
		editor.scroll(9);
		assertEquals(3, editor.firstSlot());
		editor.setPlace(false, 5);
		assertEquals(3, editor.firstSlot());
		editor.putDown();
		assertEquals("a dirt 4", selected(editor));
		assertEquals(3, editor.firstSlot());
		editor.take();
		editor.setPlace(false, 5);
		assertTrue(editor.isOldPlace(), "both sides of a slot are the place it has");
		editor.setPlace(true, 4);
		assertTrue(editor.isOldPlace());
	}

	@Test
	void tabsMovePastTheNextOneOnShow() {
		TabEditor editor = editor("a=dirt", "hidden=", "b=stone", "c=sand");
		assertEquals(EditResult.DONE, editor.moveTabItself("a", 1));
		assertEquals("hidden a b c", ids(editor));
		assertEquals("a dirt 0", selected(editor));
		assertEquals(Optional.empty(), editor.neighbour("c", 1));
		assertEquals(Optional.empty(), editor.neighbour("auto:minecraft", -1));
		assertEquals(EditResult.UNCHANGED, editor.moveTabItself("hidden", -1));
		// Order numbers in here have no room between them.
		assertEquals(EditResult.NO_ROOM_BETWEEN_TABS, editor.moveTabItself("c", -1));
		assertEquals("hidden a b c", ids(editor));
	}

	/** In order, such as {@code "wood=oak/birch stick"}. */
	private TabEditor editor(String... tabs) {
		TabLayout base = new TabLayout(IntStream.range(0, tabs.length).mapToObj(index -> {
			String[] parts = tabs[index].split("=", 2);
			return TabTestFiles.tab(parts[0], index, parts[1]);
		}).toList());
		TabDraft draft = new TabDraft(base, TabFolder.read(folder), item -> loaded.contains(item.getPath()) && item.getNamespace().equals("minecraft"));
		return new TabEditor(draft, layout -> TabResolver.resolve(layout, recipes(), RegistryAccess.EMPTY, namespace -> "Mod " + namespace), 3, 4);
	}

	private List<RecipeHolder<CraftingRecipe>> recipes() {
		List<RecipeHolder<CraftingRecipe>> recipes = new ArrayList<>();
		for (String item : loaded) {
			for (String name : List.of(item, item + "_again")) {
				recipes.add(new RecipeHolder<>(id(name), new ShapelessRecipe("", CraftingBookCategory.MISC,
						new ItemStack(BuiltInRegistries.ITEM.get(id(item))), NonNullList.of(Ingredient.EMPTY, Ingredient.of(Items.DIRT)))));
			}
		}
		return recipes;
	}

	private static ResourceLocation id(String item) {
		return ResourceLocation.withDefaultNamespace(item);
	}

	private static String ids(TabEditor editor) {
		return editor.draft().tabs().stream().map(TabDefinition::id).collect(Collectors.joining(" "));
	}

	private static String groups(TabEditor editor, String tab) {
		return TabTestFiles.describe(editor.draft().tab(tab).orElseThrow().groups());
	}

	private static String place(TabEditor editor) {
		return (editor.isJoining() ? "join " : "own slot ") + editor.place();
	}

	private static String selected(TabEditor editor) {
		TabSelection selection = editor.selection();
		return selection.tab().id() + " " + selection.variant().map(variant -> variant.itemId().getPath()).orElse("nothing") + " " + selection.slotIndex();
	}
}
