package io.github.sonofvader12.consolecrafting.tabs;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import net.minecraft.resources.ResourceLocation;

/**
 * A player's tabs while they are being edited. Nothing is written until {@link #save}, and then only the tabs that
 * really differ: a copy of an unchanged server tab would hide the server's later changes to it.
 *
 * <p>Slots are counted as the player sees them, which is also how {@link ResolvedTabs} counts them. Items without a
 * recipe here stay in the tab through every edit, although they are not shown.
 */
public final class TabDraft {
	/** What to move or copy. */
	public sealed interface Source {
	}

	/** A slot with everything in it. */
	public record Slot(String tab, int slot) implements Source {
	}

	/** One item of a slot. Moving the only one that shows moves the whole slot. */
	public record Item(String tab, int slot, ResourceLocation item) implements Source {
	}

	/** Items from an automatic tab. They leave it by themselves, once a tab lists them. */
	public record Automatic(List<ResourceLocation> items) implements Source {
	}

	/** Where to put it. */
	public sealed interface Target {
		String tab();
	}

	/** A slot of its own. @param position the number it will have afterwards; anything too high means last */
	public record Place(String tab, int position) implements Target {
	}

	/** Behind the variants of an existing slot. @param slot its number before the edit */
	public record Into(String tab, int slot) implements Target {
	}

	/** @param id of the new tab, or null if the result is not {@link EditResult#DONE} */
	public record NewTab(EditResult result, String id) {
	}

	private static final Pattern MARKS = Pattern.compile("\\p{M}+");
	private static final Pattern NOT_FOR_IDS = Pattern.compile("[^a-z0-9]+");
	private static final int MAX_NAME_PART = TabDefinition.MAX_ID_LENGTH - 10;
	private static final int ORDER_STEP = 10;

	private final Map<String, TabDefinition> base = new LinkedHashMap<>();
	private final Map<String, TabDefinition> current = new LinkedHashMap<>();
	/** The player's own files by tab ID, as they were last read or written. */
	private final Map<String, TabFile> files = new HashMap<>();
	/** Tabs to go back to the base version, unless they are edited again. */
	private final Set<String> reset = new HashSet<>();
	/** Tabs whose old content was dropped as a whole, so that a copy has to be kept. */
	private final Set<String> backUp = new HashSet<>();
	private final Predicate<ResourceLocation> craftable;
	private final TabFiles disk;
	private TabFolder folder;

	/**
	 * @param base the tabs without the player's own: the server's or the built-in ones
	 * @param player the player's own tab files
	 * @param craftable whether a tab can show an item here, as {@link TabResolver#craftableItems}
	 */
	public TabDraft(TabLayout base, TabFolder player, Predicate<ResourceLocation> craftable) {
		this(base, player, craftable, new TabFiles(player.folder()));
	}

	TabDraft(TabLayout base, TabFolder player, Predicate<ResourceLocation> craftable, TabFiles disk) {
		this.craftable = craftable;
		this.disk = disk;
		folder = player;
		base.tabs().forEach(tab -> this.base.put(tab.id(), tab));
		player.files().forEach(file -> files.put(file.tab().id(), file));
		base.overriddenBy(player.tabs()).tabs().forEach(tab -> current.put(tab.id(), tab));
	}

	/** Every tab in order, including those that show nothing: hidden ones, and those of missing mods. */
	public List<TabDefinition> tabs() {
		return current.values().stream().sorted(TabLayout.ORDER).toList();
	}

	public Optional<TabDefinition> tab(String id) {
		return Optional.ofNullable(current.get(id));
	}

	/** For {@link TabResolver}, to see the recipes in each slot and what is in the automatic tabs now. */
	public TabLayout layout() {
		return new TabLayout(List.copyOf(current.values()));
	}

	/** The items to show in each slot of a tab. Empty if it shows nothing or does not exist. */
	public List<List<ResourceLocation>> slots(String tab) {
		return tab(tab).map(TabDefinition::groups).orElse(List.of()).stream()
				.map(this::shown).filter(items -> !items.isEmpty()).toList();
	}

	/** Whether the tab is the player's own, so that {@link #resetTab} deletes it. */
	public boolean isOwn(String tab) {
		return current.containsKey(tab) && !base.containsKey(tab);
	}

	/** Whether {@link #resetTab} would do anything. */
	public boolean canReset(String tab) {
		return current.containsKey(tab) && (isOwn(tab) || !current.get(tab).equals(base.get(tab))
				|| files.containsKey(tab) && !reset.contains(tab));
	}

	/** The tab files that are not in use and why. A duplicate among them comes into use if its tab is reset. */
	public List<TabFolder.Skipped> skippedFiles() {
		return folder.skipped();
	}

