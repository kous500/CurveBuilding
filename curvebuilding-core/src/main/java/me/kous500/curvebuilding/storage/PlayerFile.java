package me.kous500.curvebuilding.storage;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import me.kous500.curvebuilding.curve.CurvePoint;
import me.kous500.curvebuilding.curve.CurvePoint.Part;
import me.kous500.curvebuilding.curve.SavedCurves;
import me.kous500.curvebuilding.curve.StoredCurve;
import me.kous500.curvebuilding.math.BlockVector3;
import me.kous500.curvebuilding.math.Vector3;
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
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.regex.Pattern;

import static me.kous500.curvebuilding.log.Log.console;
import static me.kous500.curvebuilding.storage.CurveJson.GSON;

/**
 * The JSON file of one player. It holds {@code version}, the version of its format; {@code current}, the curve the
 * player is working on; {@code saved}, the curves they saved by name; and other entries for other data of the player,
 * which are written back as they are read. A curve is an object with its {@code type}, its {@code world} and the
 * entries of its type; a saved curve also has its {@code origin}, the block the player was in when they saved it. The
 * type {@code bezier} has the {@code points} of {@code //bcpos} by their number.
 */
final class PlayerFile {
    static final int VERSION = 1;
    static final String BEZIER = StoredCurve.BEZIER;
    private static final double MAX_COORDINATE = 30_000_000;
    private static final Pattern POINT_NUMBER = Pattern.compile("[1-9][0-9]*");
    private static final Pattern INTEGER = Pattern.compile("-?[0-9]+");

    private PlayerFile() {
        throw new UnsupportedOperationException("Utility class cannot be instantiated");
    }

    /**
     * What the file of a player holds. Nothing here is changed after it is made, so it can be written on another
     * thread.
     *
     * @param current the curve the player is working on, or null; one of a type this version does not know stays in
     *         the file until the player sets a new curve
     * @param saved the curves the player saved, by their name
     * @param others the entries besides {@code version}, {@code current} and {@code saved}, in the order of the file
     * @param writable whether the file may be written: false when it could not be read, or is in a newer format
     */
    record Contents(
            @Nullable StoredCurve current,
            NavigableMap<String, StoredCurve> saved,
            JsonObject others,
            boolean writable) {
        Contents {
            saved = Collections.unmodifiableNavigableMap(new TreeMap<>(saved));
        }

        /** Nothing, in a file that {@code writable} says whether to write. */
        static Contents empty(boolean writable) {
            return new Contents(null, Collections.emptyNavigableMap(), new JsonObject(), writable);
        }

        /** These contents with {@code current} as the curve the player is working on, and the same saved curves. */
        Contents withCurrent(@Nullable StoredCurve current) {
            return new Contents(current, saved, others, writable);
        }

        /** These contents with {@code saved} as the curves the player saved, and the same curve they work on. */
        Contents withSaved(Map<String, StoredCurve> saved) {
            return new Contents(current, new TreeMap<>(saved), others, writable);
        }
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
        StoredCurve current = null;
        JsonElement currentElement = root.get("current");
        if (currentElement != null && !currentElement.isJsonNull()) {
            current = curve(currentElement, "current", false, problems);
            if (current != null && current.points() == null) {
                console().warning(file + " has a curve of the type " + current.type() + ", which this version does "
                        + "not know. It stays in the file until the player sets a new curve.");
            }
        }

        NavigableMap<String, StoredCurve> saved = new TreeMap<>();
        JsonElement savedElement = root.get("saved");
        if (savedElement instanceof JsonObject object) {
            for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
                StoredCurve savedCurve = saved(entry.getKey(), entry.getValue(), problems);
                if (savedCurve != null) saved.put(entry.getKey(), savedCurve);
            }
        } else if (savedElement != null && !savedElement.isJsonNull()) {
            problems.add("saved is not an object, so the saved curves were left out");
        }

        boolean writable = problems.isEmpty() || backUp(file, backupFolder, clock, problems);
        return new Contents(current, saved, others, writable);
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
        StoredCurve current = contents.current();
        if (current != null) root.add("current", json(current));
        if (!contents.saved().isEmpty()) {
            JsonObject saved = new JsonObject();
            contents.saved().forEach((name, savedCurve) -> saved.add(name, json(savedCurve)));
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
    private static @Nullable StoredCurve saved(String name, JsonElement value, List<String> problems) {
        if (!SavedCurves.isValidName(name)) {
            problems.add("a saved curve has a name that is empty, longer than " + SavedCurves.MAX_NAME_LENGTH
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
    private static @Nullable StoredCurve curve(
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
        if (!type.equals(BEZIER)) return new StoredCurve(type, world, origin, null, GSON.toJson(kept));

        if (!(object.get("points") instanceof JsonObject pointsObject)) {
            problems.add(label + " has no points, so the curve was left out");
            return null;
        }
        int problemsBefore = problems.size();
        NavigableMap<Integer, CurvePoint> points = points(pointsObject, saved ? " of " + label : "", problems);
        boolean pointsInFull = problems.size() == problemsBefore;
        return new StoredCurve(type, world, origin, points, pointsInFull ? GSON.toJson(kept) : null);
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

    /** The JSON of {@code curve}: as it was read when it was read in full, or else from its parts. */
    private static JsonElement json(StoredCurve curve) {
        if (curve.json() != null) return GSON.fromJson(curve.json(), JsonObject.class);

        JsonObject object = new JsonObject();
        object.addProperty("type", curve.type());
        object.addProperty("world", curve.world());
        BlockVector3 origin = curve.origin();
        if (origin != null) {
            JsonArray coordinates = new JsonArray();
            coordinates.add(origin.x());
            coordinates.add(origin.y());
            coordinates.add(origin.z());
            object.add("origin", coordinates);
        }
        if (curve.points() != null) object.add("points", CurveJson.pointsObject(curve.points()));
        return object;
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
