package io.github.sonofvader12.consolecrafting.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.sonofvader12.consolecrafting.tabs.TabDefinition;
import io.github.sonofvader12.consolecrafting.tabs.TabFolder;
import io.github.sonofvader12.consolecrafting.tabs.TabLayout;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import net.minecraft.network.VarInt;
import net.minecraft.network.Utf8String;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class TabLayoutPayloadTest {
	private static final ResourceLocation STICK = ResourceLocation.parse("stick");

	@Test
	void roundTripKeepsEverything() {
		TabLayout layout = TabFolder.builtIn().overriddenBy(List.of(
				new TabDefinition("hidden", "Poké ★", STICK, Integer.MIN_VALUE, List.of()),
				new TabDefinition("odd", "Odd", STICK, Integer.MAX_VALUE, List.of(List.of(), List.of(STICK, STICK)))));
		ByteBuf buffer = Unpooled.buffer();

		TabLayoutPayload.CODEC.encode(buffer, new TabLayoutPayload(layout));

		assertEquals(layout, TabLayoutPayload.CODEC.decode(buffer).layout());
		assertEquals(0, buffer.readableBytes());
		assertEquals(Optional.empty(), TabLayoutPayload.sizeProblem(layout));
	}

	@Test
	void layoutsTooBigToSendAreDetected() {
		assertEquals(Optional.empty(), TabLayoutPayload.sizeProblem(layout(128, List.of())));
		assertEquals(Optional.of("there are 129 tabs and the limit is 128"), TabLayoutPayload.sizeProblem(layout(129, List.of())));

		List<List<ResourceLocation>> bigGroups = Collections.nCopies(512, Collections.nCopies(256, STICK));
		assertTrue(TabLayoutPayload.sizeProblem(layout(1, bigGroups)).orElseThrow().startsWith("they take "));
	}

	@Test
	void hostileDataIsRejected() {
		assertDecodeFails(buffer -> VarInt.write(buffer, 129));
		assertDecodeFails(buffer -> VarInt.write(buffer, -1));
		assertDecodeFails(buffer -> buffer.writeZero(TabLayoutPayload.MAX_BYTES + 1));
		assertDecodeFails(buffer -> {
			VarInt.write(buffer, 1);
			writeTabStart(buffer, "tab");
			VarInt.write(buffer, 513);
		});
		assertDecodeFails(buffer -> {
			VarInt.write(buffer, 1);
			writeTabStart(buffer, "tab");
			VarInt.write(buffer, 1);
			VarInt.write(buffer, 257);
		});
		assertDecodeFails(buffer -> {
			VarInt.write(buffer, 1);
			writeTabStart(buffer, "x".repeat(65));
			VarInt.write(buffer, 0);
		});
		// An ID that only automatic tabs may have, then the same ID twice.
		assertDecodeFails(buffer -> {
			VarInt.write(buffer, 1);
			writeTabStart(buffer, "auto:minecraft");
			VarInt.write(buffer, 0);
		});
		assertDecodeFails(buffer -> {
			VarInt.write(buffer, 2);
			for (int i = 0; i < 2; i++) {
				writeTabStart(buffer, "same");
				VarInt.write(buffer, 0);
			}
		});
	}

	private static void writeTabStart(ByteBuf buffer, String id) {
		Utf8String.write(buffer, id, 1000);
		Utf8String.write(buffer, "Name", 1000);
		Utf8String.write(buffer, "minecraft:stick", 1000);
		VarInt.write(buffer, 1);
	}

	private static void assertDecodeFails(java.util.function.Consumer<ByteBuf> writer) {
		ByteBuf buffer = Unpooled.buffer();
		writer.accept(buffer);
		RuntimeException error = assertThrows(RuntimeException.class, () -> TabLayoutPayload.CODEC.decode(buffer));
		// Anything else, such as running out of bytes, would mean the limit did not apply.
		assertTrue(error instanceof DecoderException || error instanceof IllegalArgumentException, error.toString());
	}

	private static TabLayout layout(int tabs, List<List<ResourceLocation>> groups) {
		return new TabLayout(IntStream.range(0, tabs).mapToObj(i -> new TabDefinition("tab" + i, "Tab", STICK, i, groups)).toList());
	}
}
