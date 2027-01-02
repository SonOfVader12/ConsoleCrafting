package io.github.sonofvader12.consolecrafting.tabs;

import io.github.sonofvader12.consolecrafting.ConsoleCrafting;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.IntFunction;
import java.util.regex.Pattern;

/**
 * Changes the files in a player's tab folder. Losing one is the worst this mod can do to a player, so everything is
 * checked and prepared beside the real files before the first of them is touched.
 */
public final class TabFiles {
	/** Beside the tab folder, where the game never looks for tabs. */
	static final String BACKUP_FOLDER = "tabs-backup";

	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
	/** Windows keeps these names for devices, whatever follows the first dot. */
	private static final Pattern RESERVED_NAME = Pattern.compile("(con|prn|aux|nul|com[0-9]|lpt[0-9])(\\..*)?");
	private static final int MAX_BACKUP_NAME_LENGTH = 100;

	/** The two steps that touch a player's files, apart so that tests can make them fail. */
	interface Disk {
		/** Without {@code replace}, fails if there is a file already. */
		default void move(Path from, Path to, boolean replace) throws IOException {
			// No fallback for a disk that cannot do this in one step: a failure halfway would lose the old file.
			if (replace) {
				Files.move(from, to, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			} else {
				Files.move(from, to);
			}
		}

		default void delete(Path file) throws IOException {
			Files.delete(file);
		}
	}

	/**
	 * @param old the file the tab is in now, or null if it gets a new one
	 * @param tab null to remove the file
	 * @param backUp whether to keep a copy of the old file. Always done before removing it
	 * @param takesItemsOut such changes are saved last, so that a failure between two tabs cannot lose an item
	 */
	record Change(String id, TabFile old, TabDefinition tab, boolean backUp, boolean takesItemsOut) {
	}

	interface Listener {
		/** @param file null if the file was removed */
		void saved(String id, TabFile file);
	}

	/** A change on its way to the disk. */
	private static final class Step {
		private final Change change;
		private final Path target;
		/** The real file if the target is a link, so that the link stays. */
		private Path destination;
		private String content;
		private Path temporary;
		private Path backup;

		private Step(Change change, Path target) {
			this.change = change;
			this.target = target;
		}

		private String fileName() {
			return target.getFileName().toString();
		}
	}

	private final Path folder;
	private final Disk disk;

	public TabFiles(Path folder) {
		this(folder, new Disk() {
		});
	}

	TabFiles(Path folder, Disk disk) {
		this.folder = folder;
		this.disk = disk;
	}

	Path folder() {
		return folder;
	}

	/**
	 * Saves the changes, or nothing if any of the files is not as it was.
	 *
	 * @param known the folder as the changes were made for it. New files get names that were free then
	 * @param listener hears about each file as soon as it has changed
	 */
	SaveResult save(TabFolder known, List<Change> changes, Listener listener) {
		List<String> saved = new ArrayList<>();
		List<Step> steps = new ArrayList<>();
		if (changes.isEmpty()) {
			return new SaveResult.Saved(saved, List.of());
		}
		TabFolder now = TabFolder.read(folder);
		if (now.folderProblem().isPresent()) {
			return new SaveResult.Failed(saved, folder.getFileName().toString(), now.folderProblem().get());
		}

		String fileName = folder.getFileName().toString();
		try {
			Set<String> usedNames = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
			usedNames.addAll(known.names());
			for (Change change : changes.stream().sorted(Comparator.comparing(Change::takesItemsOut)).toList()) {
				Step step = new Step(change, change.old() != null ? change.old().path() : folder.resolve(freeName(change.id(), usedNames)));
				fileName = step.fileName();
				Optional<SaveResult.Conflict> conflict = findConflict(step, now);
				if (conflict.isPresent()) {
					return conflict.get();
				}
				steps.add(step);
			}
			fileName = folder.getFileName().toString();
			createFolder(folder);
			for (Step step : steps) {
				fileName = step.fileName();
				prepare(step);
			}
			for (Step step : steps) {
				fileName = step.fileName();
				// Once more, as writing the backups and temporary files took time.
				Optional<SaveResult.Cause> cause = changeSince(step);
				if (cause.isPresent()) {
					return conflictWhileSaving(saved, fileName, cause.get());
				}
				try {
					apply(step);
				} catch (FileAlreadyExistsException e) {
					return conflictWhileSaving(saved, fileName, SaveResult.Cause.TAKEN);
				}
				// Kept from now on, since the old file is gone.
				step.backup = null;
				saved.add(step.change.id());
				listener.saved(step.change.id(), step.change.tab() == null ? null : new TabFile(step.target, step.content, step.change.tab()));
			}
			return new SaveResult.Saved(List.copyOf(saved), List.of());
		} catch (IOException | RuntimeException e) {
			ConsoleCrafting.LOGGER.error("Could not save the tab file {}", fileName, e);
			return new SaveResult.Failed(List.copyOf(saved), fileName, e.toString());
		} finally {
			for (Step step : steps) {
				deleteOwn(step.temporary);
				deleteOwn(step.backup);
			}
		}
	}

