package io.github.sonofvader12.consolecrafting.network;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class CraftRequestPayloadTest {
	@Test
	void carriesOnlyTheRecipeId() {
		ResourceLocation id = ResourceLocation.fromNamespaceAndPath("cobblemon", "poke_ball");
		ByteBuf buffer = Unpooled.buffer();

		CraftRequestPayload.CODEC.encode(buffer, new CraftRequestPayload(id));
		assertEquals(1 + "cobblemon:poke_ball".length(), buffer.readableBytes());

		assertEquals(new CraftRequestPayload(id), CraftRequestPayload.CODEC.decode(buffer));
		assertEquals(0, buffer.readableBytes());
	}
}
