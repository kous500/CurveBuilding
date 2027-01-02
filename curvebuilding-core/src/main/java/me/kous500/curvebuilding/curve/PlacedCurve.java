package me.kous500.curvebuilding.curve;

/**
 * A curve in a world, such as the one a player works on. Nothing here is changed after it is made, so it can be read
 * on any thread.
 *
 * @param world the ID of the world, as {@link me.kous500.curvebuilding.worldedit.WorldeditAdapter#getWorldId} gives it
 * @param curve the curve
 */
public record PlacedCurve(String world, BezierCurve curve) {
    /**
     * Whether the curve is in {@code world}.
     *
     * @param world the ID of the world
     * @return whether the curve is in it
     */
    public boolean isIn(String world) {
        return this.world.equals(world);
    }

    /**
     * Another curve in the same world.
     *
     * @param curve the other curve
     * @return the curve in the world of this one
     */
    public PlacedCurve with(BezierCurve curve) {
        return new PlacedCurve(world, curve);
    }
}
