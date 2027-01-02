package io.github.sonofvader12.consolecrafting.tabs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class TabWriterTest {
	private static final ResourceLocation STICK = ResourceLocation.parse("stick");

	@Test
	void looksLikeTheBuiltInFiles() throws IOException {
		TabDefinition tab = new TabDefinition("a", "Poké <'&\"> \u2605", STICK, -5, TabTestFiles.groups("x:one/stick torch"));

		assertEquals("""
				{
				  "id": "a",
				  "name": "Poké <'&\\"> \u2605",
				  "icon": "minecraft:stick",
				  "order": -5,
				  "groups": [
				    ["x:one", "minecraft:stick"],
				    ["minecraft:torch"]
				  ]
				}
				""", TabWriter.write(tab, null));
	}

	@Test
	void everyBuiltInTabReadsBackEqual() throws IOException {
		for (TabDefinition tab : TabFolder.builtIn().tabs()) {
			assertEquals(tab, TabParser.parse(TabWriter.write(tab, null)));
		}
	}

	@Test
	void emptyTabsAndEmptyGroupsAreKept() throws IOException {
		TabDefinition hidden = new TabDefinition("a", "A", STICK, 1, List.of());
		TabDefinition odd = new TabDefinition("a", "A", STICK, 1, List.of(List.of(), List.of(STICK), List.of()));

		assertTrue(TabWriter.write(hidden, null).contains("\"groups\": []\n"));
		assertEquals(odd, TabParser.parse(TabWriter.write(odd, null)));
	}

	@Test
	void unknownFieldsAndTheOrderOfFieldsAreKept() throws IOException {
		String old = "\uFEFF{\"note\": \"<it's> é\", \"groups\": [], \"id\": \"a\", \"nothing\": null, \"order\": 1, \"name\": \"A\","
				+ " \"more\": {\"list\": [1.50, 1e5, 12345678901234567890, true], \"empty\": {}}, \"icon\": \"stick\"}";

		assertEquals("""
				{
				  "note": "<it's> é",
				  "groups": [
				    ["minecraft:stick"]
				  ],
				  "id": "a",
				  "nothing": null,
				  "order": 7,
				  "name": "B",
				  "more": {
				    "list": [
				      1.50,
				      1e5,
				      12345678901234567890,
				      true
				    ],
				    "empty": {}
				  },
				  "icon": "minecraft:stick"
				}
				""", TabWriter.write(new TabDefinition("a", "B", STICK, 7, List.of(List.of(STICK))), old));
	}

	/** The name field of a screen can cut an emoji in two. */
	@Test
	void halfAnEmojiSurvivesAsUtf8() throws IOException {
		TabDefinition tab = new TabDefinition("a", "x\uD83D", STICK, 1, List.of());
		byte[] bytes = TabWriter.write(tab, "{\"note\": \"\\ude00 \uD83D\uDE00\"}").getBytes(StandardCharsets.UTF_8);
		String text = new String(bytes, StandardCharsets.UTF_8);

		assertEquals(tab, TabParser.parse(text));
		assertTrue(text.contains("\\ude00 \uD83D\uDE00"), text);
	}

	@Test
	void textThatIsNotTheTabIsRefused() throws IOException {
		TabDefinition tab = new TabDefinition("a", "A", STICK, 1, List.of());
		String text = TabWriter.write(tab, null);

		assertThrows(IOException.class, () -> TabWriter.check(text.replace("1", "2"), tab, null));
		assertThrows(IOException.class, () -> TabWriter.check(text, tab, "{\"note\": 1}"));
		assertThrows(IOException.class, () -> TabWriter.check(text.substring(1), tab, null));
	}
}
