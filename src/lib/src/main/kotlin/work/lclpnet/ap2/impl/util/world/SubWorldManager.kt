package work.lclpnet.ap2.impl.util.world

import kotlinx.coroutines.*
import kotlinx.coroutines.future.await
import kotlinx.coroutines.future.future
import net.minecraft.core.registries.Registries
import net.minecraft.resources.Identifier
import net.minecraft.resources.ResourceKey
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerLevel
import work.lclpnet.ap2.impl.map.MapFacade
import work.lclpnet.game.impl.LevelContainer
import work.lclpnet.game.impl.LevelUnloader
import work.lclpnet.game.map.GameMap
import work.lclpnet.game.map.extractWorld
import work.lclpnet.kibu.hook.HookRegistrar
import work.lclpnet.kibu.world.KibuLevels
import work.lclpnet.kibu.world.mixin.MinecraftServerAccessor
import work.lclpnet.map_api.GameMapApi
import work.lclpnet.map_api.data.WorldData
import java.util.concurrent.CompletableFuture

/**
 * Manages additional levels that are bundled in the asset of a map.
 */
class SubWorldManager(
    private val mapFacade: MapFacade,
    private val server: MinecraftServer,
    private val container: LevelContainer,
) : AutoCloseable {

    private val unloader = LevelUnloader(server, container)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun init(hooks: HookRegistrar) {
        unloader.init(hooks)
    }

    /**
     * Loads a level from a world archive.
     * @param map The map that contains the archive.
     * @param file The path of the archive within the map asset.
     * @param id The id of the level to create.
     */
    fun loadWorldWithData(map: GameMap, file: String, id: Identifier): CompletableFuture<WorldWithData> = scope.future {
        val key = ResourceKey.create(Registries.DIMENSION, id)
        val data = GameMapApi.get(server).dataManager.awaitWorldData(key)

        val session = (server as MinecraftServerAccessor).storageSource

        extractWorld(session.getDimensionPath(key)) { mapFacade.openFile(map, file) }

        val level = withContext(server.asCoroutineDispatcher()) {
            val handle = KibuLevels.getInstance().getWorldManager(server)
                .openPersistentLevel(id)
                .orElseThrow { NoSuchElementException("Failed to load level $id") }

            container.trackHandle(handle)

            handle.asLevel()
        }

        WorldWithData(level, data.await())
    }

    fun unloadWorld(world: ServerLevel): CompletableFuture<Void?> = scope.future {
        withContext(server.asCoroutineDispatcher()) {
            unloader.unloadMap(world.dimension())
        }

        null
    }

    /** Cancels pending operations. Levels that are already loaded are managed by the level container. */
    override fun close() {
        scope.cancel()
    }

    @JvmRecord
    data class WorldWithData(val world: ServerLevel, val data: WorldData)
}
