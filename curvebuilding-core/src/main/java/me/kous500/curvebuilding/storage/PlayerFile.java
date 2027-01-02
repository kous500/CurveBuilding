package me.kous500.curvebuilding.storage;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import me.kous500.curvebuilding.curve.BezierCurve;
import me.kous500.curvebuilding.curve.Curve;
import me.kous500.curvebuilding.curve.CurveJson;
import me.kous500.curvebuilding.curve.CurvePoint;
import me.kous500.curvebuilding.curve.CurvePoint.Part;
import me.kous500.curvebuilding.curve.PlacedCurve;
import me.kous500.curvebuilding.curve.SavedCurve;
import me.kous500.curvebuilding.curve.UnknownCurve;
import me.kous500.curvebuilding.file.SafeFiles;
import me.kous500.curvebuilding.math.BlockVector3;
import me.kous500.curvebuilding.math.Vector3;
import me.kous500.curvebuilding.player.PlayerData;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.StringReader;
import java.math.BigInteger;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.TreeMap;
import java.util.regex.Pattern;

import static me.kous500.curvebuilding.curve.CurveJson.GSON;
import static me.kous500.curvebuilding.log.Log.console;

/**
 * The JSON file of one player. It holds {@code version}, the version of its format; {@code current}, the curve the
 * player is working on; {@code saved}, the curves they saved by name; and other entries for other data of the player,
 * which are written back as they are read. A curve is an object with its {@code type}, its {@code world} and the
 * entries of its type; a saved curve also has its {@code origin}, the block the player was in when they saved it. The
 * type {@code bezier} has the {@code points} of {@code //bcpos} by their number.
 */
final class PlayerFile {
    static final int VERSION = 1;
    private static final double MAX_COORDINATE = 30_000_000;
    private static final Pattern POINT_NUMBER = Pattern.compile("[1-9][0-9]*");
    private static final Pattern INTEGER = Pattern.compile("-?[0-9]+");

    private PlayerFile() {
        throw new UnsupportedOperationException("Utility class cannot be instantiated");
    }

    /**
     * What the file of a player holds. Nothing here is changed after it is made, so it can be written on another
     * thread. The JSON of the curves is kept as text, which takes far less memory than its parsed objects.
     *
     * @param data the data of the player
     * @param currentJson the JSON to write for the curve the player works on, or null to write it from its parts. It is
     *         there without a curve in {@code data} when the file has one of a type this version does not know, which
     *         stays in the file until the player sets a new curve.
     * @param savedJson the JSON to write for the saved curves, by their name; those that are not in it are written from
     *         their parts
     * @param others the entries besides {@code version}, {@code current} and {@code saved}, in the order of the file
     * @param writable whether the file may be written: false when it could not be read, or is in a newer format
     */
    record Contents(
            PlayerData data,
            @Nullable String currentJson,
            Map<String, String> savedJson,
            JsonObject others,
            boolean writable) {
        Contents {
            savedJson = Map.copyOf(savedJson);
        }

        /** Nothing, in a file that {@code writable} says whether to write. */
        static Contents empty(boolean writable) {
            return new Contents(PlayerData.EMPTY, null, Map.of(), new JsonObject(), writable);
        }

        /** These contents with {@code data}. The curves that are the same as before keep their JSON. */
        Contents with(PlayerData data) {
            boolean isSameCurrent = Objects.equals(data.current(), this.data.current());
            Map<String, String> kept = new HashMap<>(savedJson);
            kept.keySet().removeIf(name -> !Objects.equals(data.saved().get(name), this.data.saved().get(name)));
            return new Contents(data, isSameCurrent ? currentJson : null, kept, others, writable);
        }
    }

    /**
     * A curve as it was read.
     *
     * @param curve the curve, with an origin only when it is a saved one
     * @param json the JSON to write it back with, or null when a point of it was left out
     */
    private record ReadCurve(SavedCurve curve, @Nullable String json) {
    }

