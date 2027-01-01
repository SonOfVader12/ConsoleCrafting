package io.github.sonofvader12.consolecrafting.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.sonofvader12.consolecrafting.craft.CraftStatus;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import net.minecraft.network.VarInt;
import org.junit.jupiter.api.Test;

class CraftRefusedPayloadTest {
	@Test
	void everyReasonSurvivesTheTripInOneByte() {
		for (CraftStatus status : CraftStatus.values()) {
			if (status != CraftStatus.CRAFTED) {
				ByteBuf buffer = Unpooled.buffer();
				CraftRefusedPayload.CODEC.encode(buffer, new CraftRefusedPayload(status));
				assertEquals(1, buffer.readableBytes());
				assertEquals(new CraftRefusedPayload(status), CraftRefusedPayload.CODEC.decode(buffer));
				assertEquals(0, buffer.readableBytes());
			}
		}
	}

	@Test
	void reasonsThisVersionDoesNotKnowAreAccepted() {
		for (int number : new int[] {CraftStatus.CRAFTED.ordinal(), CraftStatus.values().length, 1000, -1, Integer.MIN_VALUE}) {
			ByteBuf buffer = VarInt.write(Unpooled.buffer(), number);
			CraftRefusedPayload payload = CraftRefusedPayload.CODEC.decode(buffer);
			assertEquals(Optional.empty(), payload.reason());
			assertEquals("consolecrafting.refused.unknown", payload.translationKey());
			assertEquals(0, buffer.readableBytes());
		}
	}

	@Test
	void everyReasonHasAMessage() throws IOException {
		JsonObject messages = JsonParser.parseString(
				Files.readString(Path.of("src/client/resources/assets/consolecrafting/lang/en_us.json"))).getAsJsonObject();
		assertTrue(messages.has(new CraftRefusedPayload(Optional.empty()).translationKey()));
		for (CraftStatus status : CraftStatus.values()) {
			String key = new CraftRefusedPayload(status).translationKey();
			assertEquals(status != CraftStatus.CRAFTED, messages.has(key), key);
		}
	}
}
