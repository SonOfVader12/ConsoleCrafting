package io.github.sonofvader12.consolecrafting.tabs;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import com.google.gson.TypeAdapter;
import com.google.gson.stream.JsonReader;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

/** Reads the JSON of one tab. Does not check that the items exist, because their mod may not be installed. */
public final class TabParser {
	static final TypeAdapter<JsonElement> JSON = new Gson().getAdapter(JsonElement.class);

	private TabParser() {
	}

	/** @throws IllegalArgumentException with a reason fit for the log */
	public static TabDefinition parse(String text) {
		JsonObject json = readObject(text);
		return new TabDefinition(
				string(field(json, "id"), "\"id\""),
				string(field(json, "name"), "\"name\""),
				itemId(field(json, "icon"), "\"icon\""),
				integer(field(json, "order"), "\"order\""),
				groups(field(json, "groups")));
	}

	/** @throws IllegalArgumentException with a reason fit for the log */
	static JsonObject readObject(String text) {
		if (readJson(text) instanceof JsonObject json) {
			return json;
		}
		throw new IllegalArgumentException("the file must contain one JSON object");
	}

	private static JsonElement readJson(String text) {
		// Some Windows editors start UTF-8 files with a byte order mark.
		JsonReader reader = new JsonReader(new StringReader(text.startsWith("\uFEFF") ? text.substring(1) : text));
		try {
			// JsonParser would accept broken JSON, such as unquoted names.
			JsonElement json = JSON.read(reader);
			// Throws if anything follows the object.
			reader.peek();
			return json;
		} catch (IOException | JsonParseException | NumberFormatException e) {
			// Gson's advice is for programmers, not for someone editing a tab file.
			String reason = e.getMessage().replace("Use JsonReader.setLenient(true) to accept malformed JSON", "mistake");
			throw new IllegalArgumentException("invalid JSON: " + reason, e);
		}
	}

	private static JsonElement field(JsonObject json, String name) {
		JsonElement value = json.get(name);
		if (value == null) {
			throw new IllegalArgumentException("\"" + name + "\" is missing");
		}
		return value;
	}

	private static String string(JsonElement value, String where) {
		if (value instanceof JsonPrimitive primitive && primitive.isString()) {
			return primitive.getAsString();
		}
		throw new IllegalArgumentException(where + " must be text");
	}

	private static int integer(JsonElement value, String where) {
		if (value instanceof JsonPrimitive primitive && primitive.isNumber()) {
			try {
				return primitive.getAsBigDecimal().intValueExact();
			} catch (ArithmeticException | NumberFormatException e) {
				// Reported below.
			}
		}
		throw new IllegalArgumentException(where + " must be a whole number");
	}

	private static JsonArray array(JsonElement value, String where) {
		if (value instanceof JsonArray array) {
			return array;
		}
		throw new IllegalArgumentException(where + " must be a list");
	}

	private static ResourceLocation itemId(JsonElement value, String where) {
		String text = string(value, where);
		ResourceLocation id = ResourceLocation.tryParse(text);
		if (id == null || id.getPath().isEmpty()) {
			throw new IllegalArgumentException(where + " is not a valid item ID: " + text);
		}
		return id;
	}

	private static List<List<ResourceLocation>> groups(JsonElement value) {
		List<List<ResourceLocation>> groups = new ArrayList<>();
		for (JsonElement groupJson : array(value, "\"groups\"")) {
			String where = "group " + (groups.size() + 1);
			List<ResourceLocation> group = new ArrayList<>();
			for (JsonElement item : array(groupJson, where)) {
				group.add(itemId(item, where + ", item " + (group.size() + 1)));
			}
			groups.add(group);
		}
		return groups;
	}
}
