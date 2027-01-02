package io.github.sonofvader12.consolecrafting.tabs;

import java.nio.file.Path;

/**
 * A tab and the file it came from.
 *
 * @param content exactly what the file held when it was read, to notice a change before it is replaced
 */
public record TabFile(Path path, String content, TabDefinition tab) {
	public String fileName() {
		return path.getFileName().toString();
	}
}
