package io.github.sonofvader12.consolecrafting.tabs;

import io.github.sonofvader12.consolecrafting.ConsoleCrafting;
import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;

/** Reads every tab file in a folder. Broken files are left out and described in {@code problems}. */
public record TabFolder(List<TabDefinition> tabs, List<String> problems) {
	private static final String BUILT_IN_PATH = ConsoleCrafting.MOD_ID + "/default_tabs";

	public static TabLayout builtIn() {
		Path folder = FabricLoader.getInstance().getModContainer(ConsoleCrafting.MOD_ID)
				.flatMap(mod -> mod.findPath(BUILT_IN_PATH))
				.orElseThrow(() -> new IllegalStateException("The built-in tabs are missing from the mod"));
		return new TabLayout(read(folder).logProblems().tabs());
	}

	/** The server's or player's own tabs, depending on which one is running this. */
	public static List<TabDefinition> configured() {
		return read(FabricLoader.getInstance().getConfigDir().resolve(ConsoleCrafting.MOD_ID).resolve("tabs")).logProblems().tabs();
	}

	public static TabFolder read(Path folder) {
		List<TabDefinition> tabs = new ArrayList<>();
		List<String> problems = new ArrayList<>();
		if (!Files.isDirectory(folder)) {
			return new TabFolder(tabs, problems);
		}

		List<Path> files;
		try (Stream<Path> found = Files.list(folder)) {
			files = found
					.filter(file -> file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".json") && Files.isRegularFile(file))
					// Folder order differs between systems, and it decides which duplicate wins.
					.sorted(Comparator.comparing(file -> file.getFileName().toString()))
					.toList();
		} catch (IOException e) {
			problems.add("Could not read the tab folder " + folder + ": " + e);
			return new TabFolder(tabs, problems);
		}

		Map<String, String> fileById = new HashMap<>();
		for (Path file : files) {
			String fileName = file.getFileName().toString();
			try {
				TabDefinition tab = TabParser.parse(Files.readString(file));
				String earlierFile = fileById.putIfAbsent(tab.id(), fileName);
				if (earlierFile == null) {
					tabs.add(tab);
				} else {
					problems.add("Skipped tab file " + fileName + ": " + earlierFile + " already has the id \"" + tab.id() + "\"");
				}
			} catch (CharacterCodingException e) {
				problems.add("Skipped tab file " + fileName + ": it is not saved as UTF-8");
			} catch (IOException | IllegalArgumentException e) {
				problems.add("Skipped tab file " + fileName + ": " + (e instanceof IOException ? e : e.getMessage()));
			}
		}
		return new TabFolder(tabs, problems);
	}

	private TabFolder logProblems() {
		problems.forEach(ConsoleCrafting.LOGGER::warn);
		return this;
	}
}
