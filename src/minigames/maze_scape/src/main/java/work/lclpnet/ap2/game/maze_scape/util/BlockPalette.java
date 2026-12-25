package work.lclpnet.ap2.game.maze_scape.util;

import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;
import work.lclpnet.ap2.impl.map.PropertyUtil;
import work.lclpnet.gaco.ds.WeightedList;
import work.lclpnet.kibu.util.BlockStateUtils;

import java.util.List;
import java.util.Map;
import java.util.Random;

public class BlockPalette {

    private final WeightedList<BlockState> states;

    public BlockPalette(WeightedList<BlockState> states) {
        this.states = states;
    }

    public BlockState sample(Random random) {
        return states.getRandomElement(random);
    }

    public static WeightedList<BlockState> parseStates(List<?> array, Logger logger) {
        WeightedList<BlockState> states = new WeightedList<>(array.size());

        int nextIndex = 0;

        for (Object o : array) {
            int i = nextIndex++;

            if (!(o instanceof Map<?, ?> entry)) {
                logger.warn("Invalid palette entry at index {}, expected map but got {}", i, o != null ? o.getClass().getSimpleName() : null);
                continue;
            }

            float weight = PropertyUtil.optFloat(entry, "weight", Float.NaN);

            if (Float.isNaN(weight)) {
                logger.error("Weight undefined for palette entry at index {}", i);
                continue;
            }

            if (weight <= 0) {
                logger.error("Negative weight configured for entry at index {}", i);
                continue;
            }

            String str = PropertyUtil.optString(entry, "state");

            if (str == null) {
                logger.error("State undefined for palette entry at index {}", i);
                continue;
            }

            BlockState state = BlockStateUtils.parse(str);

            if (state == null) {
                logger.error("Unknown block state {} for entry at index {}", str, i);
                continue;
            }

            states.add(state, weight);
        }

        return states;
    }
}
