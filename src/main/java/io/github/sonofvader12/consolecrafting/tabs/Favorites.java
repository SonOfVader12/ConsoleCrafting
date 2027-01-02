package io.github.sonofvader12.consolecrafting.tabs;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

/** The player's Favorites: an ordinary tab file, except that recipes in it also keep their regular place. */
public final class Favorites {
	public static final String TAB_ID = "my_favorites";

	private static final ResourceLocation ICON = ResourceLocation.withDefaultNamespace("nether_star");
	/** Low enough to come first on other servers too, with room for a tab that the player wants before it. */
	private static final int HIGHEST_ORDER = -1000;

	private Favorites() {
	}

	/** Every item in the Favorites tab of a layout. */
	public static Set<ResourceLocation> items(TabLayout layout) {
		Set<ResourceLocation> items = new HashSet<>();
		layout.tabs().stream().filter(tab -> tab.id().equals(TAB_ID)).forEach(tab -> tab.groups().forEach(items::addAll));
		return Set.copyOf(items);
	}

	/**
	 * Adds the item as the last favorite, or takes it out if it is one, and saves that at once. An open draft does not
	 * know about it and will report a conflict if it changes Favorites too.
	 *
	 * @param base the tabs without the player's own
	 * @param tabName for a new Favorites tab
	 */
	public static FavoriteResult toggle(Path folder, TabLayout base, ResourceLocation item, String tabName) {
		return toggle(new TabFiles(folder), base, item, tabName);
	}

	static FavoriteResult toggle(TabFiles files, TabLayout base, ResourceLocation item, String tabName) {
		TabFolder player = TabFolder.read(files.folder());
		// Everything counts as craftable here, so that every favorite can be found and removed.
		TabDraft draft = new TabDraft(base.withoutFavorites(), player, any -> true, files);
		if (draft.tab(TAB_ID).isEmpty()) {
			// A second file would look as if all favorites were gone, and would be ignored once the first is repaired.
			Optional<TabFolder.Skipped> broken = player.skipped().stream()
					.filter(file -> file.fileName().equalsIgnoreCase(TAB_ID + ".json")).findFirst();
			if (broken.isPresent()) {
				return new FavoriteResult.NotSaved(new SaveResult.Failed(List.of(), broken.get().fileName(), broken.get().reason()));
			}
			EditResult created = draft.addTab(TAB_ID, tabName, ICON, orderBeforeAll(draft.tabs()));
			if (created != EditResult.DONE) {
				return new FavoriteResult.Refused(created);
			}
		}

		boolean remove = items(draft.layout()).contains(item);
		EditResult edit = remove ? draft.removeItem(TAB_ID, item)
				: draft.copy(new TabDraft.Automatic(List.of(item)), new TabDraft.Place(TAB_ID, Integer.MAX_VALUE));
		if (edit != EditResult.DONE) {
			return new FavoriteResult.Refused(edit);
		}
		SaveResult save = draft.save();
		if (!(save instanceof SaveResult.Saved)) {
			return new FavoriteResult.NotSaved(save);
		}
		return remove ? new FavoriteResult.Removed() : new FavoriteResult.Added();
	}

	private static int orderBeforeAll(List<TabDefinition> tabs) {
		if (tabs.isEmpty()) {
			return HIGHEST_ORDER;
		}
		return Math.min(HIGHEST_ORDER, TabDraft.orderBetween(TAB_ID, null, tabs.getFirst()).orElse(Integer.MIN_VALUE));
	}
}
