package io.github.sonofvader12.consolecrafting.network;

import io.github.sonofvader12.consolecrafting.ConsoleCrafting;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Asks the server to craft a recipe once without a crafting table. Carries only the ID so there is nothing else to trust.
 *
 * <p>A type of its own, so that a client can ask whether the server is new enough to know it.
 */
public record InventoryCraftRequestPayload(ResourceLocation recipeId) implements CustomPacketPayload {
	public static final Type<InventoryCraftRequestPayload> TYPE = new Type<>(ConsoleCrafting.id("inventory_craft_request"));
	public static final StreamCodec<ByteBuf, InventoryCraftRequestPayload> CODEC =
			ResourceLocation.STREAM_CODEC.map(InventoryCraftRequestPayload::new, InventoryCraftRequestPayload::recipeId);

	@Override
	public Type<InventoryCraftRequestPayload> type() {
		return TYPE;
	}
}
