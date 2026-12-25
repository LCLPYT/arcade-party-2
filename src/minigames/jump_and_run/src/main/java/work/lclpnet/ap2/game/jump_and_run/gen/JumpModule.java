package work.lclpnet.ap2.game.jump_and_run.gen;

import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import work.lclpnet.ap2.impl.map.PropertyUtil;
import work.lclpnet.ap2.impl.util.effect.ApEffect;
import work.lclpnet.ap2.impl.util.effect.ApEffects;

import java.util.List;
import java.util.Map;
import java.util.Set;

public record JumpModule(String path, Data data) {

    public static @Nullable JumpModule fromProps(Map<?, ?> props, Logger logger) {
        String path = PropertyUtil.optString(props, "path");

        if (path == null) {
            logger.error("Path not configured for jump module");
            return null;
        }

        float value = PropertyUtil.optFloat(props, "value", 1f);

        List<?> effectList = PropertyUtil.optList(props, "effects");
        Set<ApEffect> effects = effectList != null ? ApEffects.fromList(effectList, logger) : Set.of();

        return new JumpModule(path, new Data(value, effects));
    }

    public record Data(float estimatedMinutes, Set<ApEffect> effects) {}
}
