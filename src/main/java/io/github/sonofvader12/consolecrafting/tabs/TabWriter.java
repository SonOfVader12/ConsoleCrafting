package io.github.sonofvader12.consolecrafting.tabs;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.google.gson.stream.JsonWriter;
import java.io.IOException;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import net.minecraft.resources.ResourceLocation;

/** Writes the JSON of one tab in the layout of the built-in files, and checks that it reads back the same. */
final class TabWriter {
	private static final List<String> FIELDS = List.of("id", "name", "icon", "order", "groups");

	private TabWriter() {
	}

	/**
	 * @param oldContent the file this replaces, whose unknown fields and field order are kept, or null
	 * @throws IOException if the result would not read back as the same tab
	 */
	static String write(TabDefinition tab, String oldContent) throws IOException {
		JsonObject json = oldContent == null ? new JsonObject() : TabParser.readObject(oldContent);
		// Replacing a value keeps its place.
		json.addProperty("id", tab.id());
		json.addProperty("name", tab.name());
		json.addProperty("icon", tab.icon().toString());
		json.addProperty("order", tab.order());
		json.add("groups", null);

		List<String> fields = new ArrayList<>();
		for (String field : json.keySet()) {
			String value = field.equals("groups") ? groups(tab.groups()) : json(json.get(field)).replace("\n", "\n  ");
			fields.add("  " + json(new JsonPrimitive(field)) + ": " + value);
		}
		String text = escapeHalfCharacters("{\n" + String.join(",\n", fields) + "\n}\n");
		check(text, tab, oldContent);
		return text;
	}

	/** @throws IOException if the text is not this tab, with the unknown fields of the old file */
	static void check(String text, TabDefinition tab, String oldContent) throws IOException {
		try {
			if (TabParser.parse(text).equals(tab) && unknownFields(text).equals(oldContent == null ? new JsonObject() : unknownFields(oldContent))) {
				return;
			}
		} catch (IllegalArgumentException e) {
			throw new IOException("the tab \"" + tab.id() + "\" would not read back: " + e.getMessage(), e);
		}
		throw new IOException("the tab \"" + tab.id() + "\" would not read back the same");
	}

	private static JsonObject unknownFields(String text) {
		JsonObject json = TabParser.readObject(text);
		FIELDS.forEach(json::remove);
		return json;
	}

	private static String groups(List<List<ResourceLocation>> groups) throws IOException {
		if (groups.isEmpty()) {
			return "[]";
		}
		List<String> lines = new ArrayList<>();
		for (List<ResourceLocation> group : groups) {
			// Item IDs have no characters that need escaping.
			lines.add(group.stream().map(item -> '"' + item.toString() + '"').collect(Collectors.joining(", ", "    [", "]")));
		}
		return "[\n" + String.join(",\n", lines) + "\n  ]";
	}

	private static String json(JsonElement value) throws IOException {
		StringWriter text = new StringWriter();
		// Unlike Gson itself, a plain writer keeps nulls and leaves characters such as < and ' alone.
		JsonWriter writer = new JsonWriter(text);
		writer.setIndent("  ");
		TabParser.JSON.write(writer, value);
		return text.toString();
	}

	/** Half of a surrogate pair, left when a name is cut off inside an emoji, cannot be written as UTF-8. */
	private static String escapeHalfCharacters(String text) {
		StringBuilder escaped = new StringBuilder();
		text.codePoints().forEach(character -> {
			if (character >= Character.MIN_SURROGATE && character <= Character.MAX_SURROGATE) {
				escaped.append(String.format("\\u%04x", character));
			} else {
				escaped.appendCodePoint(character);
			}
		});
		return escaped.toString();
	}
}
