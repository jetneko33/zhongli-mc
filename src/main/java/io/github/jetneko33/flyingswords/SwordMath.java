package io.github.jetneko33.flyingswords;

/** Positions and timing of the swords. No Minecraft types, so it can be tested alone. */
public final class SwordMath {
	public static final int SWORDS = 10;
	public static final int STRIKE_TICKS = 8;

	private SwordMath() {
	}

	/** Offset from the player's feet of back sword {@code i}, fanned behind the player. */
	public static double[] backOffset(int i, float yawDegrees) {
		double angle = Math.toRadians(-80 + 160.0 * i / (SWORDS - 1));
		double yaw = Math.toRadians(yawDegrees);
		double forwardX = -Math.sin(yaw), forwardZ = Math.cos(yaw);
		double rightX = -Math.cos(yaw), rightZ = -Math.sin(yaw);
		double side = Math.sin(angle) * 1.5;
		double back = 0.6;
		return new double[] {
			rightX * side - forwardX * back,
			1.1 + Math.cos(angle) * 1.1,
			rightZ * side - forwardZ * back
		};
	}

	/** 0 at the player, 1 at the target, back to 0 when the strike ends. */
	public static double strikeProgress(double ticks) {
		if (ticks <= 0 || ticks >= STRIKE_TICKS) {
			return 0;
		}

		return Math.sin(Math.PI * ticks / STRIKE_TICKS);
	}
}
