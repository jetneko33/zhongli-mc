package io.github.jetneko33.flyingswords.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;

import io.github.jetneko33.flyingswords.StatePayload;
import io.github.jetneko33.flyingswords.SwordMath;

/** Draws a jade and gold sword out of coloured boxes. */
final class SwordRenderer {
	private static final int JADE = 0xFF3FBF8F;
	private static final int JADE_LIGHT = 0xFFA8F0D0;
	private static final int GOLD = 0xFFE8B83A;
	private static final int GRIP = 0xFF4A2C1D;

	// x0, y0, z0, x1, y1, z1: the blade points along +z, about 1.6 blocks long.
	private static final float[][] BOXES = {
		{-0.09F, -0.020F, -0.35F, 0.09F, 0.020F, 0.55F},
		{-0.065F, -0.018F, 0.55F, 0.065F, 0.018F, 0.72F},
		{-0.035F, -0.015F, 0.72F, 0.035F, 0.015F, 0.85F},
		{-0.018F, -0.026F, -0.35F, 0.018F, 0.026F, 0.62F},
		{-0.22F, -0.040F, -0.43F, 0.22F, 0.040F, -0.35F},
		{-0.035F, -0.030F, -0.68F, 0.035F, 0.030F, -0.43F},
		{-0.060F, -0.045F, -0.77F, 0.060F, 0.045F, -0.68F},
	};
	private static final int[] COLOURS = {JADE, JADE, JADE_LIGHT, JADE_LIGHT, GOLD, GRIP, GOLD};

	// Corners of the six faces; 0 picks the low coordinate and 1 the high one.
	private static final int[][][] FACES = {
		{{0, 0, 0}, {1, 0, 0}, {1, 1, 0}, {0, 1, 0}},
		{{1, 0, 1}, {0, 0, 1}, {0, 1, 1}, {1, 1, 1}},
		{{0, 0, 1}, {0, 0, 0}, {0, 1, 0}, {0, 1, 1}},
		{{1, 0, 0}, {1, 0, 1}, {1, 1, 1}, {1, 1, 0}},
		{{0, 1, 0}, {1, 1, 0}, {1, 1, 1}, {0, 1, 1}},
		{{0, 0, 1}, {1, 0, 1}, {1, 0, 0}, {0, 0, 0}},
	};
	private static final float[] SHADE = {0.8F, 0.8F, 0.65F, 0.65F, 1.0F, 0.5F};

	private SwordRenderer() {
	}

	static void render(LevelSubmitContext context) {
		Minecraft client = Minecraft.getInstance();

		if (client.level == null) {
			return;
		}

		Vec3 camera = context.levelState().cameraRenderState.pos;
		float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);

		for (Player player : client.level.players()) {
			StatePayload state = FlyingSwordsClient.STATES.get(player.getId());

			if (state == null || player.isSpectator()) {
				continue;
			}

			// Everything is relative to the camera, which keeps precision far from spawn.
			Vec3 feet = player.getPosition(partial).subtract(camera);
			float yaw = player.getViewYRot(partial);

			if (state.riding()) {
				Vec3 forward = Vec3.directionFromRotation(0, yaw);
				draw(context, feet.add(0, -0.12, 0), forward, new Vec3(0, 1, 0), 2.0F);
			}

			if (state.swords()) {
				for (int i = 0; i < SwordMath.SWORDS; i++) {
					drawBackSword(context, camera, feet, yaw, player.getId(), i, partial);
				}
			}
		}
	}

	private static void drawBackSword(LevelSubmitContext context, Vec3 camera, Vec3 feet, float yaw,
			int owner, int index, float partial) {
		double[] offset = SwordMath.backOffset(index, yaw);
		double bob = Math.sin((FlyingSwordsClient.tick + partial) * 0.12 + index) * 0.05;
		Vec3 home = feet.add(offset[0], offset[1] + bob, offset[2]);
		Vec3 forward = Vec3.directionFromRotation(0, yaw);

		for (FlyingSwordsClient.Strike strike : FlyingSwordsClient.STRIKES) {
			if (strike.entityId() == owner && strike.sword() == index) {
				double age = FlyingSwordsClient.tick - strike.start() + partial;
				Vec3 target = strike.target().subtract(camera);
				Vec3 position = home.lerp(target, SwordMath.strikeProgress(age));
				Vec3 direction = target.subtract(home).normalize();

				if (age > SwordMath.STRIKE_TICKS / 2.0) {
					direction = direction.scale(-1);
				}

				draw(context, position, direction, forward, 1.0F);
				return;
			}
		}

		// At rest the swords fan outwards, tips pointing away from the player's back.
		Vec3 outward = new Vec3(offset[0], offset[1] - 1.1, offset[2]).add(forward.scale(0.6)).normalize();
		draw(context, home, outward, forward, 0.75F);
	}

	/** Draws a sword at {@code centre} (camera relative), tip along {@code direction}, flat side facing {@code normal}. */
	private static void draw(LevelSubmitContext context, Vec3 centre, Vec3 direction, Vec3 normal, float scale) {
		Vec3 across = normal.cross(direction);

		if (across.lengthSqr() < 1.0E-6) {
			across = new Vec3(1, 0, 0).cross(direction);
		}

		Vec3 x = across.normalize().scale(scale);
		Vec3 y = direction.cross(across).normalize().scale(scale);
		Vec3 z = direction.normalize().scale(scale);

		context.submitNodeCollector().submitCustomGeometry(context.poseStack(), RenderTypes.debugFilledBox(),
				(pose, buffer) -> {
					for (int box = 0; box < BOXES.length; box++) {
						box(pose, buffer, BOXES[box], COLOURS[box], centre, x, y, z);
					}
				});
	}

	private static void box(PoseStack.Pose pose, VertexConsumer buffer, float[] box, int colour,
			Vec3 centre, Vec3 x, Vec3 y, Vec3 z) {
		for (int face = 0; face < FACES.length; face++) {
			int shaded = shade(colour, SHADE[face]);

			for (int[] corner : FACES[face]) {
				Vec3 point = centre
						.add(x.scale(box[corner[0] * 3]))
						.add(y.scale(box[corner[1] * 3 + 1]))
						.add(z.scale(box[corner[2] * 3 + 2]));
				buffer.addVertex(pose, (float) point.x, (float) point.y, (float) point.z).setColor(shaded);
			}
		}
	}

	private static int shade(int argb, float amount) {
		int r = (int) (((argb >> 16) & 0xFF) * amount);
		int g = (int) (((argb >> 8) & 0xFF) * amount);
		int b = (int) ((argb & 0xFF) * amount);
		return 0xFF000000 | (r << 16) | (g << 8) | b;
	}
}
