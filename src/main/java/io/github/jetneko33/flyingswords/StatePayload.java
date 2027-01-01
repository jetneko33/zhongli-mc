package io.github.jetneko33.flyingswords;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to client: which swords a player currently has out. */
public record StatePayload(int entityId, boolean riding, boolean swords) implements CustomPacketPayload {
	public static final Type<StatePayload> TYPE = new Type<>(FlyingSwords.id("state"));
	public static final StreamCodec<RegistryFriendlyByteBuf, StatePayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, StatePayload::entityId,
			ByteBufCodecs.BOOL, StatePayload::riding,
			ByteBufCodecs.BOOL, StatePayload::swords,
			StatePayload::new);

	@Override
	public Type<StatePayload> type() {
		return TYPE;
	}
}
