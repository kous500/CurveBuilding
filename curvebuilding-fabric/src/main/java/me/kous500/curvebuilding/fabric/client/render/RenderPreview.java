package me.kous500.curvebuilding.fabric.client.render;

import me.kous500.curvebuilding.curve.BezierCurve;
import me.kous500.curvebuilding.curve.CurvePoint;
import me.kous500.curvebuilding.math.Vector3;
import me.kous500.curvebuilding.preview.PreviewCurve;
import net.minecraft.world.phys.Vec3;

import java.awt.Color;

import static me.kous500.curvebuilding.fabric.CurveBuildingFabric.fabricConfig;

/**
 * Draws the curve, the points and the handles that the server sent last.
 */
public class RenderPreview {
    /**
     * The curve that the server sent last, set on the client thread; without points when there is none.
     */
    public static BezierCurve curve = BezierCurve.EMPTY;

    /**
     * Draws the preview of the curve the server sent last.
     *
     * @param frame the frame to add the shapes to
     */
    public static void render(PreviewFrame frame) {
        PreviewLayer lines = frame.layer(fabricConfig.lineRenderThroughWalls);
        renderBezier(curve, fabricConfig.lineCurveColor, lines);
        for (CurvePoint point : curve.points().values()) {
            renderControlLine(point, lines);
        }

        PreviewLayer points = frame.layer(fabricConfig.posRenderThroughWalls);
        for (int n : curve.points().keySet()) {
            for (CurvePoint.Part part : CurvePoint.Part.values()) {
                PosVector pos = PosVector.getInstance(curve, n, part);
                if (pos != null) {
                    renderPos(pos, points);
                }
            }
        }
    }

    private static void renderBezier(BezierCurve curve, Color color, PreviewLayer render) {
        for (PreviewCurve.ShownSegment shown : PreviewCurve.segments(curve, fabricConfig.lineRenderLength, 5)) {
            int divisions = Math.max(1, (int) Math.ceil(shown.length() * fabricConfig.lineRenderAccuracy));
            Vec3 bc = null;
            for (Vector3 point : shown.segment().points(divisions)) {
                Vec3 c = adaptVec(point);
                if (bc != null) render.addLine(color, bc, c);
                bc = c;
            }
        }
    }

    private static void renderControlLine(CurvePoint p, PreviewLayer render) {
        if (p.point() == null) return;

        if (p.f() != null && p.point().distance(p.f()) <= fabricConfig.lineRenderLength) {
            render.addLine(
                    fabricConfig.lineFColor,
                    adaptVec(p.point()),
                    adaptVec(p.f())
            );
        }

        if (p.b() != null && p.point().distance(p.b()) <= fabricConfig.lineRenderLength) {
            render.addLine(
                    fabricConfig.lineBColor,
                    adaptVec(p.point()),
                    adaptVec(p.b())
            );
        }
    }

    private static void renderPos(PosVector pos, PreviewLayer render) {
        Color colorLine = pos.getLineColor();
        // The block around the position, by its minimum corner
        Vec3 block = adaptVec(pos.vector).add(-0.5, -0.5, -0.5);

        if (pos.part != CurvePoint.Part.POINT) {
            render.addBlockCrossing(colorLine, block);
        }

        render.addBlockOutline(colorLine, block);
        render.addFilledBlock(pos.getFillColor(), block);
    }

    private static Vec3 adaptVec(Vector3 vec) {
        return new Vec3(vec.x(), vec.y(), vec.z());
    }
}