	/** The files that would take the place of this tab's file if the tab were reset. */
	public List<String> duplicatesOf(String tab) {
		return folder.skipped().stream()
				.filter(file -> file.duplicate().filter(duplicate -> duplicate.tab().id().equals(tab)).isPresent())
				.map(TabFolder.Skipped::fileName).toList();
	}

	public boolean hasChanges() {
		return !changes().isEmpty();
	}

	/** The IDs of the tabs that {@link #save} would write or remove. */
	public List<String> changedTabs() {
		return changes().stream().map(TabFiles.Change::id).toList();
	}

	/**
	 * Takes something from its place and puts it in another, in the same tab or not. What another tab lists too stays
	 * there, and an item moved into a slot that has it already is not repeated in that slot.
	 */
	public EditResult move(Source source, Target target) {
		return put(source, target, true);
	}

	/** Leaves out what the target tab lists already, in whichever slot. */
	public EditResult copy(Source source, Target target) {
		return put(source, target, false);
	}

	private EditResult put(Source source, Target target, boolean move) {
		if (isAutomatic(target.tab())) {
			return EditResult.AUTOMATIC_TAB;
		}
		if (!current.containsKey(target.tab())) {
			return EditResult.NOT_THERE;
		}
		// Changeable copies, which become the new content only if everything fits. Groups can be equal, so they are
		// told apart by identity.
		List<List<ResourceLocation>> to = copyOfGroups(target.tab());
		List<ResourceLocation> into = null;
		if (target instanceof Into slot) {
			into = group(to, slot.slot());
			if (into == null) {
				return EditResult.NOT_THERE;
			}
		}

		String fromTab = null;
		List<List<ResourceLocation>> from = null;
		List<ResourceLocation> entries;
		if (source instanceof Automatic automatic) {
			entries = automatic.items();
		} else {
			fromTab = source instanceof Slot slot ? slot.tab() : ((Item) source).tab();
			int slot = source instanceof Slot whole ? whole.slot() : ((Item) source).slot();
			ResourceLocation item = source instanceof Item one ? one.item() : null;
			if (isAutomatic(fromTab)) {
				return EditResult.AUTOMATIC_TAB;
			}
			if (!current.containsKey(fromTab)) {
				return EditResult.NOT_THERE;
			}
			from = fromTab.equals(target.tab()) ? to : copyOfGroups(fromTab);
			List<ResourceLocation> group = group(from, slot);
			if (group == null || item != null && !group.contains(item)) {
				return EditResult.NOT_THERE;
			}
			if (move && group == into) {
				return EditResult.UNCHANGED;
			}
			// Otherwise the items that are not shown would stay behind in a slot that nobody can see.
			boolean wholeGroup = item == null || move && shown(group).equals(List.of(item));
			entries = wholeGroup ? List.copyOf(group) : List.of(item);
			if (move && wholeGroup) {
				from.removeIf(other -> other == group);
			} else if (move) {
				group.removeIf(item::equals);
			}
		}
		if (shown(entries).isEmpty()) {
			return EditResult.NOT_THERE;
		}
		if (!entries.stream().allMatch(TabDefinition::isShortEnough)) {
			return EditResult.ITEM_ID_TOO_LONG;
		}
		if (!move || from == null) {
			Set<ResourceLocation> listed = new HashSet<>();
			to.forEach(listed::addAll);
			entries = entries.stream().filter(entry -> !listed.contains(entry)).distinct().toList();
			if (shown(entries).isEmpty()) {
				return EditResult.ALREADY_THERE;
			}
		}

		if (into != null) {
			Set<ResourceLocation> joined = new LinkedHashSet<>(entries);
			into.forEach(joined::remove);
			into.addAll(joined);
			if (into.size() > TabDefinition.MAX_GROUP_ENTRIES) {
				return EditResult.SLOT_FULL;
			}
		} else {
			to.add(indexFor(to, ((Place) target).position()), new ArrayList<>(entries));
			if (to.size() > TabDefinition.MAX_GROUPS) {
				return EditResult.TAB_FULL;
			}
		}
		boolean changed = setGroups(target.tab(), to);
		if (from != null && from != to) {
			changed |= setGroups(fromTab, from);
		}
		return changed ? EditResult.DONE : EditResult.UNCHANGED;
	}

