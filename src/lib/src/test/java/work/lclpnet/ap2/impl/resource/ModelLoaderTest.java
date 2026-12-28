package work.lclpnet.ap2.impl.resource;

import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import work.lclpnet.gaco.scene.object.BlockDisplayObject;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

class ModelLoaderTest {

    @BeforeAll
    public static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @ParameterizedTest
    @ValueSource(strings = {"arrow", "cross", "danger"})
    void load_bundledModel_hasVisibleBlocks(String name) throws IOException {
        var loader = new ModelLoader(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));

        try (var in = getClass().getResourceAsStream("/data/ap2/function/model/" + name + ".mcfunction")) {
            assertNotNull(in);

            var model = loader.load(in);
            assertNotNull(model);

            var displays = model.template().stream()
                    .filter(BlockDisplayObject.class::isInstance)
                    .map(BlockDisplayObject.class::cast)
                    .toList();

            assertFalse(displays.isEmpty());

            // unknown block state formats are silently parsed as air
            for (var display : displays) {
                assertFalse(display.getBlockState().isAir());
            }
        }
    }
}
