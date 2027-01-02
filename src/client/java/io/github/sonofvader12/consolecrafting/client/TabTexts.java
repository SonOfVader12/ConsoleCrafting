package io.github.sonofvader12.consolecrafting.client;

import io.github.sonofvader12.consolecrafting.tabs.EditResult;
import io.github.sonofvader12.consolecrafting.tabs.TabDraft;
import io.github.sonofvader12.consolecrafting.tabs.TabDefinition;
import io.github.sonofvader12.consolecrafting.tabs.TabFolder;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Texts that the screens about tabs have in common. All of them must fit 320x240. */
final class TabTexts {
	private static final int MAX_LISTED = 4;
	private static final int MAX_LENGTH = 110;
	private static final int MAX_NAME = 20;

	private TabTexts() {
	}

	/** Why an edit was not made. */
	static Component problem(EditResult result) {
		return Component.translatable("consolecrafting.editor.result." + result.name().toLowerCase(Locale.ROOT));
	}

	/** For reasons and paths that come from elsewhere and can be of any length. */
	static String shorten(String text) {
		String line = text.replaceAll("\\s+", " ");
		return line.length() <= MAX_LENGTH ? line : line.substring(0, line.offsetByCodePoints(0, line.codePointCount(0, MAX_LENGTH))) + "...";
	}

	/** For messages of three lines with several names in them. */
	static String shortName(String name) {
		return name.codePointCount(0, name.length()) <= MAX_NAME ? name : name.substring(0, name.offsetByCodePoints(0, MAX_NAME - 2)).strip() + "...";
	}

	/** The first few, and how many more. */
	static Component list(List<String> names) {
		MutableComponent list = Component.literal(String.join(", ", names.stream().limit(MAX_LISTED).map(TabTexts::shorten).toList()));
		return names.size() <= MAX_LISTED ? list
				: Component.translatable("consolecrafting.editor.and_more", list, names.size() - MAX_LISTED);
	}

	static Component tabNames(TabDraft draft, List<String> ids) {
		return list(ids.stream().map(id -> draft.tab(id).map(TabDefinition::name).orElse(id)).toList());
	}

	static Component skippedFiles(List<TabFolder.Skipped> files) {
		MutableComponent text = Component.translatable("consolecrafting.editor.skipped");
		files.stream().limit(MAX_LISTED).forEach(file -> text.append("\n").append(shorten(file.fileName() + ": " + file.reason())));
		if (files.size() > MAX_LISTED) {
			text.append("\n").append(Component.translatable("consolecrafting.editor.skipped.more", files.size() - MAX_LISTED));
		}
		return text;
	}
}