	/**
	 * Takes a slot, or one item of it, out of its tab. Items that are not shown stay where they are, because the player
	 * cannot see that they would go too. Recipes that no tab lists any more go to an automatic tab by themselves.
	 */
	public EditResult remove(Source source) {
		if (source instanceof Automatic) {
			return EditResult.AUTOMATIC_TAB;
		}
		String tab = source instanceof Slot slot ? slot.tab() : ((Item) source).tab();
		EditResult problem = checkEditable(tab);
		if (problem != EditResult.DONE) {
			return problem;
		}
		List<List<ResourceLocation>> groups = copyOfGroups(tab);
		List<ResourceLocation> group = group(groups, source instanceof Slot slot ? slot.slot() : ((Item) source).slot());
		if (group == null || !group.removeIf(source instanceof Item one ? one.item()::equals : craftable)) {
			return EditResult.NOT_THERE;
		}
		groups.removeIf(other -> other == group && group.isEmpty());
		return setGroups(tab, groups) ? EditResult.DONE : EditResult.UNCHANGED;
	}

	/** Takes an item out of a tab, wherever it is in there. */
	EditResult removeItem(String tab, ResourceLocation item) {
		List<List<ResourceLocation>> groups = copyOfGroups(tab);
		groups.removeIf(group -> group.removeIf(item::equals) && group.isEmpty());
		return setGroups(tab, groups) ? EditResult.DONE : EditResult.UNCHANGED;
	}

	/** Makes an empty tab behind all others. It only shows in the crafting screen once it has a recipe. */
	public NewTab newTab(String name, ResourceLocation icon) {
		List<TabDefinition> tabs = tabs();
		String id = newId(name);
		int order = tabs.isEmpty() ? ORDER_STEP : orderBetween(id, tabs.getLast(), null).orElse(Integer.MAX_VALUE);
		EditResult result = addTab(id, name, icon, order);
		return new NewTab(result, result == EditResult.DONE ? id : null);
	}

	/** @param id must be new */
	EditResult addTab(String id, String name, ResourceLocation icon, int order) {
		EditResult problem = checkName(name);
		if (problem == EditResult.DONE && !TabDefinition.isShortEnough(icon)) {
			problem = EditResult.ITEM_ID_TOO_LONG;
		}
		if (problem == EditResult.DONE) {
			current.put(id, new TabDefinition(id, name.strip(), icon, order, List.of()));
		}
		return problem;
	}

	/** Whether a tab can have this name. @return {@link EditResult#DONE} if it can */
	public static EditResult checkName(String name) {
		if (name.isBlank()) {
			return EditResult.NAME_BLANK;
		}
		return name.strip().length() > TabDefinition.MAX_NAME_LENGTH ? EditResult.NAME_TOO_LONG : EditResult.DONE;
	}

	public EditResult rename(String tab, String name) {
		EditResult problem = checkEditable(tab);
		if (problem == EditResult.DONE && current.get(tab).name().equals(name)) {
			return EditResult.UNCHANGED;
		}
		if (problem == EditResult.DONE) {
			problem = checkName(name);
		}
		if (problem != EditResult.DONE) {
			return problem;
		}
		TabDefinition now = current.get(tab);
		return set(new TabDefinition(tab, name.strip(), now.icon(), now.order(), now.groups()));
	}

	public EditResult setIcon(String tab, ResourceLocation icon) {
		EditResult problem = checkEditable(tab);
		if (problem != EditResult.DONE) {
			return problem;
		}
		if (!TabDefinition.isShortEnough(icon)) {
			return EditResult.ITEM_ID_TOO_LONG;
		}
		TabDefinition now = current.get(tab);
		return set(new TabDefinition(tab, now.name(), icon, now.order(), now.groups()));
	}

	/** Puts a tab directly before another. Skips nothing: {@link #tabs} tells which tabs there are to pass. */
	public EditResult moveTabBefore(String tab, String other) {
		return moveTab(tab, other, 0);
	}

	/** Puts a tab directly after another. */
	public EditResult moveTabAfter(String tab, String other) {
		return moveTab(tab, other, 1);
	}

	private EditResult moveTab(String tab, String other, int offset) {
		EditResult problem = checkEditable(tab);
		if (problem == EditResult.DONE) {
			problem = checkEditable(other);
		}
		if (problem != EditResult.DONE) {
			return problem;
		}
		if (tab.equals(other)) {
			return EditResult.UNCHANGED;
		}
		TabDefinition now = current.get(tab);
		List<TabDefinition> others = tabs().stream().filter(candidate -> !candidate.id().equals(tab)).toList();
		int index = others.indexOf(current.get(other)) + offset;
		TabDefinition before = index == 0 ? null : others.get(index - 1);
		TabDefinition after = index == others.size() ? null : others.get(index);
		// The old numbers first, so that moving a tab away and back leaves no change.
		List<Integer> preferred = new ArrayList<>(List.of(now.order()));
		originals(tab).forEach(original -> preferred.add(original.order()));
		OptionalInt order = orderBetween(tab, before, after, preferred.toArray(Integer[]::new));
		if (order.isEmpty()) {
			return EditResult.NO_ROOM_BETWEEN_TABS;
		}
		return set(new TabDefinition(tab, now.name(), now.icon(), order.getAsInt(), now.groups()));
	}

