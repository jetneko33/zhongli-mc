package io.github.jetneko33.flyingswords;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client to server: a key was pressed. */
public record ActionPayload(int action) implements CustomPacketPayload {
	public static final int RIDE = 0;
	public static final int SWORDS = 1;
	public static final int BARRAGE = 2;

	public static final Type<ActionPayload> TYPE = new Type<>(FlyingSwords.id("action"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ActionPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, ActionPayload::action,
			ActionPayload::new);

	@Override
	public Type<ActionPayload> type() {
		return TYPE;
	}
}
