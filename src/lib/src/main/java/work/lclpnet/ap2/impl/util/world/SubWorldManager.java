package work.lclpnet.ap2.impl.util.world;

import kotlinx.coroutines.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.apache.commons.io.FileUtils;
import org.slf4j.Logger;
import work.lclpnet.gaco.asset.AssetPath;
import work.lclpnet.gaco.asset.AssetRepository;
import work.lclpnet.gaco.asset.AssetRequestOptions;
import work.lclpnet.gaco.asset.AssetUriResource;
import work.lclpnet.game.impl.LevelContainer;
import work.lclpnet.game.impl.LevelUnloader;
import work.lclpnet.game.impl.WorldContainer;
import work.lclpnet.game.impl.WorldUnloader;
import work.lclpnet.game.io.copy.WorldCopier;
import work.lclpnet.kibu.hook.HookRegistrar;
import work.lclpnet.kibu.world.KibuLevels;
import work.lclpnet.kibu.world.mixin.MinecraftServerAccessor;
import work.lclpnet.map_api.GameMapApi;
import work.lclpnet.map_api.data.WorldData;
import xyz.nucleoid.fantasy.RuntimeLevelHandle;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.NoSuchElementException;
import java.util.concurrent.CompletableFuture;

public class SubWorldManager {

    private final AssetRepository repo;
    private final MinecraftServer server;
    private final LevelContainer container;
    private final LevelUnloader unloader;
    private final Logger logger;

    public SubWorldManager(AssetRepository repo, MinecraftServer server, LevelContainer container, Logger logger) {
        this.repo = repo;
        this.server = server;
        this.container = container;
        this.logger = logger;
        this.unloader = new LevelUnloader(server, container);
    }

    public void init(HookRegistrar hooks) {
        unloader.init(hooks);
    }

    public CompletableFuture<ServerLevel> loadWorld(AssetPath path, Identifier id) {
        return CompletableFuture.runAsync(() -> obtainWorld(path, id)).thenCompose(_ -> server.submit(() -> {
            RuntimeLevelHandle handle = KibuLevels.getInstance().getWorldManager(server)
                    .openPersistentLevel(id)
                    .orElseThrow(() -> new NoSuchElementException("Failed to load world"));

            container.trackHandle(handle);

            return handle.asLevel();
        }));
    }

    public CompletableFuture<WorldWithData> loadWorldWithData(AssetPath path, Identifier id) {
        var key = ResourceKey.create(Registries.DIMENSION, id);

        var dataFuture = GameMapApi.get(server).getDataManager().awaitWorldData(key);

        return loadWorld(path, id).thenCompose(world -> dataFuture.thenApply(data -> new WorldWithData(world, data)));
    }

    private void obtainWorld(AssetPath path, Identifier id) {
        var registryKey = ResourceKey.create(Registries.DIMENSION, id);

        LevelStorageSource.LevelStorageAccess session = ((MinecraftServerAccessor) server).getStorageSource();
        Path directory = session.getDimensionPath(registryKey);

        try {
            if (Files.exists(directory)) {
                FileUtils.forceDelete(directory.toFile());
            } else {
                Files.createDirectories(directory.getParent());
            }

            pullWorld(path, directory);
        } catch (IOException e) {
            throw new RuntimeException("Failed to download and extract world files", e);
        }
    }

    private void pullWorld(AssetPath path, Path target) throws IOException {
        var uris = repo.getUris(path, AssetRequestOptions.DEFAULT);

        for (AssetUriResource res : uris) {
            try {
                WorldCopier.get(res.resource()).copyTo(target);
                return;
            } catch (IOException e) {
                logger.debug("Failed to copy world source of world {} to {}", path, target, e);
            }
        }

        throw new IOException("Failed to copy world source: No map could be copied successfully. Please check the debug log for more details");
    }

    public CompletableFuture<Void> unloadWorld(ServerLevel world) {
        return unloader.unloadMap(world.dimension());
    }

    public record WorldWithData(ServerLevel world, WorldData data) {}
}
