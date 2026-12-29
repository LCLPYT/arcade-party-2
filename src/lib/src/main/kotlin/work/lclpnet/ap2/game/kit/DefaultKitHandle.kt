package work.lclpnet.ap2.game.kit

import net.minecraft.core.RegistryAccess
import net.minecraft.resources.Identifier
import net.minecraft.server.level.ServerPlayer
import work.lclpnet.ap2.game.MiniGameHandle
import work.lclpnet.kibu.hook.HookRegistrar
import work.lclpnet.kibu.scheduler.api.TaskScheduler
import work.lclpnet.kibu.translate.Translations

data class DefaultKitHandle(
    override val gameId: Identifier,
    override val hooks: HookRegistrar,
    override val scheduler: TaskScheduler,
    override val translations: Translations,
    override val registries: RegistryAccess,
    override val readView: KitReadView,
    private val mayUseItemsFun: (ServerPlayer) -> Boolean,
) : KitHandle {

    constructor(
        gameHandle: MiniGameHandle,
        registries: RegistryAccess,
        readView: KitReadView,
        mayUseItems: (ServerPlayer) -> Boolean,
    ) : this(
        gameId = gameHandle.gameInfo.id,
        hooks = gameHandle.hooks,
        scheduler = gameHandle.scheduler,
        translations = gameHandle.translations,
        registries = registries,
        readView = readView,
        mayUseItemsFun = mayUseItems,
    )

    override fun mayUseItems(player: ServerPlayer): Boolean = mayUseItemsFun(player)
}
