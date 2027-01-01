package io.github.sonofvader12.consolecrafting.network;

import io.github.sonofvader12.consolecrafting.ConsoleCrafting;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Asks the server to craft a recipe once. Carries only the ID so there is nothing else to trust. */
public record CraftRequestPayload(ResourceLocation recipeId) implements CustomPacketPayload {
	public static final Type<CraftRequestPayload> TYPE = new Type<>(ConsoleCrafting.id("craft_request"));
	public static final StreamCodec<ByteBuf, CraftRequestPayload> CODEC =
			ResourceLocation.STREAM_CODEC.map(CraftRequestPayload::new, CraftRequestPayload::recipeId);

	@Override
	public Type<CraftRequestPayload> type() {
		return TYPE;
	}
}
