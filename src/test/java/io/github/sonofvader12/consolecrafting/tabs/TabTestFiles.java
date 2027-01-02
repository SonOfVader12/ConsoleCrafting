package io.github.sonofvader12.consolecrafting.tabs;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;

/** Tabs in short: slots are separated by spaces and their items by slashes, as in {@code "oak/birch stick"}. */
final class TabTestFiles {
	private TabTestFiles() {
	}

	static TabDefinition tab(String id, int order, String groups) {
		return new TabDefinition(id, "Tab " + id.substring(0, Math.min(id.length(), 50)), ResourceLocation.parse("stick"), order, groups(groups));
	}

	static List<List<ResourceLocation>> groups(String groups) {
		return groups.isEmpty() ? List.of()
				: Arrays.stream(groups.split(" ")).map(group -> Arrays.stream(group.split("/")).map(ResourceLocation::parse).toList()).toList();
	}

	static String describe(List<List<ResourceLocation>> groups) {
		return groups.stream().map(group -> group.stream()
				.map(item -> item.getNamespace().equals("minecraft") ? item.getPath() : item.toString())
				.collect(Collectors.joining("/"))).collect(Collectors.joining(" "));
	}

	static void write(Path folder, String name, TabDefinition tab) throws IOException {
		Files.writeString(folder.resolve(name), TabWriter.write(tab, null));
	}

	/** Every file below a folder with its exact bytes, and every folder. */
	static Map<String, String> snapshot(Path folder) throws IOException {
		Map<String, String> found = new TreeMap<>();
		try (Stream<Path> entries = Files.walk(folder)) {
			for (Path entry : entries.toList()) {
				found.put(folder.relativize(entry).toString().replace('\\', '/'), Files.isRegularFile(entry, LinkOption.NOFOLLOW_LINKS)
						? new String(Files.readAllBytes(entry), StandardCharsets.ISO_8859_1) : "not a file");
			}
		}
		return found;
	}

	/** The names of files and folders that are not the same in both. */
	static List<String> changed(Map<String, String> before, Map<String, String> after) {
		TreeMap<String, String> all = new TreeMap<>(before);
		all.putAll(after);
		return all.keySet().stream().filter(name -> !after.getOrDefault(name, "absent").equals(before.getOrDefault(name, "absent"))).toList();
	}
}
