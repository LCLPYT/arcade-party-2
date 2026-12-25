package work.lclpnet.ap2.impl.map;

import it.unimi.dsi.fastutil.Pair;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import work.lclpnet.ap2.impl.util.world.block_shape.BlockShape;
import work.lclpnet.ap2.impl.util.world.block_shape.BoxBlockShape;
import work.lclpnet.ap2.impl.util.world.block_shape.CylinderBlockShape;
import work.lclpnet.gaco.ds.BlockBox;
import work.lclpnet.gaco.math.SplinePath;
import work.lclpnet.gaco.math.Vec2i;
import work.lclpnet.game.map.GameMap;
import work.lclpnet.game.map.MapUtilsKt;
import work.lclpnet.kibu.util.BlockStateUtils;

import java.util.*;

import static java.lang.Math.floor;

public class MapUtil {

    /**
     * Reads two block positions from a {@link List}.
     * The first element of the resulting tuple will be this minimum position and the second the maximum.
     * @param tuple The list input.
     * @return A {@link Pair} of {@link BlockPos}. The first element is the minimum, the second the maximum.
     */
    public static BlockBox readBox(List<?> tuple) {
        if (tuple.size() < 2) throw new IllegalArgumentException("Tuple must be of size 2");

        List<?> first = getTuple(tuple, 0);
        List<?> second = getTuple(tuple, 1);

        if (first.size() < 3) throw new IllegalArgumentException("First tuple element must be of size 3");
        if (second.size() < 3) throw new IllegalArgumentException("Second tuple element must be of size 3");

        int x1 = getNumber(first, 0).intValue(), y1 = getNumber(first, 1).intValue(), z1 = getNumber(first, 2).intValue();
        int x2 = getNumber(second, 0).intValue(), y2 = getNumber(second, 1).intValue(), z2 = getNumber(second, 2).intValue();

        return new BlockBox(x1, y1, z1, x2, y2, z2);
    }

    public static BlockPos readBlockPos(List<?> tuple) {
        return optBlockPos(tuple).orElseThrow(() -> new IllegalArgumentException("Tuple must be of size 3"));
    }

    public static Optional<BlockPos> optBlockPos(List<?> tuple) {
        if (tuple.size() < 3) return Optional.empty();

        return Optional.of(new BlockPos(getNumber(tuple, 0).intValue(), getNumber(tuple, 1).intValue(), getNumber(tuple, 2).intValue()));
    }

    public static Vec3 readVec3d(List<?> tuple) {
        return optVec3d(tuple).orElseThrow(() -> new IllegalArgumentException("Tuple must be of size 3"));
    }

    public static Optional<Vec3> optVec3d(List<?> tuple) {
        if (tuple.size() < 3) return Optional.empty();

        return Optional.of(new Vec3(getNumber(tuple, 0).doubleValue(), getNumber(tuple, 1).doubleValue(), getNumber(tuple, 2).doubleValue()));
    }

    public static Vec3 readCenteredVec3d(List<?> tuple) {
        return optCenteredVec3d(tuple).orElseThrow(() -> new IllegalArgumentException("Tuple must be of size 3"));
    }

    public static Optional<Vec3> optCenteredVec3d(List<?> tuple) {
        if (tuple.size() < 3) return Optional.empty();

        return Optional.of(new Vec3(
                centeredDouble(getNumber(tuple, 0).doubleValue()),
                centeredDouble(getNumber(tuple, 1).doubleValue()),
                centeredDouble(getNumber(tuple, 2).doubleValue())
        ));
    }

    public static Vec2i readVec2i(List<?> tuple) {
        if (tuple.size() < 2) throw new IllegalArgumentException("Tuple must be of size 2");

        return new Vec2i(getNumber(tuple, 0).intValue(), getNumber(tuple, 1).intValue());
    }

    public static int readInt(Number number) {
        return number.intValue();
    }

    public static float readFloat(Number number) {
        return number.floatValue();
    }

    public static double readDouble(Number number) {
        return number.doubleValue();
    }

    /**
     * Read an angle in degrees.
     * @param number A number.
     * @return An angle in degrees between [-180, 180).
     */
    public static float readAngle(Number number) {
        return Mth.wrapDegrees(readFloat(number));
    }

