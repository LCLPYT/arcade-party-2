package work.lclpnet.ap2.impl.util.effect;

import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffects;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import work.lclpnet.ap2.ApConstants;

import java.util.*;

public class ApEffects {

    private static final Map<Identifier, ApEffect> effects = new HashMap<>();
    public static final ApEffect DARKNESS = new PotionApEffect(MobEffects.DARKNESS, 0);
    public static final ApEffect NIGHT_VISION = new PotionApEffect(MobEffects.NIGHT_VISION, 0);

    static {
        register(ApConstants.identifier("darkness"), DARKNESS);
        register(ApConstants.identifier("night_vision"), NIGHT_VISION);
    }

    private static void register(Identifier id, ApEffect effect) {
        Objects.requireNonNull(id);
        Objects.requireNonNull(effect);

        effects.put(id, effect);
    }

    private ApEffects() {}

    @Nullable
    public static ApEffect tryFrom(Identifier id) {
        return effects.get(id);
    }

    public static Set<ApEffect> fromList(List<?> list, Logger logger) {
        Set<ApEffect> effects = new HashSet<>(list.size());

        for (Object obj : list) {
            if (!(obj instanceof String str)) {
                logger.warn("Invalid effect entry of type {}", obj != null ? obj.getClass().getSimpleName() : null);
                continue;
            }

            Identifier id = Identifier.parse(str);
            ApEffect effect = ApEffects.tryFrom(id);

            if (effect == null) {
                logger.warn("Unknown effect {}", id);
                continue;
            }

            effects.add(effect);
        }

        return effects;
    }
}
