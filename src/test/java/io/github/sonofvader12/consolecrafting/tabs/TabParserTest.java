package io.github.sonofvader12.consolecrafting.tabs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.regex.Matcher;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class TabParserTest {
	private static final String VALID = """
			{
			  "id": "poke_balls",
			  "name": "Poké Balls",
			  "icon": "cobblemon:poke_ball",
			  "order": 10,
			  "groups": [["cobblemon:poke_ball", "stick"], ["cobblemon:great_ball"]]
			}""";

	@Test
	void readsEveryField() {
		TabDefinition expected = new TabDefinition("poke_balls", "Poké Balls", ResourceLocation.parse("cobblemon:poke_ball"), 10, List.of(
				List.of(ResourceLocation.parse("cobblemon:poke_ball"), ResourceLocation.parse("minecraft:stick")),
				List.of(ResourceLocation.parse("cobblemon:great_ball"))));

		assertEquals(expected, TabParser.parse(VALID));
		assertEquals(expected, TabParser.parse("\uFEFF" + VALID), "a byte order mark is ignored");
	}

	@Test
	void emptyGroupsAreValid() {
		assertEquals(List.of(), TabParser.parse(withField("groups", "[]")).groups());
	}

	@Test
	void rejectsBadFields() {
		assertRejected(withField("id", "5"), "\"id\" must be text");
		assertRejected(withField("id", "\"Poke Balls\""), "\"id\" may only use");
		assertRejected(withField("id", "\"auto:minecraft\""), "\"id\" may only use");
		assertRejected(withField("id", "\"\""), "\"id\" may only use");
		assertRejected(withField("name", "null"), "\"name\" must be text");
		assertRejected(withField("name", "\" \""), "\"name\" is blank");
		assertRejected(withField("icon", "\"Not An Item\""), "\"icon\" is not a valid item ID: Not An Item");
		assertRejected(withField("icon", "[]"), "\"icon\" must be text");
		assertRejected(withField("order", "\"10\""), "\"order\" must be a whole number");
		assertRejected(withField("order", "1.5"), "\"order\" must be a whole number");
		assertRejected(withField("order", "99999999999"), "\"order\" must be a whole number");
		assertRejected(withField("groups", "{}"), "\"groups\" must be a list");
		assertRejected(withField("groups", "[\"stick\"]"), "group 1 must be a list");
		assertRejected(withField("groups", "[[], [\"stick\", 3]]"), "group 2, item 2 must be text");
		assertRejected(withField("groups", "[[\"#planks\"]]"), "group 1, item 1 is not a valid item ID: #planks");
		assertRejected(withField("groups", "[[\"minecraft:\"]]"), "group 1, item 1 is not a valid item ID: minecraft:");
	}

	@Test
	void rejectsMissingFields() {
		for (String field : List.of("id", "name", "icon", "order", "groups")) {
			assertRejected(VALID.replace("\"" + field + "\"", "\"other\""), "\"" + field + "\" is missing");
		}
	}

	@Test
	void rejectsBadJson() {
		assertRejected("", "invalid JSON");
		assertRejected("{", "invalid JSON");
		assertRejected(VALID.replace("\"id\"", "id"), "invalid JSON");
		assertRejected(VALID + "{}", "invalid JSON: mistake at line 7 column 3");
		assertRejected("[]", "must contain one JSON object");
		assertRejected("null", "must contain one JSON object");
	}

	@Test
	void rejectsOversizedTabs() {
		assertRejected(withField("id", '"' + "a".repeat(65) + '"'), "\"id\" is longer than 64");
		assertRejected(withField("name", '"' + "a".repeat(65) + '"'), "\"name\" is longer than 64");
		assertRejected(withField("icon", '"' + "a".repeat(300) + '"'), "item ID is longer than 256");
		assertRejected(withField("groups", "[[\"" + "a".repeat(300) + "\"]]"), "item ID is longer than 256");
		assertRejected(withField("groups", "[" + "[],".repeat(512) + "[]]"), "more than 512 groups");
		assertRejected(withField("groups", "[[" + "\"stick\",".repeat(256) + "\"stick\"]]"), "more than 256 items");
	}

	private static String withField(String field, String value) {
		String changed = VALID.replaceFirst("(?m)^(\\s*\"" + field + "\": ).*?(,?)$",
				"$1" + Matcher.quoteReplacement(value) + "$2");
		assertTrue(!changed.equals(VALID), "test setup: " + field + " should change");
		return changed;
	}

	private static void assertRejected(String json, String reason) {
		String message = assertThrows(IllegalArgumentException.class, () -> TabParser.parse(json)).getMessage();
		assertTrue(message.contains(reason), message);
	}
}
