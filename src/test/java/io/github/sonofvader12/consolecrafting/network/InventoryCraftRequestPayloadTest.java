package io.github.sonofvader12.consolecrafting.network;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class InventoryCraftRequestPayloadTest {
	@Test
	void carriesOnlyTheRecipeId() {
		ResourceLocation id = ResourceLocation.fromNamespaceAndPath("cobblemon", "poke_ball");
		ByteBuf buffer = Unpooled.buffer();

		InventoryCraftRequestPayload.CODEC.encode(buffer, new InventoryCraftRequestPayload(id));
		assertEquals(1 + "cobblemon:poke_ball".length(), buffer.readableBytes());

		assertEquals(new InventoryCraftRequestPayload(id), InventoryCraftRequestPayload.CODEC.decode(buffer));
		assertEquals(0, buffer.readableBytes());
	}

	/** Clients recognize a server that is new enough by this ID, so it must never change. */
	@Test
	void hasAnIdOfItsOwn() {
		assertEquals("consolecrafting:inventory_craft_request", InventoryCraftRequestPayload.TYPE.id().toString());
	}
}
