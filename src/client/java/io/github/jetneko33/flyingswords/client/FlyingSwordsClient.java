package io.github.jetneko33.flyingswords.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;

import io.github.jetneko33.flyingswords.ActionPayload;
import io.github.jetneko33.flyingswords.FlyingSwords;
import io.github.jetneko33.flyingswords.StatePayload;
import io.github.jetneko33.flyingswords.StrikePayload;
import io.github.jetneko33.flyingswords.SwordMath;

public class FlyingSwordsClient implements ClientModInitializer {
	static final Map<Integer, StatePayload> STATES = new HashMap<>();
	static final List<Strike> STRIKES = new ArrayList<>();
	static int tick;

	record Strike(int entityId, int sword, Vec3 target, int start) {
	}

	@Override
	public void onInitializeClient() {
		KeyMapping.Category category = KeyMapping.Category.register(FlyingSwords.id("keys"));
		KeyMapping ride = key("ride", InputConstants.KEY_R, category);
		KeyMapping swords = key("swords", InputConstants.KEY_G, category);
		KeyMapping barrage = key("barrage", InputConstants.KEY_V, category);

		ClientPlayNetworking.registerGlobalReceiver(StatePayload.TYPE,
				(payload, context) -> STATES.put(payload.entityId(), payload));
		ClientPlayNetworking.registerGlobalReceiver(StrikePayload.TYPE, (payload, context) -> STRIKES.add(
				new Strike(payload.entityId(), payload.sword(), new Vec3(payload.x(), payload.y(), payload.z()), tick)));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			STATES.clear();
			STRIKES.clear();
		});

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			tick++;
			STRIKES.removeIf(strike -> tick - strike.start() > SwordMath.STRIKE_TICKS);

			if (client.player == null) {
				return;
			}

			send(ride, ActionPayload.RIDE);
			send(swords, ActionPayload.SWORDS);
			send(barrage, ActionPayload.BARRAGE);
			fly(client, client.player);
		});

		LevelRenderEvents.COLLECT_SUBMITS.register(SwordRenderer::render);
	}

	private static KeyMapping key(String name, int code, KeyMapping.Category category) {
		return KeyMappingHelper.registerKeyMapping(
				new KeyMapping("key.flyingswords." + name, InputConstants.Type.KEYBOARD, code, category));
	}

	private static void send(KeyMapping key, int action) {
		while (key.consumeClick()) {
			ClientPlayNetworking.send(new ActionPayload(action));
		}
	}

	/** Movement belongs to the client: fly where the player looks. */
	private static void fly(Minecraft client, LocalPlayer player) {
		StatePayload state = STATES.get(player.getId());

		if (state == null || !state.riding() || !player.getAbilities().mayfly) {
			return;
		}

		player.getAbilities().flying = true;
		Vec3 velocity = Vec3.ZERO;

		if (client.options.keyUp.isDown()) {
			velocity = player.getLookAngle().scale(0.8);
		} else if (client.options.keyDown.isDown()) {
			velocity = player.getLookAngle().scale(-0.35);
		}

		if (client.options.keyJump.isDown()) {
			velocity = velocity.add(0, 0.45, 0);
		}

		if (client.options.keySprint.isDown() && !client.options.keyUp.isDown()) {
			velocity = velocity.add(0, -0.45, 0);
		}

		player.setDeltaMovement(velocity);
	}
}
