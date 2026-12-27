package me.kous500.curvebuilding.commands.pos;

import com.sk89q.worldedit.entity.Player;
import com.sk89q.worldedit.util.formatting.component.InvalidComponentException;
import com.sk89q.worldedit.util.formatting.component.PaginationBox;
import com.sk89q.worldedit.util.formatting.component.TextComponentProducer;
import com.sk89q.worldedit.util.formatting.text.Component;
import com.sk89q.worldedit.util.formatting.text.TextComponent;
import com.sk89q.worldedit.util.formatting.text.event.ClickEvent;
import com.sk89q.worldedit.util.formatting.text.event.HoverEvent;
import com.sk89q.worldedit.util.formatting.text.format.Style;
import com.sk89q.worldedit.util.formatting.text.format.TextColor;
import me.kous500.curvebuilding.commands.bc.CurveLength;
import me.kous500.curvebuilding.curve.CurvePoint;
import me.kous500.curvebuilding.curve.CurvePoint.Part;
import me.kous500.curvebuilding.curve.StoredCurve;
import me.kous500.curvebuilding.math.BlockVector3;
import me.kous500.curvebuilding.math.Vector3;
import me.kous500.curvebuilding.message.Message;
import me.kous500.curvebuilding.storage.CurveJson;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.NavigableMap;
import java.util.function.IntFunction;

import static me.kous500.curvebuilding.message.Messages.getComponent;
import static me.kous500.curvebuilding.message.Messages.getMessage;

/**
 * The details of a curve that {@code //bcpos info} and {@code //bcpos preset} show, and the pages and the buttons they
 * are shown with.
 */
final class CurveDetails {
    /** The most characters of the points as JSON that are shown; more are cut off with an ellipsis. */
    static final int MAX_POINTS_SHOWN = 1000;
    /**
     * The lines of each page of the details, and the most lines of them that a list shows under the pointer. They are
     * more than the lines of a page of a list, as a point takes up to three.
     */
    static final int INFO_LINES_PER_PAGE = 15;
    /** The style of the text of the details, apart from the values. */
    private static final Style TEXT = Style.of(TextColor.GRAY);

    private CurveDetails() {
        throw new UnsupportedOperationException("Utility class cannot be instantiated");
    }

    /**
     * Shows {@code page} of {@code lines} under {@code title}, in pages of {@link #INFO_LINES_PER_PAGE} lines, with
     * buttons to the other pages that run {@code pageCommand}, in which {@code %page%} is the page.
     */
    static void showInfo(Player player, String title, String pageCommand, List<Component> lines, int page) {
        showPage(player, pages(title, pageCommand, lines.size(), lines::get, INFO_LINES_PER_PAGE), page);
    }

    /**
     * The lines of the details: those of {@link #summary}, then each point and its handles under a heading (see
     * {@link #pointLines}), or, for a type that this version lacks, the points as JSON when there are some.
     */
    static List<Component> infoLines(
            String type,
            String world,
            @Nullable BlockVector3 origin,
            @Nullable NavigableMap<Integer, CurvePoint> points,
            @Nullable String pointsJson) {
        List<Component> lines = summary(type, world, origin, points);
        if (points != null) {
            lines.addAll(pointLines(points));
        } else if (pointsJson != null) {
            lines.add(field(Message.POS_INFO_POINTS, shortened(pointsJson)));
        }
        return lines;
    }

    /**
     * The details of {@code curve} that a list shows under the pointer: the lines of {@link #infoLines} up to
     * {@link #INFO_LINES_PER_PAGE}, as on the first page of the details, then an ellipsis when there are more.
     */
    static Component hover(StoredCurve curve) {
        List<Component> lines =
                infoLines(curve.type(), curve.world(), curve.origin(), curve.points(), pointsJson(curve));
        int shown = Math.min(lines.size(), INFO_LINES_PER_PAGE);
        TextComponentProducer details = new TextComponentProducer();
        for (int i = 0; i < shown; i++) {
            if (i > 0) details.newline();
            details.append(lines.get(i));
        }
        if (lines.size() > shown) {
            details.newline();
            details.append(TextComponent.of("…", TextColor.GRAY));
        }
        return details.create();
    }

    /**
     * The points of {@code curve} as JSON on one line: as they were read from the file, or as a file has them for a
     * curve saved since.
     */
    static @Nullable String pointsJson(StoredCurve curve) {
        if (curve.json() != null) return CurveJson.pointsOf(curve.json());
        return curve.points() != null ? CurveJson.points(curve.points()) : null;
    }