    /**
     * Reads {@code file}. A file that is not JSON in UTF-8, or has no version of its format, is moved into
     * {@code backupFolder}. When parts of the curves cannot be used, the file is first copied there, and the rest is
     * read. Each of these is logged.
     *
     * @param file the file of the player
     * @param backupFolder the folder for the backups, created when needed
     * @param clock the clock the backups are named after
     * @return what the file holds; nothing when it does not exist
     */
    static Contents read(Path file, Path backupFolder, Clock clock) {
        if (!Files.exists(file)) return Contents.empty(true);

        String text;
        try {
            text = Files.readString(file);
        } catch (CharacterCodingException e) {
            return moveAside(file, backupFolder, clock, "is not UTF-8");
        } catch (IOException e) {
            console().warning("Could not read " + file + ", so it is not written while the player is on", e);
            return Contents.empty(false);
        }

        JsonObject root;
        try {
            root = parse(text);
        } catch (InvalidFileException e) {
            return moveAside(file, backupFolder, clock, e.getMessage());
        }

        JsonElement versionElement = root.get("version");
        String version = versionElement instanceof JsonPrimitive primitive && primitive.isNumber()
                ? primitive.getAsString()
                : null;
        if (version == null || !INTEGER.matcher(version).matches() || new BigInteger(version).signum() <= 0) {
            return moveAside(file, backupFolder, clock, "has no version of its format");
        }
        if (new BigInteger(version).compareTo(BigInteger.valueOf(VERSION)) > 0) {
            console().warning(file + " is in the format of version " + version + ", newer than this version reads, so "
                    + "it is not read, and not written while the player is on");
            return Contents.empty(false);
        }

        JsonObject others = new JsonObject();
        for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
            String key = entry.getKey();
            if (!key.equals("version") && !key.equals("current") && !key.equals("saved")) {
                others.add(key, entry.getValue());
            }
        }

        List<String> problems = new ArrayList<>();
        PlacedCurve current = null;
        String currentJson = null;
        JsonElement currentElement = root.get("current");
        if (currentElement != null && !currentElement.isJsonNull()) {
            ReadCurve read = curve(currentElement, "current", false, problems);
            if (read != null) {
                current = read.curve().original();
                currentJson = read.json();
                if (current == null) {
                    console().warning(file + " has a curve of the type " + read.curve().curve().type() + ", which this "
                            + "version does not know. It stays in the file until the player sets a new curve.");
                }
            }
        }