	private static SaveResult conflictWhileSaving(List<String> saved, String fileName, SaveResult.Cause cause) {
		return saved.isEmpty() ? new SaveResult.Conflict(fileName, cause)
				: new SaveResult.Failed(List.copyOf(saved), fileName, "the file changed while saving");
	}

	private static Optional<SaveResult.Conflict> findConflict(Step step, TabFolder now) throws IOException {
		Optional<SaveResult.Cause> cause = changeSince(step);
		if (cause.isPresent()) {
			return Optional.of(new SaveResult.Conflict(step.fileName(), cause.get()));
		}
		// Another file may have the tab's ID now, and then it is no longer this one that counts.
		return now.file(step.change.id())
				.filter(file -> !file.path().equals(step.target))
				.map(file -> new SaveResult.Conflict(file.fileName(), SaveResult.Cause.TAKEN));
	}

	private static Optional<SaveResult.Cause> changeSince(Step step) throws IOException {
		if (step.change.old() == null) {
			return exists(step.target) ? Optional.of(SaveResult.Cause.TAKEN) : Optional.empty();
		}
		return changeSince(step.change.old());
	}

	private static Optional<SaveResult.Cause> changeSince(TabFile file) throws IOException {
		try {
			boolean same = Arrays.equals(Files.readAllBytes(file.path()), file.content().getBytes(StandardCharsets.UTF_8));
			return same ? Optional.empty() : Optional.of(SaveResult.Cause.CHANGED);
		} catch (NoSuchFileException e) {
			return Optional.of(SaveResult.Cause.GONE);
		}
	}

	private void prepare(Step step) throws IOException {
		Change change = step.change;
		if (change.old() != null && (change.backUp() || change.tab() == null)) {
			step.backup = backUp(change.old());
		}
		if (change.tab() != null) {
			String oldContent = change.old() == null ? null : change.old().content();
			step.content = TabWriter.write(change.tab(), oldContent);
			step.destination = change.old() == null ? step.target : step.target.toRealPath();
			String name = step.destination.getFileName().toString();
			step.temporary = writeNew(step.destination.getParent(), number -> name + numbered(".", number) + ".tmp", step.content);
			TabWriter.check(Files.readString(step.temporary), change.tab(), oldContent);
		}
	}

	private void apply(Step step) throws IOException {
		if (step.change.tab() == null) {
			disk.delete(step.target);
		} else {
			disk.move(step.temporary, step.destination, step.change.old() != null);
			step.temporary = null;
		}
	}

	private Path backUp(TabFile file) throws IOException {
		Path backups = folder.resolveSibling(BACKUP_FOLDER);
		createFolder(backups);
		String name = file.fileName().substring(0, file.fileName().length() - ".json".length());
		if (name.length() > MAX_BACKUP_NAME_LENGTH) {
			// Room for the time. Not through the middle of an emoji, which some disks refuse.
			name = name.substring(0, name.offsetByCodePoints(0, name.codePointCount(0, MAX_BACKUP_NAME_LENGTH) - 1));
		}
		String start = name + "-" + LocalDateTime.now().format(TIME);
		return writeNew(backups, number -> start + numbered("-", number) + ".json", file.content());
	}

	/**
	 * Moves every readable tab file to one new backup folder, Favorites and skipped duplicates included: a duplicate
	 * left behind would take the place of the file it duplicates. Everything else stays.
	 */
	public static ResetEverythingResult resetEverything(Path folder) {
		return new TabFiles(folder).resetEverything();
	}

