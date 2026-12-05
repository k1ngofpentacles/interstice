package dev.movingcastle.interstice.fluxbrain.body;

/**
 * A brain ship's size class and its heartbeat ratio (gates G11). PROVISIONAL(body-home) for the home of the data;
 * PROVISIONAL(size-from-length) for how a ship gets its class (its longest side, nearest of 28/36/48).
 */
public enum SizeClass {
    S28(28, 1.00),
    S36(36, 1.21),
    S48(48, 1.50);

    public final int size;
    public final double ratio;

    SizeClass(int size, double ratio) {
        this.size = size;
        this.ratio = ratio;
    }

    /** Nearest class to a longest side in blocks (ties go smaller); 0 or less (not on a ship) is 28. */
    public static SizeClass nearest(int length) {
        if (length <= 32) {
            return S28;
        }
        return length <= 42 ? S36 : S48;
    }

    /** The class of a stored size number; anything unknown is 28. */
    public static SizeClass of(int size) {
        for (SizeClass c : values()) {
            if (c.size == size) {
                return c;
            }
        }
        return S28;
    }

    /** Heartbeat period in ticks: {@code period_36 / 1.21 * ratio} seconds. */
    public static int periodTicks(ShipBands.Band band, SizeClass size) {
        return Math.max(1, (int) Math.round(band.period36() / 1.21 * size.ratio * 20.0));
    }
}
