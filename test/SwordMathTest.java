import io.github.jetneko33.flyingswords.SwordMath;

public class SwordMathTest {
    static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
    }

    public static void main(String[] args) {
        // Facing +Z (yaw 0), every back sword is behind the player and above the feet.
        for (int i = 0; i < SwordMath.SWORDS; i++) {
            double[] p = SwordMath.backOffset(i, 0);
            check(p[2] < 0, "behind " + i);
            check(p[1] > 0, "above " + i);
        }
        check(SwordMath.backOffset(0, 0)[0] * SwordMath.backOffset(9, 0)[0] < 0, "fan spans both sides");
        check(SwordMath.backOffset(0, 180)[2] > 0, "fan follows yaw");
        check(SwordMath.strikeProgress(0) == 0, "strike starts at home");
        check(Math.abs(SwordMath.strikeProgress(SwordMath.STRIKE_TICKS / 2.0) - 1) < 1e-9, "strike reaches target");
        check(Math.abs(SwordMath.strikeProgress(SwordMath.STRIKE_TICKS)) < 1e-9, "strike returns");
        System.out.println("SwordMath OK");
    }
}
