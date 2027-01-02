package io.github.sonofvader12.consolecrafting.tabs;

import java.util.List;
import java.util.regex.Pattern;
import net.minecraft.resources.ResourceLocation;

/**
 * One tab as written in a file or received from a server. The items may not exist here.
 * Checks its own values, so files and network data are held to the same rules.
 */
public record TabDefinition(String id, String name, ResourceLocation icon, int order, List<List<ResourceLocation>> groups) {
	public static final int MAX_ID_LENGTH = 64;
	public static final int MAX_NAME_LENGTH = 64;
	public static final int MAX_ITEM_ID_LENGTH = 256;
	public static final int MAX_GROUPS = 512;
	public static final int MAX_GROUP_ENTRIES = 256;

	// No colon, so a file can never claim the ID of an automatic tab.
	private static final Pattern VALID_ID = Pattern.compile("[a-z0-9_.-]+");

	/** @throws IllegalArgumentException with a reason fit for the log */
	public TabDefinition {
		require(id.length() <= MAX_ID_LENGTH, "\"id\" is longer than " + MAX_ID_LENGTH + " characters");
		require(VALID_ID.matcher(id).matches(), "\"id\" may only use a-z, 0-9, _, . and -");
		require(!name.isBlank(), "\"name\" is blank");
		require(name.length() <= MAX_NAME_LENGTH, "\"name\" is longer than " + MAX_NAME_LENGTH + " characters");
		requireShortEnough(icon);
		require(groups.size() <= MAX_GROUPS, "more than " + MAX_GROUPS + " groups");
		for (List<ResourceLocation> group : groups) {
			require(group.size() <= MAX_GROUP_ENTRIES, "a group has more than " + MAX_GROUP_ENTRIES + " items");
			group.forEach(TabDefinition::requireShortEnough);
		}
		groups = groups.stream().map(List::copyOf).toList();
	}

	/** Whether a tab can hold this item. */
	static boolean isShortEnough(ResourceLocation item) {
		return item.toString().length() <= MAX_ITEM_ID_LENGTH;
	}

	private static void requireShortEnough(ResourceLocation item) {
		require(isShortEnough(item), "an item ID is longer than " + MAX_ITEM_ID_LENGTH + " characters");
	}

	private static void require(boolean condition, String problem) {
		if (!condition) {
			throw new IllegalArgumentException(problem);
		}
	}
}
