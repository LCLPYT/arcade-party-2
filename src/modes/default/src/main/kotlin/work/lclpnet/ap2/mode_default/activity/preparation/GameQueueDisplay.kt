package work.lclpnet.ap2.mode_default.activity.preparation

import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.entity.Display
import net.minecraft.world.phys.Vec3
import org.joml.Vector3d
import work.lclpnet.ap2.api.base.GameStartContext
import work.lclpnet.ap2.game.MiniGame
import work.lclpnet.ap2.impl.base.GameQueue
import work.lclpnet.ap2.impl.map.MapUtil
import work.lclpnet.ap2.impl.map.getList
import work.lclpnet.ap2.impl.map.getNumber
import work.lclpnet.ap2.impl.map.optDouble
import work.lclpnet.ap2.impl.map.optMap
import work.lclpnet.gaco.dynamic_entities.DynamicEntityManager
import work.lclpnet.gaco.scene.MixedMountContext
import work.lclpnet.gaco.scene.Object3d
import work.lclpnet.gaco.scene.Scene
import work.lclpnet.gaco.scene.`object`.TranslatedTextDisplayObject
import work.lclpnet.game.map.GameMap
import work.lclpnet.kibu.translate.Translations
import kotlin.math.floor
import kotlin.math.max

private const val TEXT_HEIGHT = 0.25

class GameQueueDisplay(
    private val level: ServerLevel,
    private val map: GameMap,
    private val dynamicEntityManager: DynamicEntityManager,
    private val translations: Translations,
    private val queue: GameQueue,
    private val context: GameStartContext,
    private val isFinale: Boolean,
) {
    private val displays = mutableListOf<Object3d>()

    fun update(current: MiniGame?) {
        val gameQueue = map.properties.optMap("game-queue") ?: return

        val pos = MapUtil.readVec3d(gameQueue.getList("pos"))
        val height = max(1.0, gameQueue.getNumber("height").toDouble())
        val yaw = Math.toRadians(gameQueue.optDouble("yaw", 0.0) + 90f)

        val scene = Scene(MixedMountContext(level, dynamicEntityManager))

        remove()

        val frontDisplay = createDisplay(scene, pos, yaw, height, current)
        val backDisplay = createDisplay(scene, pos, yaw + Math.PI, height, current)

        scene.add(frontDisplay)
        scene.add(backDisplay)

        displays.add(frontDisplay)
        displays.add(backDisplay)
    }

    private fun createDisplay(
        scene: Scene,
        pos: Vec3,
        yaw: Double,
        height: Double,
        current: MiniGame?,
    ): Object3d {
        val display = Object3d(scene)
        display.position.set(pos.x(), pos.y(), pos.z())
        display.rotation.setAngleAxis(yaw, Vector3d(0.0, 1.0, 0.0))

        var offsetY = 0.0

        if (!isFinale) {
            offsetY = addUpcomingGames(height, if (current != null) 2 else 1, display)
        }

        current?.let { game ->
            val obj = TranslatedTextDisplayObject(scene, translations)
            val currentTitle = translations.translateText(game.titleKey).withStyle(ChatFormatting.AQUA)

            obj.controller().configure { controller ->
                controller.text = { lang: String ->
                    Component.literal("→ ")
                        .withStyle(ChatFormatting.YELLOW)
                        .append(currentTitle.translateTo(lang))
                }

                controller.displayFlags = Display.TextDisplay.FLAG_USE_DEFAULT_BACKGROUND
            }

            obj.position.set(0.0, offsetY, 0.0)

            offsetY += TEXT_HEIGHT

            display.addChild(obj)
        }

        val title = TranslatedTextDisplayObject(scene, translations)

        title.controller().configure { controller ->
            controller.text = translations.translateText("ap2.prepare.game_queue")
                .withStyle(ChatFormatting.YELLOW, ChatFormatting.UNDERLINE, ChatFormatting.BOLD)

            controller.displayFlags = Display.TextDisplay.FLAG_USE_DEFAULT_BACKGROUND
        }

        title.position.set(0.0, offsetY, 0.0)

        display.addChild(title)

        return display
    }

    fun remove() {
        for (display in displays) {
            display.detach()
        }

        displays.clear()
    }

    private fun addUpcomingGames(
        height: Double,
        reservedSpace: Int,
        parent: Object3d,
    ): Double {
        var offsetY = 0.0
        var preview = queue.preview()

        val amount = Math.clamp((floor(height / TEXT_HEIGHT).toInt() - reservedSpace).toLong(), 0, preview.size)
        preview = preview.subList(0, amount).reversed()

        for ((game, type) in preview) {
            val obj = TranslatedTextDisplayObject(parent.scene, translations)

            val color = when (type) {
                GameQueue.Type.REGULAR -> ChatFormatting.GREEN
                GameQueue.Type.VOTED -> ChatFormatting.GOLD
                GameQueue.Type.PRIORITY -> ChatFormatting.LIGHT_PURPLE
            }

            val mayPossiblyNotBePlayed = !game.canBePlayed(context)

            obj.controller().configure { controller ->
                val text = translations.translateText(game.titleKey).withStyle(color)

                if (mayPossiblyNotBePlayed) {
                    controller.text = { lang ->
                        Component.literal("⏳ ")
                            .withStyle(ChatFormatting.WHITE)
                            .append(text.translateTo(lang).withStyle(ChatFormatting.ITALIC))
                    }
                } else {
                    controller.text = text
                }

                controller.displayFlags = Display.TextDisplay.FLAG_USE_DEFAULT_BACKGROUND
            }

            obj.position.set(0.0, offsetY, 0.0)

            offsetY += TEXT_HEIGHT

            parent.addChild(obj)
        }

        return offsetY
    }
}