	/**
	 * An order number that sorts a tab between two others.
	 *
	 * @param before null if it should come first
	 * @param after null if it should come last
	 * @param preferred taken if it fits, the first one first
	 * @return empty if no number fits
	 */
	static OptionalInt orderBetween(String id, TabDefinition before, TabDefinition after, Integer... preferred) {
		// Tabs with the same number are sorted by ID, so sometimes a neighbour's own number fits.
		long lowest = before == null ? Integer.MIN_VALUE : before.order() + (before.id().compareTo(id) < 0 ? 0L : 1L);
		long highest = after == null ? Integer.MAX_VALUE : after.order() - (id.compareTo(after.id()) < 0 ? 0L : 1L);
		if (lowest > highest) {
			return OptionalInt.empty();
		}
		for (int order : preferred) {
			if (order >= lowest && order <= highest) {
				return OptionalInt.of(order);
			}
		}
		long order;
		if (before == null) {
			order = after == null ? 0 : (long) after.order() - ORDER_STEP;
		} else {
			// Halfway leaves room on both sides.
			order = after == null ? (long) before.order() + ORDER_STEP : Math.floorDiv((long) before.order() + after.order(), 2L);
		}
		return OptionalInt.of((int) Math.max(lowest, Math.min(order, highest)));
	}

	/** Empties a tab, which hides it. Its recipes go to the automatic tabs, unless another tab lists them. */
	public EditResult hideTab(String tab) {
		EditResult problem = checkEditable(tab);
		if (problem != EditResult.DONE) {
			return problem;
		}
		TabDefinition now = current.get(tab);
		EditResult result = set(new TabDefinition(tab, now.name(), now.icon(), now.order(), List.of()));
		if (result == EditResult.DONE) {
			backUp.add(tab);
		}
		return result;
	}

	/** Brings back the server's or built-in version. Deletes the tab if it {@link #isOwn}. */
	public EditResult resetTab(String tab) {
		EditResult problem = checkEditable(tab);
		if (problem != EditResult.DONE) {
			return problem;
		}
		if (!canReset(tab)) {
			return EditResult.UNCHANGED;
		}
		if (isOwn(tab)) {
			current.remove(tab);
		} else {
			current.put(tab, base.get(tab));
		}
		reset.add(tab);
		backUp.add(tab);
		return EditResult.DONE;
	}

	/**
	 * Writes the tabs that changed. Afterwards the draft goes on from what is saved, except after a
	 * {@link SaveResult.Conflict}, which will come again until the file is as it was.
	 */
	public SaveResult save() {
		Set<String> removed = new HashSet<>();
		List<String> saved = new ArrayList<>();
		SaveResult result = disk.save(folder, changes(), (id, file) -> {
			saved.add(id);
			reset.remove(id);
			backUp.remove(id);
			if (file == null) {
				files.remove(id);
				removed.add(id);
			} else {
				files.put(id, file);
			}
		});
		if (saved.isEmpty()) {
			return result;
		}
		folder = TabFolder.read(disk.folder());
		List<String> takenOver = new ArrayList<>();
		for (String id : removed) {
			folder.file(id).ifPresent(duplicate -> {
				files.put(id, duplicate);
				current.put(id, duplicate.tab());
				takenOver.add(duplicate.fileName());
			});
		}
		return result instanceof SaveResult.Saved ? new SaveResult.Saved(saved, List.copyOf(takenOver)) : result;
	}

	private List<TabFiles.Change> changes() {
		Set<String> ids = new TreeSet<>(current.keySet());
		ids.addAll(files.keySet());
		List<TabFiles.Change> changes = new ArrayList<>();
		for (String id : ids) {
			TabFile file = files.get(id);
			TabDefinition now = current.get(id);
			boolean remove = file != null && (now == null || reset.contains(id) && now.equals(base.get(id)));
			TabDefinition before = file != null ? file.tab() : base.get(id);
			if (remove) {
				changes.add(new TabFiles.Change(id, file, null, true, true));
			} else if (!Objects.equals(now, before)) {
				changes.add(new TabFiles.Change(id, file, now, backUp.contains(id), before != null && !items(now).containsAll(items(before))));
			}
		}
		return changes;
	}

