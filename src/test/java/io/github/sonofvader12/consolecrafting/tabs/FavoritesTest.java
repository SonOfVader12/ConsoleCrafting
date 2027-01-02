package io.github.sonofvader12.consolecrafting.tabs;

import static io.github.sonofvader12.consolecrafting.tabs.TabTestFiles.changed;
import static io.github.sonofvader12.consolecrafting.tabs.TabTestFiles.snapshot;
import static io.github.sonofvader12.consolecrafting.tabs.TabTestFiles.tab;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FavoritesTest {
	private static final TabLayout BASE = new TabLayout(List.of(tab("t", 10, "a b"), tab("u", 20, "c")));

	@TempDir
	Path config;

	@Test
	void favoritesAreAddedLastAndRemovedAtOnce() throws IOException {
		assertInstanceOf(FavoriteResult.Added.class, toggle("b"));
		assertEquals(new TabDefinition("my_favorites", "Lieblinge", ResourceLocation.parse("nether_star"), -1000, TabTestFiles.groups("b")), favorites());
		assertInstanceOf(FavoriteResult.Added.class, toggle("no:x"));
		assertInstanceOf(FavoriteResult.Added.class, toggle("a"));
		assertEquals("b no:x a", TabTestFiles.describe(favorites().groups()));
		assertInstanceOf(FavoriteResult.Removed.class, toggle("no:x"));
		assertEquals("b a", TabTestFiles.describe(favorites().groups()));
		assertEquals(List.of("my_favorites.json"), TabFolder.read(tabs()).names());
		assertFalse(Files.exists(config.resolve("tabs-backup")));
	}

	@Test
	void theLastOneLeavesTheTabWithItsName() throws IOException {
		Files.createDirectory(tabs());
		TabTestFiles.write(tabs(), "mine.json", new TabDefinition("my_favorites", "Best", ResourceLocation.parse("dirt"), 7, TabTestFiles.groups("a/b a")));

		toggle("a");
		assertEquals("b", TabTestFiles.describe(favorites().groups()), "out of every slot");
		toggle("b");
		assertEquals(new TabDefinition("my_favorites", "Best", ResourceLocation.parse("dirt"), 7, List.of()), favorites());
		toggle("c");
		assertEquals("Best", favorites().name());
		assertEquals(List.of("mine.json"), TabFolder.read(tabs()).names());
	}

	@Test
	void comesBeforeTabsWithVeryLowNumbers() {
		TabLayout low = new TabLayout(List.of(tab("t", -5000, "a")));
		Favorites.toggle(tabs(), low, ResourceLocation.parse("a"), "F");

		assertEquals("my_favorites", new TabDraft(low, TabFolder.read(tabs()), item -> true).tabs().getFirst().id());
	}

	@Test
	void nothingElseChangesAndABrokenFileIsNotReplaced() throws IOException {
		Files.createDirectory(tabs());
		TabTestFiles.write(tabs(), "t.json", tab("t", 1, "a"));
		Files.writeString(tabs().resolve("broken.json"), "{");
		Map<String, String> before = snapshot(config);
		toggle("a");
		assertEquals(List.of("tabs/my_favorites.json"), changed(before, snapshot(config)));

		Files.writeString(tabs().resolve("my_favorites.json"), "{");
		before = snapshot(config);
		FavoriteResult.NotSaved result = assertInstanceOf(FavoriteResult.NotSaved.class, toggle("a"));
		assertEquals("my_favorites.json", assertInstanceOf(SaveResult.Failed.class, result.problem()).fileName());
		assertEquals(before, snapshot(config));
	}

	@Test
	void aFullTabAndAFailedWriteChangeNothing() throws IOException {
		Files.createDirectory(tabs());
		TabTestFiles.write(tabs(), "f.json", tab("my_favorites", 1, IntStream.range(0, 512).mapToObj(i -> "i" + i).collect(Collectors.joining(" "))));
		Map<String, String> before = snapshot(config);

		assertEquals(new FavoriteResult.Refused(EditResult.TAB_FULL), toggle("a"));
		FavoriteResult failed = Favorites.toggle(new TabFiles(tabs(), new TabFiles.Disk() {
			@Override
			public void move(Path from, Path to, boolean replace) throws IOException {
				throw new IOException("the disk is full");
			}
		}), BASE, ResourceLocation.parse("i5"), "F");
		assertInstanceOf(FavoriteResult.NotSaved.class, failed);
		assertEquals(before, snapshot(config));
	}

	@Test
	void itemsOfALayout() {
		assertEquals(Set.of(), Favorites.items(BASE));
		TabLayout layout = BASE.overriddenBy(List.of(tab("my_favorites", 1, "a/b no:x a")));
		assertEquals(3, Favorites.items(layout).size());
		assertTrue(Favorites.items(layout).contains(ResourceLocation.parse("no:x")));
		assertEquals(BASE, layout.withoutFavorites());
	}

	private Path tabs() {
		return config.resolve("tabs");
	}

	private FavoriteResult toggle(String item) {
		return Favorites.toggle(tabs(), BASE, ResourceLocation.parse(item), "Lieblinge");
	}

	private TabDefinition favorites() {
		return TabFolder.read(tabs()).file("my_favorites").orElseThrow().tab();
	}
}