    /**
     * The pages of {@code size} lines under {@code title}, with buttons to the other pages that run
     * {@code pageCommand}, in which {@code %page%} is the page.
     *
     * @param line makes the line of a number from 0, only for the lines of the page shown
     * @param perPage the lines of a page, or 0 for the default of WorldEdit
     */
    static PaginationBox pages(String title, String pageCommand, int size, IntFunction<Component> line, int perPage) {
        PaginationBox box = new PaginationBox(title, pageCommand) {
            @Override
            public Component getComponent(int number) {
                return line.apply(number);
            }

            @Override
            public int getComponentsSize() {
                return size;
            }
        };
        if (perPage > 0) box.setComponentsPerPage(perPage);
        return box;
    }

    /** Shows {@code page} of {@code box} to {@code player}, or the error of WorldEdit when there is no such page. */
    static void showPage(Player player, PaginationBox box, int page) {
        try {
            player.print(box.create(page));
        } catch (InvalidComponentException e) {
            player.printError(e.getRichMessage());
        }
    }

    /**
     * {@code label} in {@code color}, which runs {@code command} when it is clicked, and says so under the pointer.
     * Gold is the color WorldEdit shows what can be clicked in.
     */
    static Component button(Message label, TextColor color, String command) {
        return TextComponent.of(getMessage(label), color)
                .clickEvent(ClickEvent.runCommand(command))
                .hoverEvent(HoverEvent.showText(TextComponent.of(getMessage(Message.POS_LINK_HOVER))));
    }

    /**
     * The lines of the type, the world, the origin when there is one, and the length as {@code //bc} shows it, or that
     * it is unknown for a type that this version lacks.
     */
    private static List<Component> summary(
            String type,
            String world,
            @Nullable BlockVector3 origin,
            @Nullable NavigableMap<Integer, CurvePoint> points) {
        List<Component> lines = new ArrayList<>();
        lines.add(field(Message.POS_INFO_TYPE, type));
        lines.add(field(Message.POS_INFO_WORLD, world));
        if (origin != null) lines.add(field(Message.POS_INFO_ORIGIN, coordinates(origin)));
        lines.add(points != null
                ? field(Message.POS_INFO_LENGTH, String.valueOf(Math.round(CurveLength.of(points) * 100) / 100.0))
                : getComponent(Message.POS_LENGTH_UNKNOWN, TEXT));
        return lines;
    }

    /**
     * The heading of the points, then a line for each point, such as {@code   2: (10.5, 64.5, 0.5)}, or that it has no
     * position, and under it a line for each handle that is set, such as {@code     f: (8.5, 64.5, 0.5)}.
     */
    private static List<Component> pointLines(NavigableMap<Integer, CurvePoint> points) {
        List<Component> lines = new ArrayList<>();
        lines.add(getComponent(Message.POS_INFO_POINTS_TITLE, TEXT));
        points.forEach((n, point) -> {
            Vector3 position = point.point();
            lines.add(TextComponent.builder()
                    .append(TextComponent.of("  " + n + ": ", TextColor.GRAY))
                    .append(TextComponent.of(position != null
                            ? position.toString()
                            : getMessage(Message.POS_INFO_NO_POSITION), TextColor.WHITE))
                    .build());
            for (Part part : new Part[]{Part.F, Part.B}) {
                Vector3 handle = point.get(part);
                if (handle == null) continue;
                lines.add(TextComponent.builder()
                        .append(TextComponent.of("    " + part.name().toLowerCase(Locale.ROOT) + ": ", TextColor.GRAY))
                        .append(TextComponent.of(handle.toString(), TextColor.WHITE))
                        .build());
            }
        });
        return lines;
    }

    /**
     * {@code text} up to {@link #MAX_POINTS_SHOWN} characters, with an ellipsis after it when it is cut. A character
     * of two halves, such as an emoji in a curve of a type this version lacks, is not cut in two.
     */
    private static String shortened(String text) {
        if (text.length() <= MAX_POINTS_SHOWN) return text;
        int end = MAX_POINTS_SHOWN;
        if (Character.isHighSurrogate(text.charAt(end - 1))) end--;
        return text.substring(0, end) + "…";
    }

    /**
     * The line of {@code message}, such as {@code Type: {0}}, with {@code value} in place of {@code {0}}: the text of
     * the message in gray, and the value in white.
     */
    private static Component field(Message message, String value) {
        return getComponent(message, TEXT, TextComponent.of(value, TextColor.WHITE));
    }

    private static String coordinates(BlockVector3 block) {
        return block.x() + ", " + block.y() + ", " + block.z();
    }
}
