package io.github.sonofvader12.consolecrafting.settings;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SettingsTest {
	@TempDir
	Path config;

	private Path file;

	@BeforeEach
	void setUp() {
		file = config.resolve("consolecrafting").resolve("settings.json");
	}

	@Test
	void missingFileMeansDefaultsAndIsNotCreated() {
		assertTrue(Settings.load(file).enabled());
		assertFalse(Files.exists(file.getParent()));
	}

	@Test
	void savingCreatesTheFolderAndLeavesOnlyTheSettingsFile() throws IOException {
		Settings.load(file).setEnabled(false);

		try (var files = Files.list(file.getParent())) {
			assertEquals(List.of(file), files.toList());
		}
	}

	@Test
	void choiceSurvivesReloading() {
		Settings.load(file).setEnabled(false);
		Settings reloaded = Settings.load(file);
		assertFalse(reloaded.enabled());

		reloaded.setEnabled(true);
		assertTrue(Settings.load(file).enabled());
	}

	@Test
	void unusableFileMeansDefaultsAndStaysUntilAChange() throws IOException {
		for (String content : List.of(
				"", "{ nonsense", "{\"enabled\": false", "{\"enabled\": false} extra", "{enabled: false}",
				"null", "false", "[false]",
				"{\"enabled\": \"false\"}", "{\"enabled\": 0}", "{\"enabled\": null}", "{\"enabled\": [false]}")) {
			write(content);

			Settings settings = Settings.load(file);
			assertTrue(settings.enabled(), content);
			settings.setEnabled(true);
			assertEquals(content, Files.readString(file));

			settings.setEnabled(false);
			assertFalse(Settings.load(file).enabled(), content);
		}
	}

	@Test
	void problemsSayWhatIsWrong() {
		assertProblem("{ nonsense", "invalid JSON: ");
		assertProblem("[]", "the file must contain one JSON object");
		assertProblem("{\"enabled\": \"false\"}", "\"enabled\" must be true or false");
	}

	@Test
	void fileInAnotherEncodingMeansDefaults() throws IOException {
		Files.createDirectories(file.getParent());
		Files.write(file, "{\"enabled\": false, \"note\": \"é\"}".getBytes(StandardCharsets.ISO_8859_1));
		assertTrue(Settings.load(file).enabled());
	}

	@Test
	void unknownFieldsAndAByteOrderMarkAreAccepted() throws IOException {
		write("\uFEFF{\"future\": {\"a\": 1}, \"enabled\": false}");
		assertFalse(Settings.load(file).enabled());
	}

	@Test
	void missingFieldMeansItsDefault() throws IOException {
		write("{}");
		assertTrue(Settings.load(file).enabled());
	}

	@Test
	void failedSaveKeepsTheChoiceForThisSession() throws IOException {
		// A file where the folder should be.
		Files.writeString(file.getParent(), "in the way");
		Settings settings = Settings.load(file);

		assertDoesNotThrow(() -> settings.setEnabled(false));
		assertFalse(settings.enabled());
		assertEquals("in the way", Files.readString(file.getParent()));
	}

	@Test
	void failedReplaceLeavesNoTemporaryFile() throws IOException {
		// A folder with something in it cannot be replaced.
		Files.createDirectories(file);
		Files.writeString(file.resolve("inside"), "");
		Settings settings = Settings.load(file);
		assertTrue(settings.enabled());

		assertDoesNotThrow(() -> settings.setEnabled(false));
		assertFalse(settings.enabled());
		try (var files = Files.list(file.getParent())) {
			assertEquals(List.of(file), files.toList());
		}
	}

	private void write(String content) throws IOException {
		Files.createDirectories(file.getParent());
		Files.writeString(file, content);
	}

	private static void assertProblem(String content, String expected) {
		String message = assertThrows(IllegalArgumentException.class, () -> Settings.parseEnabled(content)).getMessage();
		assertTrue(message.startsWith(expected), message);
	}
}
