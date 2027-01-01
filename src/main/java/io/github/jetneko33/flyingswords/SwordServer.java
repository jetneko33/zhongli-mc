package io.github.jetneko33.flyingswords;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

/** All game rules: flight permission, targeting and damage. */
final class SwordServer {
	private static final float DAMAGE = 4.0F; // 2 hearts
	// A damage type of our own, tagged to skip the usual pause between hits.
	private static final ResourceKey<DamageType> SWORD_DAMAGE =
			ResourceKey.create(Registries.DAMAGE_TYPE, FlyingSwords.id("sword"));
	private static final double SLASH_RANGE = 16;
	private static final double AIM_RANGE = 32;
	private static final int SLASH_INTERVAL = 5;
	private static final int BARRAGE_INTERVAL = 2;
	private static final int BARRAGE_COOLDOWN = 200;

	private static final Map<UUID, State> STATES = new HashMap<>();
	private static int tick;

	private static final class State {
		boolean riding;
		boolean swords;
		boolean safeFall;
		Mob focus;
		int nextSword;
		int barrageLeft;
		Vec3 barragePoint;
		int barrageReadyAt;
	}

	static void register() {
		ServerPlayNetworking.registerGlobalReceiver(ActionPayload.TYPE,
				(payload, context) -> act(context.player(), payload.action()));

		ServerTickEvents.END_SERVER_TICK.register(SwordServer::tick);

		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (player instanceof ServerPlayer serverPlayer && entity instanceof Mob mob && mob instanceof Enemy) {
				State state = STATES.get(serverPlayer.getUUID());

				if (state != null && state.swords) {
					state.focus = mob;
				}
			}

			return InteractionResult.PASS;
		});

		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			State state = STATES.get(entity.getUUID());
			return state == null || !(state.riding || state.safeFall) || !source.is(DamageTypeTags.IS_FALL);
		});

		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof ServerPlayer player) {
				reset(player);
			}
		});
		ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register((player, origin, destination) -> reset(player));
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> reset(handler.getPlayer()));
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				reset(player);
			}

			STATES.clear();
		});
	}

	private static void act(ServerPlayer player, int action) {
		if (player.isSpectator() || !player.isAlive()) {
			return;
		}

		State state = STATES.computeIfAbsent(player.getUUID(), uuid -> new State());

		if (action == ActionPayload.RIDE) {
			state.riding = !state.riding;

			if (state.riding) {
				allowFlight(player);
			} else {
				state.safeFall = true;
				stopFlight(player);
			}
		} else if (action == ActionPayload.SWORDS) {
			state.swords = !state.swords;
			state.focus = null;
			state.barrageLeft = 0;
		} else if (action == ActionPayload.BARRAGE) {
			if (!state.swords) {
				player.sendSystemMessage(Component.translatable("message.flyingswords.no_swords"));
				return;
			}

			if (tick < state.barrageReadyAt) {
				player.sendSystemMessage(Component.translatable("message.flyingswords.cooldown",
						(state.barrageReadyAt - tick + 19) / 20));
				return;
			}

			state.barragePoint = aimPoint(player);
			state.barrageLeft = SwordMath.SWORDS;
			state.barrageReadyAt = tick + BARRAGE_COOLDOWN;
		}

		sync(player.level().getServer(), player, state);
	}

	private static void tick(MinecraftServer server) {
		tick++;

		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			State state = STATES.get(player.getUUID());

			if (state == null || !player.isAlive()) {
				continue;
			}

			if (state.riding) {
				allowFlight(player); // a game mode change can take it away
			} else if (state.safeFall && (player.onGround() || player.isInWater())) {
				state.safeFall = false;
			}

			if (state.swords && !player.isSpectator()) {
				if (state.barrageLeft > 0) {
					if (tick % BARRAGE_INTERVAL == 0) {
						barrage(player, state);
					}
				} else if (tick % SLASH_INTERVAL == 0) {
					slash(player, state);
				}
			}

			// Resent regularly so that players who join or come into range see the swords.
			if (tick % 10 == 0) {
				sync(server, player, state);
			}
		}
	}

	private static void slash(ServerPlayer player, State state) {
		Mob target = state.focus;

		if (target == null || !target.isAlive() || target.level() != player.level()
				|| target.distanceTo(player) > AIM_RANGE) {
			state.focus = null;
			target = enemiesNear(player, player.position(), SLASH_RANGE).stream()
					// leave neutral mobs alone unless they are after the player
					.filter(mob -> !(mob instanceof NeutralMob) || mob.getTarget() == player)
					.filter(player::hasLineOfSight)
					.min(Comparator.comparingDouble(player::distanceTo))
					.orElse(null);
		}

		if (target != null) {
			strike(player, state, target, target.position().add(0, target.getBbHeight() / 2, 0));
		}
	}

	private static void barrage(ServerPlayer player, State state) {
		state.barrageLeft--;
		Vec3 point = state.barragePoint;
		Mob target = enemiesNear(player, point, 3).stream()
				.min(Comparator.comparingDouble(mob -> mob.position().distanceToSqr(point)))
				.orElse(null);
		strike(player, state, target, target == null ? point : target.position().add(0, target.getBbHeight() / 2, 0));
	}

	private static void strike(ServerPlayer player, State state, Mob target, Vec3 point) {
		int sword = state.nextSword;
		state.nextSword = (sword + 1) % SwordMath.SWORDS;
		ServerLevel level = player.level();

		if (target != null) {
			target.hurtServer(level, level.damageSources().source(SWORD_DAMAGE, player), DAMAGE);
		}

		StrikePayload payload = new StrikePayload(player.getId(), sword, point.x, point.y, point.z);

		for (ServerPlayer viewer : level.players()) {
			ServerPlayNetworking.send(viewer, payload);
		}
	}

	private static List<Mob> enemiesNear(ServerPlayer player, Vec3 centre, double range) {
		return player.level().getEntitiesOfClass(Mob.class,
				player.getBoundingBox().move(centre.subtract(player.position())).inflate(range),
				mob -> mob instanceof Enemy && mob.isAlive());
	}

	/** The enemy closest to the crosshair, otherwise the block or point being looked at. */
	private static Vec3 aimPoint(ServerPlayer player) {
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getLookAngle();
		Mob best = null;
		double bestDot = 0.97;

		for (Mob mob : enemiesNear(player, player.position(), AIM_RANGE)) {
			Vec3 to = mob.position().add(0, mob.getBbHeight() / 2, 0).subtract(eye).normalize();
			double dot = to.dot(look);

			if (dot > bestDot && player.hasLineOfSight(mob)) {
				best = mob;
				bestDot = dot;
			}
		}

		return best != null ? best.position() : player.pick(AIM_RANGE, 1.0F, false).getLocation();
	}

	private static void allowFlight(ServerPlayer player) {
		if (!player.getAbilities().mayfly) {
			player.getAbilities().mayfly = true;
			player.onUpdateAbilities();
		}
	}

	private static void stopFlight(ServerPlayer player) {
		if (!player.isCreative() && !player.isSpectator()) {
			player.getAbilities().mayfly = false;
			player.getAbilities().flying = false;
			player.onUpdateAbilities();
		}
	}

	/** Puts every sword away. */
	private static void reset(ServerPlayer player) {
		State state = STATES.remove(player.getUUID());

		if (state == null) {
			return;
		}

		if (state.riding) {
			stopFlight(player);
		}

		state.riding = false;
		state.swords = false;
		sync(player.level().getServer(), player, state);
	}

	private static void sync(MinecraftServer server, ServerPlayer player, State state) {
		StatePayload payload = new StatePayload(player.getId(), state.riding, state.swords);

		for (ServerPlayer viewer : server.getPlayerList().getPlayers()) {
			if (ServerPlayNetworking.canSend(viewer, StatePayload.TYPE)) {
				ServerPlayNetworking.send(viewer, payload);
			}
		}
	}
}
