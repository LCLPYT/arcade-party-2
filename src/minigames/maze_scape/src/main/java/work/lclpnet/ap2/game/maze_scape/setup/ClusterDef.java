package work.lclpnet.ap2.game.maze_scape.setup;

import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import work.lclpnet.ap2.impl.map.PropertyUtil;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public record ClusterDef(float chance, int minPieces, int maxPieces, Set<StructurePiece> pieces) {

    public ClusterDef(float chance, int minPieces, int maxPieces) {
        this(chance, minPieces, maxPieces, new LinkedHashSet<>());
    }

    public ClusterDef {
        minPieces = Math.max(minPieces, 1);
        maxPieces = Math.max(minPieces, maxPieces);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        ClusterDef that = (ClusterDef) o;
        return Float.compare(chance, that.chance) == 0 && minPieces == that.minPieces && maxPieces == that.maxPieces;
    }

    @Override
    public int hashCode() {
        return Objects.hash(chance, minPieces, maxPieces);
    }

    @Nullable
    public static ClusterDef fromProps(Map<?, ?> props, Logger logger) {
        Number chance = PropertyUtil.optNumber(props, "chance");

        if (chance == null) {
            logger.warn("Cluster definition is missing the 'chance' float property");
            return null;
        }

        Number minPieces = PropertyUtil.optNumber(props, "min-pieces");

        if (minPieces == null) {
            logger.warn("Cluster definition is missing the 'min-pieces' int property");
            return null;
        }

        Number maxPieces = PropertyUtil.optNumber(props, "max-pieces");

        if (maxPieces == null) {
            logger.warn("Cluster definition is missing the 'max-pieces' int property");
            return null;
        }

        return new ClusterDef(chance.floatValue(), minPieces.intValue(), maxPieces.intValue());
    }
}
