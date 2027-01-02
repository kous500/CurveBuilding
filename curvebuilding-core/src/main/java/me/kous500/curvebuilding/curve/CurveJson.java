package me.kous500.curvebuilding.curve;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import me.kous500.curvebuilding.curve.CurvePoint.Part;
import me.kous500.curvebuilding.math.Vector3;
import org.jspecify.annotations.Nullable;

import java.util.Locale;
import java.util.NavigableMap;

/** The JSON of curves, as the files of the players have it. */
public final class CurveJson {
    /**
     * Reads and writes the JSON of curves: without HTML escaping, so that {@code < > & = '} in the text of the entries
     * stay as they are, and with the entries whose value is null, so that a curve read from a file is written back with
     * them.
     */
    public static final Gson GSON = new GsonBuilder().disableHtmlEscaping().serializeNulls().create();

    private CurveJson() {
        throw new UnsupportedOperationException("Utility class cannot be instantiated");
    }

    /**
     * {@code text} as a JSON string, such as {@code "say \"hi\""}: in quotes, with {@code "}, {@code \} and the
     * characters U+0000 to U+001F, U+2028 and U+2029 escaped.
     *
     * @param text the text
     * @return the JSON string
     */
    public static String quote(String text) {
        return GSON.toJson(new JsonPrimitive(text));
    }

    /**
     * The {@code points} of {@code curve} as JSON on one line, as they are written there.
     *
     * @param curve a curve as JSON, such as {@link UnknownCurve#json()}
     * @return the JSON of its {@code points}, or null when it has none
     */
    public static @Nullable String pointsOf(String curve) {
        JsonElement points = GSON.fromJson(curve, JsonObject.class).get("points");
        return points != null ? GSON.toJson(points) : null;
    }

    /**
     * {@code points} as a JSON object, as a file has them: by their number, with only the parts that are set, such as
     * {@code {"1":{"point":[0.5,64.5,0.5]}}}.
     *
     * @param points the points by their number
     * @return the JSON object
     */
    public static JsonObject pointsObject(NavigableMap<Integer, CurvePoint> points) {
        JsonObject object = new JsonObject();
        points.forEach((n, point) -> {
            JsonObject parts = new JsonObject();
            for (Part part : Part.values()) {
                Vector3 position = point.get(part);
                if (position != null) {
                    JsonArray coordinates = new JsonArray();
                    coordinates.add(position.x());
                    coordinates.add(position.y());
                    coordinates.add(position.z());
                    parts.add(name(part), coordinates);
                }
            }
            object.add(String.valueOf(n), parts);
        });
        return object;
    }

    /**
     * The name of {@code part} in the file: {@code point}, {@code f} or {@code b}, as in {@code //bcpos}.
     *
     * @param part the part
     * @return its name
     */
    public static String name(Part part) {
        return part.name().toLowerCase(Locale.ROOT);
    }
}