        NavigableMap<String, SavedCurve> saved = new TreeMap<>();
        Map<String, String> savedJson = new HashMap<>();
        JsonElement savedElement = root.get("saved");
        if (savedElement instanceof JsonObject object) {
            for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
                ReadCurve read = saved(entry.getKey(), entry.getValue(), problems);
                if (read == null) continue;
                saved.put(entry.getKey(), read.curve());
                if (read.json() != null) savedJson.put(entry.getKey(), read.json());
            }
        } else if (savedElement != null && !savedElement.isJsonNull()) {
            problems.add("saved is not an object, so the saved curves were left out");
        }

        boolean writable = problems.isEmpty() || backUp(file, backupFolder, clock, problems);
        return new Contents(new PlayerData(current, saved), currentJson, savedJson, others, writable);
    }

    /**
     * The text of the file with {@code contents}: {@code version} first, then {@code current}, then {@code saved} in
     * the order of the names, then the other entries. Objects are indented by two spaces, and arrays of single values
     * are written on one line, such as {@code [10.5, 64.5, 0.5]}.
     *
     * @param contents what the file holds
     * @return the text, or null when there is nothing to keep but the version
     */
    static @Nullable String text(Contents contents) {
        JsonObject root = new JsonObject();
        root.addProperty("version", VERSION);
        PlacedCurve current = contents.data().current();
        if (contents.currentJson() != null) {
            root.add("current", GSON.fromJson(contents.currentJson(), JsonObject.class));
        } else if (current != null) {
            root.add("current", json(current.world(), null, current.curve()));
        }
        if (!contents.data().saved().isEmpty()) {
            JsonObject saved = new JsonObject();
            contents.data().saved().forEach((name, curve) -> {
                String json = contents.savedJson().get(name);
                saved.add(name, json != null
                        ? GSON.fromJson(json, JsonObject.class)
                        : json(curve.world(), curve.origin(), curve.curve()));
            });
            root.add("saved", saved);
        }
        for (Map.Entry<String, JsonElement> entry : contents.others().entrySet()) {
            root.add(entry.getKey(), entry.getValue());
        }
        if (root.size() == 1) return null;

        StringBuilder text = new StringBuilder();
        append(text, root, "");
        return text.append('\n').toString();
    }

    /** The object of {@code text}, read strictly: no comments, no names without quotes and no NaN. */
    private static JsonObject parse(String text) throws InvalidFileException {
        // A new JsonReader is strict. Gson.fromJson and JsonParser.parseReader make it lenient while they read
        // (Gson 2.10), so the adapter reads it instead.
        JsonReader reader = new JsonReader(new StringReader(text.startsWith("﻿") ? text.substring(1) : text));
        JsonElement root;
        try {
            root = GSON.getAdapter(JsonElement.class).read(reader);
            if (reader.peek() != JsonToken.END_DOCUMENT) {
                throw new InvalidFileException("has more after its JSON");
            }
        } catch (IOException | JsonParseException | IllegalStateException e) {
            throw new InvalidFileException("could not be read as JSON: " + e.getMessage());
        }
        if (!(root instanceof JsonObject object)) {
            throw new InvalidFileException("does not hold a JSON object");
        }
        return object;
    }

    /** The saved curve {@code name}, or null when it cannot be used (see {@link #curve}). */
    private static @Nullable ReadCurve saved(String name, JsonElement value, List<String> problems) {
        if (!SavedCurve.isValidName(name)) {
            problems.add("a saved curve has a name that is empty, longer than " + SavedCurve.MAX_NAME_LENGTH
                    + " characters, or cannot be written in UTF-8, so it was left out");
            return null;
        }
        return curve(value, "the saved curve " + CurveJson.quote(name), true, problems);
    }

    /**
     * The curve of {@code value}, or null when it cannot be used; the parts left out go to problems. A curve keeps its
     * JSON, to be written back as it was, unless a point of it was left out: then it is written from its parts.
     *
     * @param label what the curve is called in the problems about it, such as {@code current}
     * @param saved whether it is a saved curve, which has an {@code origin} and is named in the problems about its
     *         points; for the curve the player works on, an {@code origin} is an entry of its type, kept as it is
     */
    private static @Nullable ReadCurve curve(
            JsonElement value,
            String label,
            boolean saved,
            List<String> problems) {
        String leftOut = saved ? ", so it was left out" : ", so the curve was left out";
        if (!(value instanceof JsonObject object)) {
            problems.add(label + " is not an object" + leftOut);
            return null;
        }
        String type = string(object.get("type"));
        if (type == null) {
            problems.add(label + " has no type" + leftOut);
            return null;
        }
        String world = string(object.get("world"));
        if (world == null) {
            problems.add(label + " has no world" + leftOut);
            return null;
        }
        // Such text would make the whole file fail to be written
        if (hasHalfCharacter(object)) {
            problems.add(label + " has text that cannot be written in UTF-8" + leftOut);
            return null;
        }

        JsonObject kept = object;
        BlockVector3 origin = null;
        JsonElement originElement = saved ? object.get("origin") : null;
        if (originElement != null && !originElement.isJsonNull()) {
            origin = block(originElement);
            if (origin == null) {
                problems.add("origin of " + label + " is not three whole numbers from -" + (long) MAX_COORDINATE
                        + " to " + (long) MAX_COORDINATE + ", so it was left out");
                kept = object.deepCopy();
                kept.remove("origin");
            }
        }
        if (!type.equals(BezierCurve.TYPE)) {
            String json = GSON.toJson(kept);
            return new ReadCurve(new SavedCurve(world, origin, new UnknownCurve(type, json)), json);
        }

        if (!(object.get("points") instanceof JsonObject pointsObject)) {
            problems.add(label + " has no points, so the curve was left out");
            return null;
        }
        int problemsBefore = problems.size();
        NavigableMap<Integer, CurvePoint> points = points(pointsObject, saved ? " of " + label : "", problems);
        String json = problems.size() == problemsBefore ? GSON.toJson(kept) : null;
        return new ReadCurve(new SavedCurve(world, origin, new BezierCurve(points)), json);
    }

    /**
     * The points of a curve of the type {@code bezier}; the parts left out go to problems.
     *
     * @param ofCurve added after the point in the problems about a point, such as {@code  of the saved curve "a"},
     *         or empty
     */
    private static NavigableMap<Integer, CurvePoint> points(
            JsonObject pointsObject,
            String ofCurve,
            List<String> problems) {
        NavigableMap<Integer, CurvePoint> points = new TreeMap<>();
        for (Map.Entry<String, JsonElement> entry : pointsObject.entrySet()) {
            String key = entry.getKey();
            String point = "the point " + key + ofCurve;
            Integer n = pointNumber(key);
            if (n == null) {
                problems.add(point + " is not a number from 1, so it was left out");
                continue;
            }
            if (!(entry.getValue() instanceof JsonObject partsObject)) {
                problems.add(point + " is not an object, so it was left out");
                continue;
            }

            CurvePoint curvePoint = CurvePoint.EMPTY;
            for (Part part : Part.values()) {
                JsonElement value = partsObject.get(CurveJson.name(part));
                if (value == null || value.isJsonNull()) continue;
                Vector3 position = position(value);
                if (position == null) {
                    problems.add(CurveJson.name(part) + " of " + point + " is not three numbers from -"
                            + (long) MAX_COORDINATE + " to " + (long) MAX_COORDINATE + ", so it was left out");
                } else {
                    curvePoint = curvePoint.with(part, position);
                }
            }
            points.put(n, curvePoint);
        }
        return points;
    }

    /**
     * Whether a text in {@code element}, or the name of an entry in it, cannot be written in UTF-8, as it has half of a
     * surrogate pair without the other half.
     */
    private static boolean hasHalfCharacter(JsonElement element) {
        switch (element) {
            case JsonObject object -> {
                for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
                    if (hasHalfCharacter(entry.getKey()) || hasHalfCharacter(entry.getValue())) return true;
                }
                return false;
            }
            case JsonArray array -> {
                for (JsonElement each : array) {
                    if (hasHalfCharacter(each)) return true;
                }
                return false;
            }
            case JsonPrimitive primitive -> {
                return primitive.isString() && hasHalfCharacter(primitive.getAsString());
            }
            default -> {
                return false;
            }
        }
    }

    private static boolean hasHalfCharacter(String text) {
        return !StandardCharsets.UTF_8.newEncoder().canEncode(text);
    }

    /** The JSON of {@code curve} in {@code world}, saved at {@code origin} when it is not null. */
    private static JsonObject json(String world, @Nullable BlockVector3 origin, Curve curve) {
        return switch (curve) {
            case UnknownCurve unknown -> GSON.fromJson(unknown.json(), JsonObject.class);
            case BezierCurve bezier -> {
                JsonObject object = new JsonObject();
                object.addProperty("type", bezier.type());
                object.addProperty("world", world);
                if (origin != null) {
                    JsonArray coordinates = new JsonArray();
                    coordinates.add(origin.x());
                    coordinates.add(origin.y());
                    coordinates.add(origin.z());
                    object.add("origin", coordinates);
                }
                object.add("points", CurveJson.pointsObject(bezier.points()));
                yield object;
            }
        };
    }

    /** The number of a point, or null when {@code key} is not a number from 1 that fits in an int. */
    private static @Nullable Integer pointNumber(String key) {
        if (!POINT_NUMBER.matcher(key).matches()) return null;
        try {
            return Integer.parseInt(key);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** The position of three numbers, or null when {@code element} is not three numbers within the coordinates. */
    private static @Nullable Vector3 position(JsonElement element) {
        if (!(element instanceof JsonArray array) || array.size() != 3) return null;
        double[] coordinates = new double[3];
        for (int i = 0; i < 3; i++) {
            if (!(array.get(i) instanceof JsonPrimitive primitive) || !primitive.isNumber()) return null;
            double value = primitive.getAsDouble();
            // A number too large for a double reads as an infinity
            if (!(Math.abs(value) <= MAX_COORDINATE)) return null;
            coordinates[i] = value;
        }
        return Vector3.at(coordinates[0], coordinates[1], coordinates[2]);
    }

    /** The block of three whole numbers, or null when {@code element} is not three whole numbers within them. */
    private static @Nullable BlockVector3 block(JsonElement element) {
        if (!(element instanceof JsonArray array) || array.size() != 3) return null;
        int[] coordinates = new int[3];
        for (int i = 0; i < 3; i++) {
            if (!(array.get(i) instanceof JsonPrimitive primitive) || !primitive.isNumber()) return null;
            String number = primitive.getAsString();
            if (!INTEGER.matcher(number).matches()) return null;
            BigInteger value = new BigInteger(number);
            if (value.abs().compareTo(BigInteger.valueOf((long) MAX_COORDINATE)) > 0) return null;
            coordinates[i] = value.intValueExact();
        }
        return BlockVector3.at(coordinates[0], coordinates[1], coordinates[2]);
    }

    private static @Nullable String string(@Nullable JsonElement element) {
        return element instanceof JsonPrimitive primitive && primitive.isString() ? primitive.getAsString() : null;
    }

    /**
     * Copies {@code file} into {@code backupFolder} and logs {@code problems}.
     *
     * @return whether it was copied, so that the file may be written
     */
    private static boolean backUp(Path file, Path backupFolder, Clock clock, List<String> problems) {
        for (String problem : problems) {
            console().warning(file + ": " + problem);
        }
        Path backup = SafeFiles.backupPath(file, backupFolder, clock);
        try {
            Files.createDirectories(backupFolder);
            Files.copy(file, backup);
        } catch (IOException e) {
            console().warning("Could not copy " + file + " into " + backupFolder + ", so it is not written while "
                    + "the player is on", e);
            return false;
        }
        console().info("The previous " + file + " is saved as " + backup);
        return true;
    }

    /** Moves {@code file}, which cannot be read, into {@code backupFolder}, and logs {@code problem}. */
    private static Contents moveAside(Path file, Path backupFolder, Clock clock, String problem) {
        Path backup = SafeFiles.backupPath(file, backupFolder, clock);
        try {
            Files.createDirectories(backupFolder);
            Files.move(file, backup);
        } catch (IOException e) {
            console().warning(file + " " + problem + ", and could not be moved into " + backupFolder + ", so it is "
                    + "not written while the player is on", e);
            return Contents.empty(false);
        }
        console().warning(file + " " + problem + ", so it was moved to " + backup + " and the player has no curve");
        return Contents.empty(true);
    }

    private static void append(StringBuilder text, JsonElement element, String indent) {
        if (element instanceof JsonObject object) {
            if (object.size() == 0) {
                text.append("{}");
                return;
            }
            String inner = indent + "  ";
            text.append("{\n");
            boolean first = true;
            for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
                if (!first) text.append(",\n");
                first = false;
                text.append(inner).append(CurveJson.quote(entry.getKey())).append(": ");
                append(text, entry.getValue(), inner);
            }
            text.append('\n').append(indent).append('}');
        } else if (element instanceof JsonArray array) {
            appendArray(text, array, indent);
        } else {
            text.append(GSON.toJson(element));
        }
    }

    private static void appendArray(StringBuilder text, JsonArray array, String indent) {
        boolean singleValues = true;
        for (JsonElement element : array) {
            singleValues &= element.isJsonPrimitive() || element.isJsonNull();
        }
        if (singleValues) {
            text.append('[');
            for (int i = 0; i < array.size(); i++) {
                if (i > 0) text.append(", ");
                text.append(GSON.toJson(array.get(i)));
            }
            text.append(']');
            return;
        }

        String inner = indent + "  ";
        text.append("[\n");
        for (int i = 0; i < array.size(); i++) {
            if (i > 0) text.append(",\n");
            text.append(inner);
            append(text, array.get(i), inner);
        }
        text.append('\n').append(indent).append(']');
    }

    /** A file that cannot be read, with what is wrong with it, to follow its name. */
    private static final class InvalidFileException extends Exception {
        InvalidFileException(String message) {
            super(message);
        }
    }
}
