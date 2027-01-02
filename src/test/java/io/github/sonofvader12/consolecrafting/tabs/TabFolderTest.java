package io.github.sonofvader12.consolecrafting.tabs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TabFolderTest {
	@TempDir
	Path folder;

	@Test
	void missingFolderHasNoTabs() {
		TabFolder read = TabFolder.read(folder.resolve("absent"));

		assertEquals(List.of(), read.tabs());
		assertEquals(List.of(), read.problems());
	}

	@Test
	void brokenFilesAreReportedByNameAndSkipped() throws IOException {
		write("a.json", "{ nonsense");
		write("b.json", json("good", "Good"));
		write("c.json", json("bad", "Bad").replace("\"order\"", "\"oder\""));
		write("notes.txt", "not a tab");
		Files.write(folder.resolve("d.json"), json("latin", "Poké").getBytes(StandardCharsets.ISO_8859_1));
		Files.createDirectory(folder.resolve("folder.json"));

		TabFolder read = TabFolder.read(folder);

		assertEquals(List.of(tab("good", "Good")), read.tabs());
		assertEquals(3, read.problems().size(), read.problems().toString());
		assertTrue(read.problems().get(0).startsWith("Skipped tab file a.json: invalid JSON"), read.problems().get(0));
		assertEquals("Skipped tab file c.json: \"order\" is missing", read.problems().get(1));
		assertEquals("Skipped tab file d.json: it is not saved as UTF-8", read.problems().get(2));
	}

	@Test
	void firstFileNameWinsADuplicateId() throws IOException {
		write("b.json", json("same", "Second"));
		write("a.json", json("same", "First"));

		TabFolder read = TabFolder.read(folder);

		assertEquals(List.of(tab("same", "First")), read.tabs());
		assertEquals(List.of("Skipped tab file b.json: a.json already has the id \"same\""), read.problems());
	}

	@Test
	void overridesReplaceAddAndHide() throws IOException {
		TabLayout server = new TabLayout(List.of(tab("one", "Server one"), tab("two", "Server two"), tab("three", "Server three")));
		write("one.json", json("one", "My one"));
		write("new.json", json("four", "My four"));
		write("hide.json", json("two", "Hidden").replace("[[\"stick\"]]", "[]"));

		TabLayout merged = server.overriddenBy(TabFolder.read(folder).tabs());

		assertEquals(List.of(
				tab("one", "My one"),
				new TabDefinition("two", "Hidden", ResourceLocation.parse("stick"), 1, List.of()),
				tab("three", "Server three"),
				tab("four", "My four")), merged.tabs());
	}

	@Test
	void brokenOverrideKeepsTheServerTab() throws IOException {
		TabLayout server = new TabLayout(List.of(tab("one", "Server one")));
		write("one.json", json("one", "My one").replace("1,", "\"first\","));

		TabFolder read = TabFolder.read(folder);

		assertEquals(1, read.problems().size());
		assertEquals(server, server.overriddenBy(read.tabs()));
	}

	private void write(String name, String content) throws IOException {
		Files.writeString(folder.resolve(name), content);
	}

	private static String json(String id, String name) {
		return "{\"id\": \"" + id + "\", \"name\": \"" + name + "\", \"icon\": \"stick\", \"order\": 1, \"groups\": [[\"stick\"]]}";
	}

	private static TabDefinition tab(String id, String name) {
		ResourceLocation stick = ResourceLocation.parse("stick");
		return new TabDefinition(id, name, stick, 1, List.of(List.of(stick)));
	}
}
