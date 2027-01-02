package me.kous500.curvebuilding.commands;

/** The length of a curve as the commands show it. */
public final class ShownLength {
    private ShownLength() {
        throw new UnsupportedOperationException("Utility class cannot be instantiated");
    }

    /**
     * {@code length} to two decimals.
     *
     * @param length the length in blocks
     * @return the rounded length in blocks
     */
    public static double rounded(double length) {
        return Math.round(length * 100) / 100.0;
    }
}
