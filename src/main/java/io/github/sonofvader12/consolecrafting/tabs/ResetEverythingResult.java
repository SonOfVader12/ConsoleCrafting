package io.github.sonofvader12.consolecrafting.tabs;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * What came of moving all tab files away.
 *
 * @param moved the files that are only in the backup now
 * @param left everything still in the tab folder, such as files that cannot be read
 * @param backup the folder with the moved files, or empty if none was needed or possible
 * @param problem why it stopped early, or empty if every readable tab file was moved
 */
public record ResetEverythingResult(List<String> moved, List<String> left, Optional<Path> backup, Optional<String> problem) {
}
