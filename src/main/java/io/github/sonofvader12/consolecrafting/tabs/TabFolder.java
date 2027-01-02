package io.github.sonofvader12.consolecrafting.tabs;

import io.github.sonofvader12.consolecrafting.ConsoleCrafting;
import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Every tab file in a folder, as it was when it was read.
 *
 * @param files the tabs in use, each with its own ID
 * @param skipped the tab files that are not in use. Nothing may change them, except that
 *        {@link TabFiles#resetEverything} moves the duplicates
 * @param names everything in the folder, tab file or not
 * @param folderProblem why the folder itself could not be read, in which case the rest is empty
 */
public record TabFolder(Path folder, List<TabFile> files, List<Skipped> skipped, List<String> names, Optional<String> folderProblem) {
	private static final String BUILT_IN_PATH = ConsoleCrafting.MOD_ID + "/default_tabs";

	/** @param duplicate the readable tab, if the only problem is that an earlier file has the same ID */
	public record Skipped(String fileName, String reason, Optional<TabFile> duplicate) {
	}

	public static TabLayout builtIn() {
		Path folder = FabricLoader.getInstance().getModContainer(ConsoleCrafting.MOD_ID)
				.flatMap(mod -> mod.findPath(BUILT_IN_PATH))
				.orElseThrow(() -> new IllegalStateException("The built-in tabs are missing from the mod"));
		return new TabLayout(read(folder).logProblems().tabs());
	}

	/** The server's or player's own tabs, depending on which one is running this. */
	public static List<TabDefinition> configured() {
		return read(configFolder()).logProblems().tabs();
	}

	/** Where {@link #configured} looks. May not exist. */
	public static Path configFolder() {
		return FabricLoader.getInstance().getConfigDir().resolve(ConsoleCrafting.MOD_ID).resolve("tabs");
	}

	public static TabFolder read(Path folder) {
		if (!Files.isDirectory(folder)) {
			return new TabFolder(folder, List.of(), List.of(), List.of(), Optional.empty());
		}

		List<Path> entries;
		try (Stream<Path> found = Files.list(folder)) {
			// Folder order differs between systems, and it decides which duplicate wins.
			entries = found.sorted(Comparator.comparing(file -> file.getFileName().toString())).toList();
		} catch (IOException | RuntimeException e) {
			return new TabFolder(folder, List.of(), List.of(), List.of(), Optional.of(e.toString()));
		}

		Map<String, TabFile> files = new LinkedHashMap<>();
		List<Skipped> skipped = new ArrayList<>();
		for (Path file : entries) {
			String fileName = file.getFileName().toString();
			if (!fileName.toLowerCase(Locale.ROOT).endsWith(".json") || !Files.isRegularFile(file)) {
				continue;
			}
			try {
				String content = Files.readString(file);
				TabFile read = new TabFile(file, content, TabParser.parse(content));
				TabFile earlier = files.putIfAbsent(read.tab().id(), read);
				if (earlier != null) {
					skipped.add(new Skipped(fileName, earlier.fileName() + " already has the id \"" + read.tab().id() + "\"", Optional.of(read)));
				}
			} catch (CharacterCodingException e) {
				skipped.add(new Skipped(fileName, "it is not saved as UTF-8", Optional.empty()));
			} catch (IOException | IllegalArgumentException e) {
				skipped.add(new Skipped(fileName, e instanceof IOException ? e.toString() : e.getMessage(), Optional.empty()));
			}
		}
		List<String> names = entries.stream().map(entry -> entry.getFileName().toString()).toList();
		return new TabFolder(folder, List.copyOf(files.values()), List.copyOf(skipped), names, Optional.empty());
	}

	public List<TabDefinition> tabs() {
		return files.stream().map(TabFile::tab).toList();
	}

	/** The file in use for a tab. */
	public Optional<TabFile> file(String id) {
		return files.stream().filter(file -> file.tab().id().equals(id)).findFirst();
	}

	/** One line for the log about each file that is not in use. */
	public List<String> problems() {
		List<String> problems = new ArrayList<>();
		folderProblem.ifPresent(problem -> problems.add("Could not read the tab folder " + folder + ": " + problem));
		skipped.forEach(file -> problems.add("Skipped tab file " + file.fileName() + ": " + file.reason()));
		return problems;
	}

	private TabFolder logProblems() {
		problems().forEach(ConsoleCrafting.LOGGER::warn);
		return this;
	}
}
