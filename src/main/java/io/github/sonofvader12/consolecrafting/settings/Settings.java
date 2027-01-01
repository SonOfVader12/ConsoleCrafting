package io.github.sonofvader12.consolecrafting.settings;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import com.google.gson.TypeAdapter;
import com.google.gson.stream.JsonReader;
import io.github.sonofvader12.consolecrafting.ConsoleCrafting;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.CharacterCodingException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * One player's choices and the file that keeps them. Only the client may use this; it is in common code because
 * unit tests cannot see client classes.
 */
public final class Settings {
	private static final String ENABLED = "enabled";
	private static final TypeAdapter<JsonElement> JSON = new Gson().getAdapter(JsonElement.class);

	private final Path file;
	private boolean enabled = true;

	private Settings(Path file) {
		this.file = file;
	}

	/** Never fails and never writes: a file it cannot use gives the defaults, and stays for the player to repair. */
	public static Settings load(Path file) {
		Settings settings = new Settings(file);
		try {
			settings.enabled = parseEnabled(Files.readString(file));
		} catch (NoSuchFileException e) {
			// Nothing was changed yet.
		} catch (CharacterCodingException e) {
			warnUnusable(file, "it is not saved as UTF-8");
		} catch (IOException e) {
			warnUnusable(file, e.toString());
		} catch (IllegalArgumentException e) {
			warnUnusable(file, e.getMessage());
		}
		return settings;
	}

	private static void warnUnusable(Path file, String reason) {
		ConsoleCrafting.LOGGER.warn("Using default settings instead of {}: {}", file, reason);
	}

	/** Whether crafting tables open the console screen. */
	public boolean enabled() {
		return enabled;
	}

	/** Saves at once, so the choice also survives a crash. If saving fails it still holds until the game closes. */
	public void setEnabled(boolean enabled) {
		if (this.enabled == enabled) {
			return;
		}
		this.enabled = enabled;
		try {
			save();
		} catch (IOException e) {
			ConsoleCrafting.LOGGER.error("Could not save the settings to {}", file, e);
		}
	}

	private void save() throws IOException {
		Files.createDirectories(file.getParent());
		// Written beside the real file and then moved, so a crash cannot leave half a file.
		Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
		try {
			Files.writeString(temporary, "{\n  \"" + ENABLED + "\": " + enabled + "\n}\n");
			try {
				Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
			}
		} finally {
			Files.deleteIfExists(temporary);
		}
	}

	/** @throws IllegalArgumentException with a reason fit for the log */
	static boolean parseEnabled(String text) {
		if (!(readJson(text) instanceof JsonObject json)) {
			throw new IllegalArgumentException("the file must contain one JSON object");
		}
		JsonElement value = json.get(ENABLED);
		if (value == null) {
			return true;
		}
		if (value instanceof JsonPrimitive primitive && primitive.isBoolean()) {
			return primitive.getAsBoolean();
		}
		throw new IllegalArgumentException("\"" + ENABLED + "\" must be true or false");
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
			throw new IllegalArgumentException("invalid JSON: " + e.getMessage(), e);
		}
	}
}
