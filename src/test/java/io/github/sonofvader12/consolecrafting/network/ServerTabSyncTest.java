package io.github.sonofvader12.consolecrafting.network;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.sonofvader12.consolecrafting.tabs.TabDefinition;
import io.github.sonofvader12.consolecrafting.tabs.TabLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class ServerTabSyncTest {
	private static final TabLayout BUILT_IN = new TabLayout(List.of(tab("built_in")));

	@Test
	void favoritesOfALanHostAreNotSentAndDoNotCountForTheLimit() {
		List<TabDefinition> most = new ArrayList<>(IntStream.range(1, TabLayoutPayload.MAX_TABS).mapToObj(i -> tab("t" + i)).toList());
		TabLayout expected = BUILT_IN.overriddenBy(most);
		most.add(tab("my_favorites"));

		assertEquals(expected, ServerTabSync.layoutToSend(BUILT_IN, most));
		most.add(tab("one_too_many"));
		assertEquals(BUILT_IN, ServerTabSync.layoutToSend(BUILT_IN, most));
	}

	private static TabDefinition tab(String id) {
		return new TabDefinition(id, id, ResourceLocation.parse("stick"), 1, List.of());
	}
}