    public static BlockState readBlockState(String string) {
        return Objects.requireNonNull(BlockStateUtils.parse(string), "Unknown block state");
    }

    public static void readBlockStates(List<?> list, Collection<BlockState> states, Logger logger) {
        for (Object obj : list) {
            if (!(obj instanceof String str)) {
                logger.warn("Invalid block state array entry {}", obj);
                continue;
            }

            BlockState state = readBlockState(str);
            states.add(state);
        }
    }

    @NotNull
    public static BlockShape readArea(GameMap map) {
        return readShape(PropertyUtil.getMap(map.getProperties(), "area"));
    }

    public static @Nullable BlockShape readOptShape(GameMap map, String key) {
        var props = PropertyUtil.optMap(map.getProperties(), key);

        if (props == null) return null;

        BlockPos mapSpawn = BlockPos.containing(MapUtilsKt.getSpawnPosition(map));

        return readShape(props, mapSpawn);
    }

    public static BlockShape readShape(GameMap map, String key) {
        BlockPos mapSpawn = BlockPos.containing(MapUtilsKt.getSpawnPosition(map));

        return readShape(PropertyUtil.getMap(map.getProperties(), key), mapSpawn);
    }

    public static BlockShape readShape(Map<?, ?> props) {
        return readShape(props, null);
    }

    @NotNull
    public static BlockShape readShape(Map<?, ?> props, @Nullable BlockPos spawn) {
        String type = PropertyUtil.getString(props, "type").toLowerCase(Locale.ROOT);

        return switch (type) {
            case CylinderBlockShape.TYPE -> {
                BlockPos origin = origin(props, spawn);
                int radius = PropertyUtil.getNumber(props, "radius").intValue();
                int height = PropertyUtil.getNumber(props, "height").intValue();

                yield new CylinderBlockShape(origin, radius, height);
            }
            case CylinderBlockShape.TYPE_CIRCLE -> {
                BlockPos origin = origin(props, spawn);
                int radius = PropertyUtil.getNumber(props, "radius").intValue();

                yield new CylinderBlockShape(origin, radius, 1);
            }
            case BoxBlockShape.TYPE_CUBE -> {
                BlockPos origin = origin(props, spawn);
                int radius = PropertyUtil.getNumber(props, "radius").intValue();

                yield new BoxBlockShape(BlockBox.ofRadius(origin, radius));
            }
            case BoxBlockShape.TYPE_BOX -> {
                List<?> tuple = PropertyUtil.getList(props, "bounds");
                BlockBox box = readBox(tuple);

                yield new BoxBlockShape(box);
            }
            default -> throw new IllegalStateException("Unknown area type " + type);
        };
    }

    private static BlockPos origin(Map<?, ?> props, @Nullable BlockPos fallback) {
        return Optional.<List<?>>ofNullable(PropertyUtil.optList(props, "origin"))
                .flatMap(MapUtil::optBlockPos)
                .or(() -> Optional.ofNullable(fallback))
                .orElseThrow(() -> new NoSuchElementException("Origin undefined"));
    }

    public static double centeredDouble(double d) {
        int i = (int) floor(d);

        if (Math.abs(d - i) < 1e-6) {
            // return centered block pos
            return i + 0.5;
        }

        return d;
    }

    public static Optional<SplinePath> readSplinePath(List<?> list, Logger logger) {
        List<Vec3> keypoints = new ArrayList<>(list.size());

        for (Object item : list) {
            if (!(item instanceof List<?> tuple)) {
                logger.error("Invalid spline path element: {}", item);
                continue;
            }

            keypoints.add(MapUtil.readCenteredVec3d(tuple));
        }

        return SplinePath.create(keypoints, logger);
    }


    private static List<?> getTuple(List<?> list, int index) {
        if (list.get(index) instanceof List<?> tuple) return tuple;

        throw new IllegalArgumentException("Element at index %d must be a list".formatted(index));
    }

    private static Number getNumber(List<?> list, int index) {
        if (list.get(index) instanceof Number number) return number;

        throw new IllegalArgumentException("Element at index %d must be a number".formatted(index));
    }

    private MapUtil() {}
}
