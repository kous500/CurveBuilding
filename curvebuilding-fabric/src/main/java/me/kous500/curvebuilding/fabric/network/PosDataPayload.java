package me.kous500.curvebuilding.fabric.network;

import me.kous500.curvebuilding.curve.BezierCurve;
import me.kous500.curvebuilding.curve.CurvePoint;
import me.kous500.curvebuilding.fabric.compat.FabricCompat;
import me.kous500.curvebuilding.math.Vector3;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * The positions of a player, sent to their client for the preview.
 *
 * @param curve the curve with the positions, without points to show none
 */
public record PosDataPayload(BezierCurve curve) implements CustomPacketPayload {
    /**
     * The type of this payload.
     */
    public static final CustomPacketPayload.Type<PosDataPayload> ID = FabricCompat.payloadType("bezier-pos");
    /**
     * Writes and reads this payload.
     */
    public static final StreamCodec<FriendlyByteBuf, PosDataPayload> CODEC =
            StreamCodec.of(PosDataPayload::encoder, PosDataPayload::decoder);

    @Override
    public Type<PosDataPayload> type() {
        return ID;
    }

    // Same wire format as FriendlyByteBuf#writeMap, which Minecraft 26.3 removed
    private static void encoder(FriendlyByteBuf buf, PosDataPayload payload) {
        buf.writeVarInt(payload.curve.points().size());
        for (Map.Entry<Integer, CurvePoint> entry : payload.curve.points().entrySet()) {
            buf.writeInt(entry.getKey());

            for (CurvePoint.Part part : CurvePoint.Part.values()) {
                Vector3 position = entry.getValue().get(part);
                if (position != null) {
                    buf.writeBoolean(true);
                    buf.writeDouble(position.x());
                    buf.writeDouble(position.y());
                    buf.writeDouble(position.z());
                } else {
                    buf.writeBoolean(false);
                }
            }
        }
    }

    private static PosDataPayload decoder(FriendlyByteBuf buf) {
        NavigableMap<Integer, CurvePoint> points = new TreeMap<>();
        int size = buf.readVarInt();
        for (int n = 0; n < size; n++) {
            int key = buf.readInt();

            CurvePoint point = CurvePoint.EMPTY;
            for (CurvePoint.Part part : CurvePoint.Part.values()) {
                if (buf.readBoolean()) {
                    point = point.with(part, Vector3.at(buf.readDouble(), buf.readDouble(), buf.readDouble()));
                }
            }
            points.put(key, point);
        }

        return new PosDataPayload(new BezierCurve(points));
    }
}