	ResetEverythingResult resetEverything() {
		TabFolder before = TabFolder.read(folder);
		if (before.folderProblem().isPresent()) {
			return new ResetEverythingResult(List.of(), List.of(), Optional.empty(), before.folderProblem());
		}
		// Duplicates first, so that stopping halfway cannot put one in use.
		List<TabFile> files = new ArrayList<>();
		before.skipped().forEach(file -> file.duplicate().ifPresent(files::add));
		files.addAll(before.files());
		if (files.isEmpty()) {
			return new ResetEverythingResult(List.of(), before.names(), Optional.empty(), Optional.empty());
		}

		List<String> moved = new ArrayList<>();
		Path backup = null;
		String problem = null;
		try {
			backup = backUpAll(files);
			for (TabFile file : files) {
				if (changeSince(file).isPresent()) {
					throw new IOException(file.fileName() + " changed meanwhile");
				}
				disk.delete(file.path());
				moved.add(file.fileName());
			}
		} catch (IOException | RuntimeException e) {
			ConsoleCrafting.LOGGER.error("Could not reset all tabs in {}", folder, e);
			problem = e.toString();
		}
		return new ResetEverythingResult(List.copyOf(moved), TabFolder.read(folder).names(), Optional.ofNullable(backup), Optional.ofNullable(problem));
	}

	private Path backUpAll(List<TabFile> files) throws IOException {
		Path backups = folder.resolveSibling(BACKUP_FOLDER);
		createFolder(backups);
		String time = LocalDateTime.now().format(TIME);
		Path backup = null;
		for (int number = 1; backup == null; number++) {
			Path candidate = backups.resolve(time + numbered("-", number));
			if (!exists(candidate)) {
				backup = Files.createDirectory(candidate);
			}
		}
		List<Path> written = new ArrayList<>();
		try {
			for (TabFile file : files) {
				String name = file.fileName();
				written.add(writeNew(backup, number -> number == 1 ? name : number + "-" + name, file.content()));
			}
			return backup;
		} catch (IOException | RuntimeException e) {
			written.forEach(TabFiles::deleteOwn);
			deleteOwn(backup);
			throw e;
		}
	}

	/** @param usedNames ignores case, as some disks do. The result is added to it */
	private static String freeName(String id, Set<String> usedNames) {
		String start = RESERVED_NAME.matcher(id).matches() ? "tab_" + id : id;
		for (int number = 1;; number++) {
			String name = start + numbered("_", number) + ".json";
			if (usedNames.add(name)) {
				return name;
			}
		}
	}

	private static String numbered(String separator, int number) {
		return number == 1 ? "" : separator + number;
	}

	/** Writes a file under the first of the numbered names that is free, and checks that it arrived on the disk. */
	private static Path writeNew(Path folder, IntFunction<String> names, String content) throws IOException {
		byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
		int number = 1;
		while (exists(folder.resolve(names.apply(number)))) {
			number++;
		}
		Path file = folder.resolve(names.apply(number));
		// Fails if the name was taken meanwhile, before anything here could remove that file.
		Files.createFile(file);
		try {
			try (FileChannel channel = FileChannel.open(file, StandardOpenOption.WRITE)) {
				ByteBuffer buffer = ByteBuffer.wrap(bytes);
				while (buffer.hasRemaining()) {
					channel.write(buffer);
				}
				// Otherwise a power cut could leave an empty file after the old one is already replaced.
				channel.force(true);
			}
			if (!Arrays.equals(Files.readAllBytes(file), bytes)) {
				throw new IOException(file + " does not hold what was written to it");
			}
		} catch (IOException | RuntimeException e) {
			deleteOwn(file);
			throw e;
		}
		return file;
	}

	private static void createFolder(Path folder) throws IOException {
		// The folder may be a link to one.
		if (!Files.isDirectory(folder)) {
			Files.createDirectories(folder);
		}
	}

	/** Also true for a link that leads nowhere. */
	private static boolean exists(Path file) {
		return Files.exists(file, LinkOption.NOFOLLOW_LINKS);
	}

	/** Only for files this class made itself. */
	private static void deleteOwn(Path file) {
		if (file != null) {
			try {
				Files.deleteIfExists(file);
			} catch (IOException e) {
				ConsoleCrafting.LOGGER.warn("Could not remove {}", file, e);
			}
		}
	}
}
