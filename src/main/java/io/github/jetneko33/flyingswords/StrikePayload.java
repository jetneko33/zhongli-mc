package io.github.jetneko33.flyingswords;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to client: one back sword flies at a point. */
public record StrikePayload(int entityId, int sword, double x, double y, double z) implements CustomPacketPayload {
	public static final Type<StrikePayload> TYPE = new Type<>(FlyingSwords.id("strike"));
	public static final StreamCodec<RegistryFriendlyByteBuf, StrikePayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, StrikePayload::entityId,
			ByteBufCodecs.VAR_INT, StrikePayload::sword,
			ByteBufCodecs.DOUBLE, StrikePayload::x,
			ByteBufCodecs.DOUBLE, StrikePayload::y,
			ByteBufCodecs.DOUBLE, StrikePayload::z,
			StrikePayload::new);

	@Override
	public Type<StrikePayload> type() {
		return TYPE;
	}
}