	private static Set<ResourceLocation> items(TabDefinition tab) {
		Set<ResourceLocation> items = new HashSet<>();
		tab.groups().forEach(items::addAll);
		return items;
	}

	private static boolean isAutomatic(String tab) {
		// Only the IDs of automatic tabs have a colon.
		return tab.indexOf(':') >= 0;
	}

	private EditResult checkEditable(String tab) {
		if (isAutomatic(tab)) {
			return EditResult.AUTOMATIC_TAB;
		}
		return current.containsKey(tab) ? EditResult.DONE : EditResult.NOT_THERE;
	}

	private EditResult set(TabDefinition tab) {
		return tab.equals(current.put(tab.id(), tab)) ? EditResult.UNCHANGED : EditResult.DONE;
	}

	/** What the tab was before any edit: in its file, and in the base layout. */
	private List<TabDefinition> originals(String tab) {
		List<TabDefinition> originals = new ArrayList<>();
		if (files.containsKey(tab)) {
			originals.add(files.get(tab).tab());
		}
		if (base.containsKey(tab)) {
			originals.add(base.get(tab));
		}
		return originals;
	}

	/** @return whether this changed the tab */
	private boolean setGroups(String tab, List<List<ResourceLocation>> groups) {
		TabDefinition now = current.get(tab);
		List<TabDefinition> earlier = new ArrayList<>(List.of(now));
		earlier.addAll(originals(tab));
		// If all that differs is the place of something not shown, the player has put everything back.
		List<List<ResourceLocation>> settled = earlier.stream().map(TabDefinition::groups)
				.filter(candidate -> arrangement(candidate).equals(arrangement(groups)))
				.findFirst().orElse(groups);
		return set(new TabDefinition(tab, now.name(), now.icon(), now.order(), settled)) == EditResult.DONE;
	}

	/** Everything in a tab, except where the things that are not shown stand between the others. */
	private List<Object> arrangement(List<List<ResourceLocation>> groups) {
		List<Object> slots = new ArrayList<>();
		List<Object> notShown = new ArrayList<>();
		for (List<ResourceLocation> group : groups) {
			List<ResourceLocation> shown = shown(group);
			if (shown.isEmpty()) {
				notShown.add(group);
			} else {
				slots.add(List.of(shown, group.stream().filter(craftable.negate()).toList()));
			}
		}
		return List.of(slots, notShown);
	}

	private List<List<ResourceLocation>> copyOfGroups(String tab) {
		List<List<ResourceLocation>> groups = new ArrayList<>();
		current.get(tab).groups().forEach(group -> groups.add(new ArrayList<>(group)));
		return groups;
	}

	private List<ResourceLocation> shown(List<ResourceLocation> group) {
		return group.stream().filter(craftable).distinct().toList();
	}

	/** @return null if there is no such slot */
	private List<ResourceLocation> group(List<List<ResourceLocation>> groups, int slot) {
		return slot < 0 ? null : groups.stream().filter(group -> !shown(group).isEmpty()).skip(slot).findFirst().orElse(null);
	}

	/** Where a group has to be inserted to become this slot. Last means behind the groups that are not shown, too. */
	private int indexFor(List<List<ResourceLocation>> groups, int position) {
		int slot = 0;
		for (int index = 0; index < groups.size(); index++) {
			if (!shown(groups.get(index)).isEmpty() && slot++ >= position) {
				return index;
			}
		}
		return groups.size();
	}

	/**
	 * Starts with "my_", because the player's tabs apply on every server: a tab named Redstone would otherwise replace
	 * another server's own tab with the ID "redstone".
	 */
	private String newId(String name) {
		// To upper case and back also turns letters such as the German sharp s into plain ones.
		String plain = MARKS.matcher(Normalizer.normalize(name, Normalizer.Form.NFKD)).replaceAll("").toUpperCase(Locale.ROOT).toLowerCase(Locale.ROOT);
		String part = NOT_FOR_IDS.matcher(plain).replaceAll("_");
		part = part.substring(0, Math.min(part.length(), MAX_NAME_PART));
		part = part.replaceAll("^_+|_+$", "");
		String start = "my_" + (part.isEmpty() ? "tab" : part);

		// A file that cannot be read may hold the tab it is named after.
		Set<String> fileNames = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
		fileNames.addAll(folder.names());
		for (int number = 1;; number++) {
			String id = number == 1 ? start : start + "_" + number;
			if (!current.containsKey(id) && !base.containsKey(id) && !files.containsKey(id) && !id.equals(Favorites.TAB_ID)
					&& !fileNames.contains(id + ".json")) {
				return id;
			}
		}
	}
}
