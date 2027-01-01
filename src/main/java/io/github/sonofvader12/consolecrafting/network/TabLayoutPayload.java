package io.github.sonofvader12.consolecrafting.network;

import io.github.sonofvader12.consolecrafting.ConsoleCrafting;
import io.github.sonofvader12.consolecrafting.tabs.TabDefinition;
import io.github.sonofvader12.consolecrafting.tabs.TabLayout;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** The server's default tabs. Clients do not trust the sender, so everything read is bounded. */
public record TabLayoutPayload(TabLayout layout) implements CustomPacketPayload {
	public static final int MAX_TABS = 128;
	/** Minecraft allows 1 MiB for the whole payload; this leaves room for the channel name. */
	public static final int MAX_BYTES = 1024 * 1024 - 1024;

	public static final Type<TabLayoutPayload> TYPE = new Type<>(ConsoleCrafting.id("tab_layout"));

	private static final StreamCodec<ByteBuf, ResourceLocation> ITEM_ID =
			ByteBufCodecs.stringUtf8(TabDefinition.MAX_ITEM_ID_LENGTH).map(ResourceLocation::parse, ResourceLocation::toString);
	private static final StreamCodec<ByteBuf, List<List<ResourceLocation>>> GROUPS =
			list(list(ITEM_ID, TabDefinition.MAX_GROUP_ENTRIES), TabDefinition.MAX_GROUPS);
	private static final StreamCodec<ByteBuf, TabDefinition> TAB = StreamCodec.composite(
			ByteBufCodecs.stringUtf8(TabDefinition.MAX_ID_LENGTH), TabDefinition::id,
			ByteBufCodecs.stringUtf8(TabDefinition.MAX_NAME_LENGTH), TabDefinition::name,
			ITEM_ID, TabDefinition::icon,
			ByteBufCodecs.VAR_INT, TabDefinition::order,
			GROUPS, TabDefinition::groups,
			TabDefinition::new);
	private static final StreamCodec<ByteBuf, TabLayout> LAYOUT = list(TAB, MAX_TABS).map(TabLayout::new, TabLayout::tabs);

	public static final StreamCodec<ByteBuf, TabLayoutPayload> CODEC = StreamCodec.of(
			(buffer, payload) -> LAYOUT.encode(buffer, payload.layout()),
			buffer -> {
				if (buffer.readableBytes() > MAX_BYTES) {
					throw new DecoderException("Tab layout is larger than " + MAX_BYTES + " bytes");
				}
				return new TabLayoutPayload(LAYOUT.decode(buffer));
			});

	/** @return why this layout cannot be sent, or empty if it can. Sending one that cannot would disconnect the player. */
	public static Optional<String> sizeProblem(TabLayout layout) {
		if (layout.tabs().size() > MAX_TABS) {
			return Optional.of("there are " + layout.tabs().size() + " tabs and the limit is " + MAX_TABS);
		}
		ByteBuf buffer = Unpooled.buffer();
		try {
			LAYOUT.encode(buffer, layout);
			return buffer.readableBytes() <= MAX_BYTES ? Optional.empty()
					: Optional.of("they take " + buffer.readableBytes() + " bytes and the limit is " + MAX_BYTES);
		} finally {
			buffer.release();
		}
	}

	@Override
	public Type<TabLayoutPayload> type() {
		return TYPE;
	}

	private static <T> StreamCodec<ByteBuf, List<T>> list(StreamCodec<ByteBuf, T> element, int limit) {
		return ByteBufCodecs.<ByteBuf, T, List<T>>collection(ArrayList::new, element, limit);
	}
}
