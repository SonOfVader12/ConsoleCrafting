package io.github.sonofvader12.consolecrafting.network;

import io.github.sonofvader12.consolecrafting.ConsoleCrafting;
import io.github.sonofvader12.consolecrafting.craft.CraftStatus;
import io.netty.buffer.ByteBuf;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Tells a player why a craft was refused. Carries only a number, so the client chooses all the text.
 *
 * @param reason empty if this version of the mod does not know the server's reason
 */
public record CraftRefusedPayload(Optional<CraftStatus> reason) implements CustomPacketPayload {
	private static final int UNKNOWN = -1;

	public static final Type<CraftRefusedPayload> TYPE = new Type<>(ConsoleCrafting.id("craft_refused"));
	public static final StreamCodec<ByteBuf, CraftRefusedPayload> CODEC = ByteBufCodecs.VAR_INT.map(
			CraftRefusedPayload::fromNumber, payload -> payload.reason().map(CraftStatus::ordinal).orElse(UNKNOWN));

	public CraftRefusedPayload(CraftStatus reason) {
		this(Optional.of(reason));
	}

	private static CraftRefusedPayload fromNumber(int number) {
		CraftStatus[] all = CraftStatus.values();
		boolean known = number >= 0 && number < all.length && all[number] != CraftStatus.CRAFTED;
		return new CraftRefusedPayload(known ? Optional.of(all[number]) : Optional.empty());
	}

	public String translationKey() {
		return "consolecrafting.refused." + reason.map(status -> status.name().toLowerCase(Locale.ROOT)).orElse("unknown");
	}

	@Override
	public Type<CraftRefusedPayload> type() {
		return TYPE;
	}
}
